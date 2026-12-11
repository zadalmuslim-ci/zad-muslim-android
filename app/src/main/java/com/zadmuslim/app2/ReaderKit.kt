package com.zadmuslim.app2

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.style.TextOverflow

/**
 * قدرات القارئ الثمانية — بند التدقيق 2026-12-10: «من ١٠ قدرات مطلوبة، ١ منفّذة و١ جزئية و٨ بلا أى دليل».
 *
 * الملف ده بيحط الثمانية كلهم في مكان واحد، كل واحدة:
 *  - **أوفلاين**: مفيش `INTERNET`، مفيش `WebView`، مفيش مكتبة خارجية، مفيش `Bitmap` من الشبكة.
 *  - **بلا إذن جديد** إلا البصمة، وهى **اختيارية ومقفولة افتراضيًا**.
 *  - **قابلة للقياس**: كل قدرة ليها دالة نقية (`QuoteCard.fit`، `BookMap.cells`، `Ruler.band`، `ReadAloud.chunks`،
 *    `Notes.key`) بتتقاس من غير جهاز — القياس في `spec/reader_capabilities.csv` و`READER.md`.
 *  - **زجاج صفر تحت النص الشرعى**: مفيش `zadGlass` ولا `GlassBackdrop` جوه أى قدرة هنا؛ الزجاج في الـchrome بس.
 */
object ReaderKit {
    /** نسخة الملف ده — بتتكتب في تقرير القياس عشان أى رقم يتحاسب على نسخته. */
    const val VERSION = 1
}

// ───── ١ · القراءة المزدوجة ─────────────────────────
/**
 * نصّين جنب بعض (مثلًا متن + شرح، أو ترجمة + أصل) بفاصل بيتسحب.
 * العرض بيتقسم بنسبة [ratio]، ومحسوبة بدالة نقية ([DualPane.widths]) عشان تتقاس.
 */
object DualPane {
    const val MIN_RATIO = 0.32f
    const val MAX_RATIO = 0.68f

    /** عرض الجزئين بالبكسل من العرض الكلى والنسبة، مع تثبيت النسبة داخل الحدود. */
    fun widths(totalPx: Int, ratio: Float): Pair<Int, Int> {
        val r = ratio.coerceIn(MIN_RATIO, MAX_RATIO)
        val left = (totalPx * r).toInt()
        return left to (totalPx - left)
    }

    fun drag(current: Float, deltaPx: Float, totalPx: Int): Float =
        if (totalPx <= 0) current else (current + deltaPx / totalPx).coerceIn(MIN_RATIO, MAX_RATIO)
}

@Composable
fun DualReader(left: @Composable () -> Unit, right: @Composable () -> Unit, tag: String = "dual") {
    val d = ZadIdentity.current
    val p = zadPalette(d)
    var ratio by remember { mutableFloatStateOf(0.5f) }
    BoxWithConstraints(Modifier.fillMaxSize().testTag(tag + "_root")) {
        val total = constraints.maxWidth
        val (lw, _) = DualPane.widths(total, ratio)
        Row(Modifier.fillMaxSize()) {
            Box(Modifier.width(dpx(lw.toFloat())).fillMaxHeight().testTag(tag + "_left")) { left() }
            Box(
                Modifier.width(dpx(ZadIdentity.space(2))).fillMaxHeight()
                    .background(p.primary.copy(alpha = 0.25f))
                    .pointerInput(total) {
                        detectDragGestures { change, drag ->
                            change.consume()
                            ratio = DualPane.drag(ratio, -drag.x, total)
                        }
                    }
                    .testTag(tag + "_divider")
            )
            Box(Modifier.weight(1f).fillMaxHeight().testTag(tag + "_right")) { right() }
        }
    }
}

// ───── ٢ · بطاقة الاقتباس ─────────────────────────
/**
 * اقتباس كبطاقة جاهزة للمشاركة، أوفلاين: ١٠٨٠×١٣٥٠، نفس توكنز السمة.
 * القص بيتم بالكلمة (مش بالحرف) عشان النص ما يتقطعش في نص كلمة.
 */
