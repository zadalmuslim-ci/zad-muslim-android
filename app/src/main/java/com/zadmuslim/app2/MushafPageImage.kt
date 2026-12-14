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
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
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
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import kotlinx.coroutines.Dispatchers
import zadcore.MushafTone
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

/**
 * 2026-12-11 (red team #4): opens once and closes when it leaves composition.
 *
 * 2026-12-11 (red team #3): بقى **غير حاجز** — الفتح والفحص بيتعملوا في coroutine، والشاشة بترسم البديل
 * النصي في اللحظة اللي الفحص فيها شغال بدل ما المين ثريد يستنى (فحص الحزمة بيفك ٤٤٬٤٩٥٬٩٦٣ بايت مرة واحدة).
 */
@Composable
fun <T : MushafPageSource> rememberMushafSource(open: suspend () -> T?): T? {
    val src by produceState<T?>(initialValue = null) { value = open() }
    // 2026-12-14 (عيب مقيس: MushafSourceCloseTest.everyNewSourceGetsItsOwnClose — متوقع قفلة واحدة،
    // اتنفذت ٣): `onDispose` كان بيقرا `src` وقت التنفيذ، وده بيكون **المصدر الجديد** مش اللي الـeffect
    // اتعمل عشانه. فكل تغيير للمفتاح كان بيقفل المصدر اللي لسه فاتح، واللي خارج كان بيسيب قناته مفتوحة.
    // الحل: الـeffect بياخد المفتاح في متغيّر محلي ويقفل هو هو.
    DisposableEffect(src) {
        val owned = src
        // 2026-12-14 (تشخيص main من الكود): `produceState` بتبدأ بـnull، فلمّا الكومبوزيبل يخرج ويرجع
        // المفتاح بيبقى `#1 → null → #1`، فالـeffect القديم بيتفك ويقفل `#1` تاني — قفل مزدوج،
        // وقفل بدري لمصدر لسه معروض. الحارس بقى **على المصدر نفسه** مش على الكومبوزيبل،
        // لأن `remember(src)` بيموت مع المفتاح والمفتاح هو نفسه اللي بيتغيّر. القاعدة: قفلة واحدة لكل مصدر، مهما اتنادى.
        onDispose { closeSourceOnce(owned) }
    }
    return src
}

/** مجموعة هوية (مش مساوات): مصدر واحد بيتقفل مرة واحدة، مهما اتنادى القفل.
 *  `WeakHashMap` عشان مايمسكش المصدر حيًّا بعد ما يخلص. */
private val closedSources = java.util.Collections.synchronizedSet(
    java.util.Collections.newSetFromMap(java.util.WeakHashMap<MushafPageSource, Boolean>())
)

/** قفلة واحدة لكل مصدر: أول نداء بيقفل، وكل نداء بعده مالوش أثر. */
internal fun closeSourceOnce(s: MushafPageSource?) {
    if (s == null) return
    if (!closedSources.add(s)) return
    runCatching { s.close() }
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
    val bytes = source.pageBytes(page)
    if (bytes == null) {
        ErrLog.log("MUSHAF", "page " + page + ": no bytes from the pack")
        return null
    }
    val opts = BitmapFactory.Options().apply {
        inPreferredConfig = Bitmap.Config.RGB_565
        inScaled = false
    }
    // 2026-12-12: الفك كان `runCatching{…}.getOrNull()` — استثناء أو بايتات مش صورة الاتنين بيوصلوا
    // `null` واحد، والشاشة بتقول «الصفحة مش متاحة» بلا سبب. السبب بيتسجّل دلوقتي، والرسالة زي ما هي.
    val bmp = try {
        BitmapFactory.decodeByteArray(bytes, 0, bytes.size, opts)
    } catch (e: Throwable) {
        ErrLog.log("MUSHAF", "page " + page + ": decode threw " + e.javaClass.simpleName)
        null
    }
    if (bmp == null) ErrLog.log("MUSHAF", "page " + page + ": decode returned null (" + bytes.size + " bytes)")
    return bmp
}

/**
 * نسخة معدّلة التباين من الصفحة بنفس الأبعاد بالبكسل (zadcore.MushafTone). الأصل ما بيتلمسش، والنتيجة ARGB_8888.
 */
fun toneBitmap(src: Bitmap, level: Int): Bitmap? {
    val w = src.width
    val h = src.height
    if (w <= 0 || h <= 0) return null
    val px = IntArray(w * h)
    src.getPixels(px, 0, w, 0, 0, w, h)
    val out = MushafTone.apply(px, level)
    return runCatching { Bitmap.createBitmap(out, w, h, Bitmap.Config.ARGB_8888) }.getOrNull()
}

