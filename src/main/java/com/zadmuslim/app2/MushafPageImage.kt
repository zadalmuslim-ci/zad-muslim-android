/* © زاد المسلم · 2026 */
package com.zadmuslim.app2

import android.graphics.BitmapFactory
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.Row
import androidx.compose.runtime.LaunchedEffect
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale

/**
 * مصدر صفحات المصحف المصوّرة. التنفيذ الحقيقي [PackPageSource] بيقرا من باك ZPK،
 * وأي مصدر تاني (أصول، ملفات) ينفّذ نفس الواجهة من غير لمس الشاشة.
 */
interface MushafPageSource {
    val pageCount: Int

    /** بايتات صفحة واحدة (WebP) أو null لو الصفحة مش موجودة/الصفحة تالفة. */
    fun pageBytes(page: Int): ByteArray?
}

/**
 * صفحة المصحف كما هي: الصورة كاملة بلا قص وبلا أي إطار من عندنا.
 * تكبير بإصبعين من ١× لـ٤× مع تحريك، ودبل تاتش بيبدّل بين ١× و٢×.
 * [onZoomChanged] بيبلّغ الأب إن الصفحة مكبّرة عشان يقفل السحب بين الصفحات وقت التكبير.
 */
@Composable
fun MushafPageImage(
    page: Int,
    source: MushafPageSource,
    modifier: Modifier = Modifier,
    paper: Color = Color.White,
    onZoomChanged: (Boolean) -> Unit = {},
) {
    val bytes = remember(page) { source.pageBytes(page) }
    val bitmap = remember(page, bytes) {
        bytes?.let { runCatching { BitmapFactory.decodeByteArray(it, 0, it.size) }.getOrNull() }
    }
    var scale by remember(page) { mutableFloatStateOf(1f) }
    var offset by remember(page) { mutableStateOf(Offset.Zero) }

    Box(modifier.fillMaxSize().background(paper), contentAlignment = Alignment.Center) {
        val bmp = bitmap ?: return@Box
        Image(
            bitmap = bmp.asImageBitmap(),
            contentDescription = "صفحة ${ar(page)} من المصحف",
            contentScale = ContentScale.Fit,
            modifier = Modifier
                .fillMaxSize()
                .graphicsLayer {
                    scaleX = scale
                    scaleY = scale
                    translationX = offset.x
                    translationY = offset.y
                }
                .pointerInput(page) {
                    detectTransformGestures { _, pan, zoom, _ ->
                        val next = (scale * zoom).coerceIn(1f, 3f)
                        scale = next
                        offset = if (next <= 1.001f) {
                            Offset.Zero
                        } else {
                            val maxX = (size.width * (next - 1f)) / 2f
                            val maxY = (size.height * (next - 1f)) / 2f
                            Offset(
                                (offset.x + pan.x * next).coerceIn(-maxX, maxX),
                                (offset.y + pan.y * next).coerceIn(-maxY, maxY),
                            )
                        }
                        onZoomChanged(next > 1.001f)
                    }
                }
                .pointerInput(page) {
                    detectTapGestures(onDoubleTap = {
                        if (scale > 1.001f) {
                            scale = 1f
                            offset = Offset.Zero
                            onZoomChanged(false)
                        } else {
                            scale = 2f
                            onZoomChanged(true)
                        }
                    })
                },
        )
    }
}

/**
 * شاشة المصحف: صفحة كاملة كما هي، تنقّل ٦٠٤ صفحة، والموضع المحفوظ يفضل شغال.
 *
 * الحاوية [ZadMushafPage] هي اللي بتعمل قلب الصفحة (نفس مسار الحركة المعلن في [MotionSpec]،
 * فالبوابة G99 بتقيسه زي أي انتقال تاني). الشاشة دي بتغيّر [page] بس وبتسلّم الاتجاه.
 * السحب بين الصفحات بيقف وقت التكبير عشان التحريك مايتعارضش مع قلب الصفحة.
 */
@Composable
fun MushafPageScreen(
    source: MushafPageSource,
    savedPage: Int,
    onPageChanged: (Int) -> Unit,
    modifier: Modifier = Modifier,
    paper: Color = Color.White,
    printed: Boolean = false,
    spread: Boolean = false,
    chrome: @Composable (page: Int) -> Unit = {},
) {
    var page by remember { mutableIntStateOf(savedPage.coerceIn(1, source.pageCount)) }
    var dir by remember { mutableStateOf(MotionSpec.Dir.FORWARD) }
    var zoomed by remember { mutableStateOf(false) }
    var dragAccum by remember { mutableFloatStateOf(0f) }
    LaunchedEffect(page) {
        withContext(Dispatchers.IO) {
            source.pageBytes(if (page < source.pageCount) page + 1 else 1)
            source.pageBytes(if (page > 1) page - 1 else source.pageCount)
        }
    }

    Box(
        modifier
            .fillMaxSize()
            .pointerInput(page, zoomed) {
                if (zoomed) return@pointerInput
                detectHorizontalDragGestures(
                    onDragStart = { dragAccum = 0f },
                    onDragEnd = {
                        // RTL: السحب لليمين = الصفحة اللي بعدها.
                        if (dragAccum < -size.width * 0.18f && page < source.pageCount) {
                            dir = MotionSpec.Dir.FORWARD
                            page += 1
                            onPageChanged(page)
                        } else if (dragAccum > size.width * 0.18f && page > 1) {
                            dir = MotionSpec.Dir.BACKWARD
                            page -= 1
                            onPageChanged(page)
                        }
                    },
                    onHorizontalDrag = { _, delta -> dragAccum += delta },
                )
            },
    ) {
        if (spread) {
            // وضع الصفحتين: الزوجية شمال والفردية يمين — ترتيب المصحف المطبوع.
            val odd = if (page % 2 == 1) page else page + 1
            val even = if (page % 2 == 0) page else page - 1
            Row(Modifier.fillMaxSize()) {
                if (even >= 1) {
                    MushafPageImage(even, source, Modifier.weight(1f), paper) { zoomed = it }
                }
                if (odd <= source.pageCount) {
                    MushafPageImage(odd, source, Modifier.weight(1f), paper) { zoomed = it }
                }
            }
        } else {
            ZadMushafPage(page = page, dir = dir, modifier = Modifier.fillMaxSize()) { p ->
                MushafPageImage(
                    page = p,
                    source = source,
                    paper = paper,
                    onZoomChanged = { zoomed = it },
                )
            }
        }
        if (!printed) chrome(page)
    }
}