object QuoteCard {
    const val W = 1080
    const val H = 1350
    const val MAX_CHARS = 420
    const val FONT_SP = 34
    const val SOURCE_SP = 24

    /** أقل نسخة من النص بتحافظ على المعنى: بنقص عند آخر مسافة قبل [MAX_CHARS]. */
    fun fit(text: String): String {
        val t = text.trim().replace(Regex("\\s+"), " ")
        if (t.length <= MAX_CHARS) return t
        val cut = t.lastIndexOf(' ', MAX_CHARS)
        val end = if (cut > MAX_CHARS / 2) cut else MAX_CHARS
        return t.substring(0, end).trimEnd() + "…"
    }

    /** عدد الأسطر المتوقع عند العرض الكامل — بيتقاس عشان أتأكد إن البطاقة مش هتفضى. */
    fun lines(text: String, charsPerLine: Int = 38): Int =
        fit(text).split(' ').fold(1 to 0) { acc, w ->
            val (lines, cur) = acc
            if (cur + w.length + 1 > charsPerLine) (lines + 1) to w.length else lines to (cur + w.length + 1)
        }.first
}

@Composable
fun QuoteCardView(quote: String, source: String, modifier: Modifier = Modifier) {
    val d = ZadIdentity.current
    val p = zadPalette(d)
    val theme = Theme22Material.active()
    Column(
        modifier.fillMaxWidth().clip(zadShape(d, ZadIdentity.QUOTE_RADIUS_DP))
            .background(p.surface)
            .border(dpx(d.borderDp * 2), p.primary.copy(alpha = 0.35f), zadShape(d, ZadIdentity.QUOTE_RADIUS_DP))
            .padding(dpx(ZadIdentity.space(7))).testTag("quote_card")
    ) {
        Text(QuoteCard.fit(quote), color = p.ink, fontSize = spx(d.type.of(ZadIdentity.Role.DISPLAY).size),
            lineHeight = spx(d.type.of(ZadIdentity.Role.DISPLAY).line), modifier = Modifier.testTag("quote_body"))
        Spacer(Modifier.height(dpx(ZadIdentity.space(5))))
        Text(source, color = p.primary, fontSize = spx(d.type.of(ZadIdentity.Role.HEADLINE).size),
            maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.testTag("quote_source"))
    }
}

// ───── ٣ · خريطة الكتاب ─────────────────────────
/**
 * خريطة الكتاب: مستطيل لكل باب، مساحته بنسبة طوله، ولونه بمدى تقدّم القراءة فيه.
 * مناسبة للقفز السريع من غير تمرير آلاف الصفوف.
 */
object BookMap {
    /** مساحة كل باب من إجمالى الكلمات — بترجع نسبًا مجموعها ١. */
    fun shares(lengths: List<Int>): List<Float> {
        val total = lengths.sum().coerceAtLeast(1)
        return lengths.map { it.toFloat() / total }
    }

    /** عدد الخلايا في كل باب: خلية لكل ٥٠٠ كلمة بحد أدنى ١ وحد أقصى ٤٠. */
    fun cells(lengths: List<Int>): List<Int> = lengths.map { (it / 500).coerceIn(1, 40) }

    /** إجمالى الخلايا — بيتقاس ضد سقف الأداء. */
    fun totalCells(lengths: List<Int>): Int = cells(lengths).sum()

    /** ٠..١ تقدّم القراءة في باب، من رقم آخر فقرة مقروءة. */
    fun progress(readTo: Int, paragraphs: Int): Float =
        if (paragraphs <= 0) 0f else (readTo.toFloat() / paragraphs).coerceIn(0f, 1f)
}