@Composable
fun MushafPageImage(
    page: Int,
    source: MushafPageSource,
    modifier: Modifier = Modifier,
    paper: Color = Color.White,
    /** مستوى التباين (zadcore.MushafTone): ٠ الأصل · ١ خفيف · ٢ قوي · ٣ أقصى. */
    tone: Int = 0,
    /** هامش حوالين الصفحة كنسبة من أصغر بُعد (zadcore.MushafTone.MARGINS). */
    marginPct: Float = 0f,
    onZoomChanged: (Boolean) -> Unit = {},
    cache: MushafPageCache? = null,
) {
    val raw = remember(page, cache) {
        val hit = cache?.get(page)
        if (hit != null && !hit.isRecycled) hit else decodeMushafPage(source, page)?.also { cache?.put(page, it) }
    }
    // التباين بيتطبّق على البكسل بعد الفك: نسخة منفصلة، والنسخة الأصلية في الكاش ما بتتغيّرش.
    val bitmap = remember(raw, tone) {
        if (raw == null || MushafTone.clamp(tone) == 0) raw else toneBitmap(raw, MushafTone.clamp(tone)) ?: raw
    }
    var scale by remember(page) { mutableFloatStateOf(1f) }
    var offset by remember(page) { mutableStateOf(Offset.Zero) }

    BoxWithConstraints(modifier.fillMaxSize().background(paper), contentAlignment = Alignment.Center) {
        // الهامش: نسبة من أصغر بُعد للمساحة، بتتخصم من المتاح فالصفحة بتصغر (ContentScale.Fit) وما بيتقصّش منها حرف.
        val padDp = with(LocalDensity.current) {
            (MushafTone.marginPx(minOf(constraints.maxWidth, constraints.maxHeight), marginPct) / density).dp
        }
        val bmp = bitmap
        if (bmp == null) {
            // 2026-12-11 (red team #1-أ): الصفحة اللي مش بتتفتح كانت بتسيب **مستطيل فاضي** بلون الورق،
            // بلا نص وبلا `contentDescription` — أسوأ حاجة في التطبيق: صمت. دلوقتي فيه رسالة ووصف.
            val text = MushafScan.brokenPageText(page)
            val hint = MushafScan.brokenPageHint()
            Column(
                Modifier.fillMaxSize().padding(dpx(ZadIdentity.space(7)))
                    .semantics { contentDescription = text + " — " + hint },
                verticalArrangement = Arrangement.Center,
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                V2Type(
                    text,
                    V2.Role.BODY,
                    zadPalette(ZadIdentity.current).primary,
                    textAlign = TextAlign.Center,
                    tag = "mpage_broken",
                )
                Spacer(Modifier.height(dpx(ZadIdentity.space(2))))
                V2Type(
                    hint,
                    V2.Role.CAPTION,
                    zadPalette(ZadIdentity.current).inkMuted,
                    textAlign = TextAlign.Center,
                    tag = "mpage_broken_hint",
                )
            }
            return@BoxWithConstraints
        }
        Image(
            bitmap = bmp.asImageBitmap(),
            contentDescription = "صفحة ${ar(page)} من المصحف",
            contentScale = ContentScale.Fit,
            modifier = Modifier
                .fillMaxSize()
                .padding(padDp)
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
    // اختيارات العرض بتترجع من المخزن المشفّر (MushafViewPrefs) — تفضل مع الفتح وبعد قفل التطبيق.
    var tone by remember { mutableIntStateOf(MushafViewPrefs.tone()) }
    var margin by remember { mutableFloatStateOf(MushafViewPrefs.margin()) }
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
                    MushafPageImage(even, source, Modifier.weight(1f), paper, tone = tone, marginPct = margin, cache = cache)
                }
                if (odd <= source.pageCount) {
                    MushafPageImage(odd, source, Modifier.weight(1f), paper, tone = tone, marginPct = margin, cache = cache)
                }
            }
        } else {
            ZadMushafPage(page = page, dir = dir, modifier = Modifier.fillMaxSize()) { p ->
                MushafPageImage(
                    page = p,
                    source = source,
                    paper = paper,
                    tone = tone,
                    marginPct = margin,
                    onZoomChanged = { zoomed = it },
                    cache = cache,
                )
            }
        }
        // تحكم العرض: التباين (٤ مستويات) والهامش (٤ خطوات) — كل ضغطة بتتحفظ فورًا في المخزن المشفّر.
        Row(
            Modifier.align(Alignment.TopEnd).padding(dpx(ZadIdentity.space(2))),
            horizontalArrangement = Arrangement.spacedBy(dpx(ZadIdentity.space(1))),
        ) {
            // 2026-12-13: القيمة المعروضة بتيجي من اللي اتحفظ فعلًا — الضغطة الفاشلة ما بتغيّرش الشاشة.
            ZadTextButton({ val n = MushafTone.next(tone); if (MushafViewPrefs.setTone(n)) tone = n }, Modifier.testTag("ms_tone")) {
                Text("تباين: " + MushafTone.levelName(tone))
            }
            ZadTextButton({ val n = MushafTone.prevMargin(margin); if (MushafViewPrefs.setMargin(n)) margin = n }, Modifier.testTag("ms_margin_dec")) { Text("−") }
            ZadTextButton({ val n = MushafTone.nextMargin(margin); if (MushafViewPrefs.setMargin(n)) margin = n }, Modifier.testTag("ms_margin_inc")) { Text("+") }
        }
        if (!printed) chrome(page)
    }
}
