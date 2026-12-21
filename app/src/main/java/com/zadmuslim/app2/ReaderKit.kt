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
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.layer.drawLayer
import androidx.compose.ui.graphics.rememberGraphicsLayer
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.style.TextOverflow
import kotlinx.coroutines.launch

/**
 * قدرات القارئ الثمانية — بند التدقيق 2026-12-10: «من ١٠ قدرات مطلوبة، ١ منفّذة و١ جزئية و٨ بلا أى دليل».
 *
 * الملف ده بيحط الثمانية كلهم في مكان واحد، كل واحدة:
 *  - **أوفلاين**: مفيش `INTERNET`، مفيش `WebView`، مفيش مكتبة خارجية، مفيش `Bitmap` من الشبكة.
 *  - **بلا إذن جديد** إلا البصمة، وهى **اختيارية ومقفولة افتراضيًا**.
 *  - **قابلة للقياس**: كل قدرة ليها دالة نقية (`QuoteCard.fit`، `BookMap.cells`، `Ruler.band`، `Notes.key`؛
 *    وتقسيم نص القراءة الصوتية في `zadcore.Speech.pieces` مع `SpeechTest`) بتتقاس من غير جهاز —
 *    القياس في `spec/reader_capabilities.csv` و`READER.md`.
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

/** نص المشاركة البديل لما الصورة تفشل — النص موجود أصلًا، فمفيش سبب إن المستخدم يطلع بإيد فاضية. */
fun quoteShareText(quote: String, source: String): String = QuoteCard.fit(quote) + "\n\n— " + source

/** رسالة الفشل. **بتتنطق للمستخدم**، مش بتتكتب في السجل وبس. */
const val QUOTE_SHARE_FAILED = "تعذّر تجهيز الصورة — ابعت النص بدل الصورة."

/** نتيجة محاولة التقاط البطاقة كصورة. الحالة معناها قرار، والقرار بيتقاس في تست JVM. */
enum class QuoteShareOutcome { IMAGE, TEXT_FALLBACK }

/**
 * القرار من غير واجهة: صورة لو الالتقاط رجّع حاجة، ونص بديل لو رجّع null.
 * **مفيش حالة تالتة اسمها «سكوت»** — الفشل بيقول للمستخدم حاجة يعملها.
 */
fun quoteShareOutcome(captured: Any?): QuoteShareOutcome =
    if (captured == null) QuoteShareOutcome.TEXT_FALLBACK else QuoteShareOutcome.IMAGE