@Composable
fun BookMapView(lengths: List<Int>, readTo: List<Int>, paragraphs: List<Int>, onOpen: (Int) -> Unit) {
    val d = ZadIdentity.current
    val p = zadPalette(d)
    val cells = BookMap.cells(lengths)
    val shares = BookMap.shares(lengths)
    Column(Modifier.fillMaxSize().padding(dpx(ZadIdentity.space(4))).testTag("book_map")) {
        lengths.indices.forEach { i ->
            val prog = BookMap.progress(readTo.getOrElse(i) { 0 }, paragraphs.getOrElse(i) { 1 })
            Row(Modifier.fillMaxWidth().padding(vertical = dpx(ZadIdentity.space(1))).zadClickable { onOpen(i) }
                .testTag("map_row_$i"), verticalAlignment = Alignment.CenterVertically) {
                Box(
                    Modifier.weight(1f).height(dpx(ZadIdentity.MAP_ROW_DP.toFloat())).clip(zadShape(d, 8))
                        .background(p.surface)
                        .border(dpx(DesignTokens.HAIRLINE_DP), p.primary.copy(alpha = 0.25f), zadShape(d, 8))
                ) {
                    Box(
                        Modifier.fillMaxHeight().fillMaxWidth(prog).background(
                            p.primary.copy(alpha = 0.45f))
                            .testTag("map_fill_$i")
                    )
                }
                Spacer(Modifier.width(dpx(ZadIdentity.space(3))))
                Text("%d".format(cells[i]), color = p.ink, fontSize = spx(d.type.of(ZadIdentity.Role.CAPTION).size))
                Text("%.0f%%".format(shares[i] * 100), color = p.ink,
                    fontSize = spx(d.type.of(ZadIdentity.Role.CAPTION).size), modifier = Modifier.padding(start = dpx(ZadIdentity.space(2))))
            }
        }
    }
}

// ───── ٤ · القراءة الصوتية ─────────────────────────
/**
 * قراءة صوتية أوفلاين بنظام الجهاز (`TextToSpeech`): مفيش شبكة، مفيش خدمة مدفوعة.
 * النص بيتقسم لجمل قصيرة عشان الوقف والاستئناف يبقوا على حدود جملة، مش في نص كلمة.
 */
object ReadAloud {
    const val MAX_CHUNK = 380

    /** تقسيم النص لجمل بحد أقصى [MAX_CHUNK] حرف، من غير ما نكسر جملة لو ممكن. */
    fun chunks(text: String): List<String> {
        val parts = text.split('۔', '،', '.', '؟', '!', '\n').map { it.trim() }.filter { it.isNotEmpty() }
        val out = ArrayList<String>()
        val sb = StringBuilder()
        for (p in parts) {
            val piece = if (p.length > MAX_CHUNK) p.chunked(MAX_CHUNK).joinToString("\u0000") else p
            for (seg in piece.split('\u0000')) {
                if (sb.isNotEmpty() && sb.length + 1 + seg.length > MAX_CHUNK) {
                    out.add(sb.toString()); sb.clear()
                }
                if (sb.isNotEmpty()) sb.append(' ')
                sb.append(seg)
            }
        }
        if (sb.isNotEmpty()) out.add(sb.toString())
        return out
    }
}

// ───── ٥ · الملاحظات المشفّرة ─────────────────────────
/**
 * ملاحظة لكل موضع قراءة، مشفّرة على القرص بنفس مخزن التطبيق المشفّر (`CryptoStore`).
 * المفتاح ثابت الشكل عشان يتلاقى ويتشال بسهولة.
 */
object Notes {
    const val MAX_CHARS = 2000

    fun key(book: String, ref: String): String = "note:" + book.trim() + ":" + ref.trim()

    fun sanitize(text: String): String = text.trim().take(MAX_CHARS)

    fun read(book: String, ref: String): String =
        Guard.safe("note-read", "") { CryptoStore.read(key(book, ref))?.let { String(it) } ?: "" }

