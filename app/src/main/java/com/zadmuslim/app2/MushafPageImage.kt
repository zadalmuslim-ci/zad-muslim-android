/* © زاد المسلم · 2026 */
package com.zadmuslim.app2

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.util.LruCache
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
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
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * مصدر صفحات المصحف المصوّرة. التنفيذ الحقيقي [PackPageSource] بيقرا من باك ZPK،
 * وأي مصدر تاني (أصول، ملفات) ينفّذ نفس الواجهة من غير لمس الشاشة.
 */
interface MushafPageSource {
    val pageCount: Int

    /** بايتات صفحة واحدة (WebP) أو null لو الصفحة مش موجودة/الصفحة تالفة. */
    fun pageBytes(page: Int): ByteArray?

    /** 2026-12-11 (red team #4): the source opens a file channel; closing is part of the contract. */
    fun close() {}
}

/** 2026-12-11 (red team #4): opens once and closes when it leaves composition. */
@Composable
fun <T : MushafPageSource> rememberMushafSource(open: () -> T?): T? {
    val src = remember { open() }
    DisposableEffect(src) { onDispose { runCatching { src?.close() } } }
    return src
}

/**
 * صفحة المصحف كما هي: الصورة كاملة بلا قص وبلا أي إطار من عندنا.
 * تكبير بإصبعين من ١× لـ٤× مع تحريك، ودبل تاتش بيبدّل بين ١× و٢×.
 * [onZoomChanged] بيبلّغ الأب إن الصفحة مكبّرة عشان يقفل السحب بين الصفحات وقت التكبير.
 */
/**
 * نافذة صفحات محدودة — **ممنوع** تحميل ٦٠٤ صفحة.
 *
 * قياس على الحزمة الحقيقية (`mushaf_pages.pack`): الصفحة ٦٢٠×١٣٨٣، يعني RGB_565 = ١٬٧١٤٬٩٢٠ بايت
 * (١٫٦٤ ميجا) وARGB_8888 = ٣٬٤٢٩٬٨٤٠ (٣٫٢٧ ميجا). الـ٦٠٤ كلهم = ١ جيجا (RGB_565) أو ٢ جيجا (ARGB)
 * ⇒ مستحيل على أي تليفون. النافذة هنا ٣ صفحات (٤٫٩ ميجا بـRGB_565) وLRU بيقفل القديم أول ما الرابع
 * يدخل. الـbitmaps مابتتعملش recycle يدوي: ممكن تكون لسه معروضة في أنيميشن التقليب، والـGC بيحرّرها.
 */
class MushafPageCache(private val pages: Int = WINDOW) : LruCache<Int, Bitmap>(pages) {
    companion object {
        /** الصفحة الحالية + واحدة قبلها + واحدة بعدها. */
        const val WINDOW = 3
    }
}

/** بيفكّ صفحة من الباك بـRGB_565 (نص الرام) — القراءة من المصدر، والفك على اللي عنده الكاش. */
fun decodeMushafPage(source: MushafPageSource, page: Int): Bitmap? {
    val bytes = source.pageBytes(page) ?: return null
    val opts = BitmapFactory.Options().apply {
        inPreferredConfig = Bitmap.Config.RGB_565
        inScaled = false
    }
    return runCatching { BitmapFactory.decodeByteArray(bytes, 0, bytes.size, opts) }.getOrNull()
}

@Composable
fun MushafPageImage(
    page: Int,
    source: MushafPageSource,
    modifier: Modifier = Modifier,
    paper: Color = Color.White,
    onZoomChanged: (Boolean) -> Unit = {},
    cache: MushafPageCache? = null,
) {
    val bitmap = remember(page, cache) {
        val hit = cache?.get(page)
        if (hit != null && !hit.isRecycled) hit else decodeMushafPage(source, page)?.also { cache?.put(page, it) }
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
    /* نافذة ٣ صفحات: الحالية + اللي قبلها + اللي بعدها. التحميل المسبق بره الخيط الرئيسي عشان
       التقليب ما يستناش ١٠ms فك ترميز في كل مرة، والرابعة بتقفل الأولى (LRU). */
    val cache = remember(source) { MushafPageCache() }
    LaunchedEffect(page, source) {
        withContext(Dispatchers.Default) {
            for (p in intArrayOf(page + 1, page - 1)) {
                if (p in 1..source.pageCount && cache.get(p) == null) {
                    decodeMushafPage(source, p)?.let { cache.put(p, it) }
                }
            }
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
                    MushafPageImage(even, source, Modifier.weight(1f), paper, cache = cache)
                }
                if (odd <= source.pageCount) {
                    MushafPageImage(odd, source, Modifier.weight(1f), paper, cache = cache)
                }
            }
        } else {
            ZadMushafPage(page = page, dir = dir, modifier = Modifier.fillMaxSize()) { p ->
                MushafPageImage(
                    page = p,
                    source = source,
                    paper = paper,
                    onZoomChanged = { zoomed = it },
                    cache = cache,
                )
            }
        }
        if (!printed) chrome(page)
    }
}