@Composable
fun QuoteCardView(
    quote: String,
    source: String,
    modifier: Modifier = Modifier,
    onShareImage: ((androidx.compose.ui.graphics.ImageBitmap) -> Unit)? = null,
    onShareText: ((String) -> Unit)? = null,
) {
    val d = ZadIdentity.current
    val p = zadPalette(d)
    val theme = Theme22Material.active()
    // نفس الـComposable هو اللي بيتصوّر: بنسجّل اللي بيترسم في طبقة، ومنها بنطلّع الصورة.
    // **مفيش رسّام تاني** — فالبطاقة اللي على الشاشة هي اللي بتتصدّر، ومفيش انحراف بين نسختين.
    val layer = androidx.compose.ui.graphics.rememberGraphicsLayer()
    // سكوب للالتقاط: الالتقاط دالة suspend، فالنداء جوه coroutine (مش حجب الـmain).
    val scope = androidx.compose.runtime.rememberCoroutineScope()
    var failed by remember { mutableStateOf(false) }
    Column(
        modifier.fillMaxWidth().clip(zadShape(d, ZadIdentity.QUOTE_RADIUS_DP))
            .background(p.surface)
            .border(dpx(d.borderDp * 2), p.primary.copy(alpha = 0.35f), zadShape(d, ZadIdentity.QUOTE_RADIUS_DP))
            .drawWithContent {
                layer.record { this@drawWithContent.drawContent() }
                drawLayer(layer)
            }
            .padding(dpx(ZadIdentity.space(7))).testTag("quote_card")
    ) {
        Text(QuoteCard.fit(quote), color = p.ink, fontSize = spx(d.type.of(ZadIdentity.Role.DISPLAY).size),
            lineHeight = spx(d.type.of(ZadIdentity.Role.DISPLAY).line), modifier = Modifier.testTag("quote_body"))
        Spacer(Modifier.height(dpx(ZadIdentity.space(5))))
        Text(source, color = p.primary, fontSize = spx(d.type.of(ZadIdentity.Role.HEADLINE).size),
            maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.testTag("quote_source"))
        if (onShareImage != null) {
            Spacer(Modifier.height(dpx(ZadIdentity.space(4))))
            ZadTextButton({
                // الالتقاط لازم يكون بعد ما المحتوى يترسم. لو رجّع null، **بنقول للمستخدم**،
                // وبنديله النص بدل ما الضغطة تروح في الهوا.
                scope.launch {
                    val shot = runCatching { layer.toImageBitmap() }.getOrNull()
                    when (quoteShareOutcome(shot)) {
                        QuoteShareOutcome.IMAGE -> if (shot != null) { failed = false; onShareImage(shot) }
                        QuoteShareOutcome.TEXT_FALLBACK -> { failed = true; onShareText?.invoke(quoteShareText(quote, source)) }
                    }
                }
            }, Modifier.testTag("quote_share_image")) { Text("مشاركة كصورة", color = p.primary) }
            if (failed) {
                Text(QUOTE_SHARE_FAILED, color = p.ink, fontSize = spx(d.type.of(ZadIdentity.Role.CAPTION).size),
                    modifier = Modifier.testTag("quote_share_failed"))
            }
        }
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

// ───── ٥ · الملاحظات المشفّرة ─────────────────────────
/**
 * ملاحظة لكل موضع قراءة، مشفّرة على القرص بنفس مخزن التطبيق المشفّر (`CryptoStore`).
 * المفتاح ثابت الشكل عشان يتلاقى ويتشال بسهولة.
 */
object Notes {
    const val MAX_CHARS = 2000

    fun key(book: String, ref: String): String = "note:" + book.trim() + ":" + ref.trim()

    fun sanitize(text: String): String = text.trim().take(MAX_CHARS)

    /** سبب آخر فشل قراءة — `null` = القراءة نفسها نجحت (وساعتها `""` معناها «مفيش ملاحظة»). */
    @Volatile var lastError: String? = null
        private set

    /**
     * 2026-12-14: «مفيش ملاحظة» و«مش قادر أقرأ الملاحظة» كانوا نفس النص الفاضي — وده اللي بيخلي
     * المستخدم يفتكر اللي كتبه ضاع. دلوقتي: `lastError == null` ⇒ القراءة نجحت، و`""` معناها مفيش
     * ملاحظة محفوظة. `lastError != null` ⇒ القراءة فشلت، والشاشة بتقولها.
     */
    fun read(book: String, ref: String): String {
        val raw = try {
            CryptoStore.read(key(book, ref))
        } catch (e: Throwable) {
            val msg = "تعذّرت قراءة ملاحظة «" + ref.trim() + "» في " + book.trim() + ": " + e.javaClass.simpleName
            lastError = msg
            ErrLog.log("NOTE", msg)
            return ""
        }
        lastError = null
        return raw?.let { String(it) } ?: ""
    }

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

    fun setEnabled(on: Boolean): Boolean {
        return Guard.safe("bio-set", false) { CryptoStore.writeNow(PREF, (if (on) "1" else "0").toByteArray()) }
    }

    /** المستوى المطلوب من `BiometricManager`: بصمة قوية، ولو مش موجودة بيانات الجهاز. */
    fun authenticators(): Int = 0x0002 or 0x0010 // BIOMETRIC_STRONG | DEVICE_CREDENTIAL
}

// ───── ٧ · المسطرة ─────────────────────────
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