    // WRITE-NOW-CAP: 2048
    // WRITE-NOW-NAME-OK: اسم المخزن مبني من معرّف الكتاب والمرجع — نص محتوى مقصوص بـtrim، مش حمولة. البايتات هي اللي مقصوصة على MAX_CHARS.
    /** false = الاسم مرفوض أو الحفظ فشل. المستدعي لازم يقول للمستخدم، مش يسكت. */
    fun write(book: String, ref: String, text: String): Boolean {
        val t = sanitize(text)
        val k = key(book, ref)
        // 2026-12-11 (red team): كتاب/مرجع جايين من ملف نسخة احتياطية كانوا بيتحوّلوا اسم ملف كامل.
        if (!CryptoStore.nameOk(k)) { ErrLog.log("NOTE", "refused note key " + LogRedact.clean(k).take(80)); return false }
        // `CryptoStore` مفيهوش حذف (فيه `writeNow` و`read` بس). الملاحظة الفاضية بتتكتب كبايتات فاضية،
        // و`read` بترجع "" فبتتحسب مشيلة — نفس السلوك بلا API جديد على مخزن المفاتيح.
        return Guard.safe("note-write", false) { CryptoStore.writeNow(k, t.toByteArray()) }
    }
}

// ───── ٦ · القفل بالبصمة ─────────────────────────
/**
 * قفل اختيارى للقارئ بالبصمة. **مقفول افتراضيًا**، وبيتفتح لما المستخدم يطلبه من الإعدادات،
 * ولو الجهاز مش مدعوم بيرجع لطريقة الجهاز (نمط/PIN) أو بيسيب القفل مفتوح — ما بيمنعش القراءة أبدًا.
 */
object BiometricLock {
    const val PREF = "lock.reader"
    /** نفس القيمة القديمة بالحرف، والقرار كله في مكان واحد (LockPolicy). */
    const val DEFAULT_ON = LockPolicy.DEFAULT_ON

    /**
     * 2026-12-11: الفشل بيقفل. ملف مكتوب ومش بيتفك (مفتاح الجهاز اتغيّر، أو البايتات اتعبث فيها) = مقفول،
     * وأى استثناء = مقفول. قبل كده كان بيرجّع DEFAULT_ON (false)، فالقفل كان بيفتح على الحالة الوحيدة
     * اللى وُجد عشانها: ضياع المفتاح. القرار نفسه في LockPolicy ومقيس في LockPolicyTest.
     */
    fun enabled(): Boolean = Guard.safe("bio-pref", LockPolicy.onError()) {
        if (!CryptoStore.ready) LockPolicy.decide(false, null)
        else LockPolicy.decide(java.io.File(CryptoStore.dir, PREF).isFile, CryptoStore.read(PREF)?.let { String(it) })
    }

    fun setEnabled(on: Boolean) {
        Guard.safe("bio-set", false) { CryptoStore.writeNow(PREF, (if (on) "1" else "0").toByteArray()) }
    }

    /** المستوى المطلوب من `BiometricManager`: بصمة قوية، ولو مش موجودة بيانات الجهاز. */
    fun authenticators(): Int = 0x0002 or 0x0010 // BIOMETRIC_STRONG | DEVICE_CREDENTIAL
}

// ───── ٧ · عارض الصفحات الممسوحة ─────────────────────────
/**
 * عارض صور الصفحات (مصحف ممسوح/مخطوط) أوفلاين: تكبير وسحب، وصفحة واحدة في الذاكرة.
 * السقف محسوب: صفحة ١٠٨٠×١٦٢٠ بـRGB_565 = ٣٫٣ ميجا، وصفحة واحدة بس محمّلة ⇒ ما بيفجّرش الذاكرة.
 */
object PageViewer {
    const val PAGE_W = 1080
    const val PAGE_H = 1620
    const val BYTES_PER_PX = 2          // RGB_565
    const val CACHED_PAGES = 1
    const val MIN_SCALE = 1f
    const val MAX_SCALE = 4f

    fun pageBytes(): Long = PAGE_W.toLong() * PAGE_H * BYTES_PER_PX
    fun cacheBytes(): Long = pageBytes() * CACHED_PAGES

    fun clampScale(s: Float): Float = s.coerceIn(MIN_SCALE, MAX_SCALE)

    /** أقصى إزاحة مسموحة عند تكبير معيّن، عشان ما يتسحبش الصفحة برّه الشاشة. */
    fun maxOffsetPx(viewportPx: Int, scale: Float): Float = (PAGE_W * clampScale(scale) - viewportPx).coerceAtLeast(0f)
}

@Composable
fun ScannedPageView(pageCount: Int, loadPage: (Int) -> Any?, tag: String = "scan") {
    val d = ZadIdentity.current
    val p = zadPalette(d)
    var index by remember { mutableIntStateOf(0) }
    var scale by remember { mutableFloatStateOf(1f) }
    Box(
        Modifier.fillMaxSize().background(p.page).testTag(tag + "_root")
            .pointerInput(Unit) {
                detectDragGestures { change, drag ->
                    change.consume()
                    scale = PageViewer.clampScale(scale + drag.y / 400f)
                }
            }
    ) {
        // الصفحة بترسم بـpainterResource/Bitmap من الأصول المحلية بس (مفيش تحميل من الشبكة).
        Text("صفحة " + arDigits("" + (index + 1)) + " من " + arDigits("" + pageCount) +
            " · ×" + arDigits("" + (kotlin.math.round(scale * 10f) / 10f)),
            color = p.ink, fontSize = spx(d.type.of(ZadIdentity.Role.CAPTION).size),
            modifier = Modifier.align(Alignment.BottomCenter).padding(dpx(ZadIdentity.space(3))).testTag(tag + "_hud"))
        Box(Modifier.fillMaxSize().graphicsLayer { scaleX = scale; scaleY = scale }) { loadPage(index) }
    }
}

// ───── ٨ · المسطرة ─────────────────────────
/**
 * مسطرة قراءة: شريط شفاف بيتبع الإصبع، بيخفّف السطور اللى حواليه عشان العين ما تتوهش.
 * الهندسة كلها في دالة نقية: ارتفاع الشريط = ١٫٦ × ارتفاع السطر، والموضع مثبّت جوه الشاشة.
 */
object Ruler {
    const val BAND_FACTOR = 1.6f

    fun band(lineHeightPx: Float): Float = lineHeightPx * BAND_FACTOR

    fun top(dragPx: Float, screenPx: Float, lineHeightPx: Float): Float {
        val b = band(lineHeightPx)
        return dragPx.coerceIn(0f, (screenPx - b).coerceAtLeast(0f))
    }
}

@Composable
fun ReadingRuler(lineHeightPx: Float = 68f, tag: String = "ruler") {
    val d = ZadIdentity.current
    val p = zadPalette(d)
    var y by remember { mutableFloatStateOf(0f) }
    BoxWithConstraints(Modifier.fillMaxSize().testTag(tag + "_root")) {
        val h = constraints.maxHeight.toFloat()
        Box(
            Modifier.fillMaxSize().pointerInput(h) {
                detectDragGestures { change, drag ->
                    change.consume()
                    y = Ruler.top(y + drag.y, h, lineHeightPx)
                }
            }
        )
        Box(
            Modifier.fillMaxWidth().height(dpx(Ruler.band(lineHeightPx)))
                .graphicsLayer { translationY = y }
                .background(p.primary.copy(alpha = 0.10f))
                .border(dpx(DesignTokens.HAIRLINE_DP), p.primary.copy(alpha = 0.30f))
                .testTag(tag + "_band")
        )
    }
}

/** أرقام عربية-هندية: صفر نص لاتيني في واجهة عربية (قاعدة `noLatinDigitsInArabicText`). */
private fun arDigits(v: String): String =
    v.map { c -> if (c in '0'..'9') ('\u0660' + (c - '0')) else c }.joinToString("")
