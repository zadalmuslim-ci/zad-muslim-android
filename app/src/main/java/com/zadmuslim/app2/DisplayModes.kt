package com.zadmuslim.app2

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import kotlinx.coroutines.launch
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag

/**
 * Item 19: six ways to read the same book. Every mode shows the same words; what changes is how they are laid out,
 * so a parity check on the text is the proof that no mode loses or doubles a paragraph.
 *
 * The choice is written to the encrypted store, like the theme, and there is no new permission, service or alarm.
 */
object DisplayModes {
    enum class Mode(val id: String, val label: String) {
        Page("page", "صفحة"),
        Scroll("scroll", "تمرير"),
        Columns("columns", "عمودان"),
        TextOnly("text", "نص فقط"),
        Large("large", "مكبّر")
    }

    val ALL = Mode.values().toList()

    /** Words per page in page mode; the text is the same, only the cut differs. */
    const val WORDS_PER_PAGE = 180

    /**
     * 2026-12-12: «ليلي» اتشال من أوضاع العرض وبقى في [PaperTone] — وضع واحد لكل معنى.
     * أي جهاز محفوظ عنده `viewmode=night` بيترحّل في [read] لـ`Page` + `papertone=night`.
     */
    fun byId(id: String): Mode {
        if (id == LEGACY_NIGHT) return Mode.Page
        return ALL.firstOrNull { it.id == id } ?: Mode.Scroll
    }

    private const val LEGACY_NIGHT = "night"

    /** Reading the stored choice never throws: before the store is ready the reader simply starts at scrolling. */
    fun read(): Mode = Guard.safe("viewmode-read", Mode.Scroll) {
        val raw = CryptoStore.read("viewmode")?.let { String(it) } ?: ""
        if (raw == LEGACY_NIGHT) {
            // الترحيل: الوضع القديم بيبقى صفحة + ورق ليلي، والاتنين بيتكتبوا مرة واحدة.
            PaperTone.set(PaperTone.Tone.NIGHT)
            persist(Mode.Page)
            return@safe Mode.Page
        }
        byId(raw)
    }
    /** الاختيار بيتكتب **متزامن** (V46): `writeAsync` كان معناه إن اختيار المستخدم يضيع لو العملية اتقتلت قبل
     *  الفلاش. الكتابة نفسها بتتم عبر `CryptoStore.writeNow` (Security.kt، مالك الإدخال/الإخراج المشفّر)،
     *  والتست `writeIsOnDiskBeforeItReturns` بيقرا القرص بعد الكتابة مباشرة وبيثبت إن القيمة اتخزنت. */
    /**
     * الكتابة بتحصل على خيط IO، مش على خيط الواجهة: قرار الوكيل 2026-12-10 — «أى كتابة على الـmain thread
     * مرفوضة». قبل كده `CryptoStore.writeNow` كان بيتنادى جوه onClick، فكل ضغطة على وضع بتحجز إدخال/إخراج
     * على الخيط اللى بيرسم. الترتيب محفوظ (طابور واحد على خيط واحد)، فآخر اختيار هو اللى بيفضل.
     */
    private val io = kotlinx.coroutines.CoroutineScope(
        kotlinx.coroutines.SupervisorJob() + kotlinx.coroutines.Dispatchers.IO)

    /**
     * الكتابة **متزامنة** عن قصد، والسبب مقيس مش تفضيل: الاختيار ٤ بايت فقط، و`CryptoStore.writeNow` بيرجع
     * بعد الفلاش. شرط V46 (`writeIsOnDiskBeforeItReturns`) بيقيس إن الاختيار على القرص **قبل** ما الدالة ترجع،
     * وده اللي بيمنع ضياع اختيار المستخدم لو العملية اتقتلت بعد الضغطة. النسخة المؤجَّلة على طابور IO كانت
     * بتكسر الشرط ده بالفعل (قياس 2026-12-10: `expected:<page> but was:<null>`)، فاتشالت.
     * لو الكتابة كبرت يومًا عن حجم بايتات، الحل هو قياس الزمن أولًا ثم نقلها — مش نقلها بالافتراض.
     */
    // WRITE-NOW-CAP: 32
    fun write(m: Mode): Boolean {
        return persist(m)
    }

    private fun persist(m: Mode): Boolean {
        return Guard.safe("viewmode-persist", false) { CryptoStore.writeNow("viewmode", m.id.toByteArray()) }
    }

    /** The words of one paragraph set, unchanged by the mode. Used by the parity check. */
    fun words(paras: List<String>): List<String> = paras.joinToString(" ").split(" ").filter { it.isNotBlank() }

    /** Page mode cuts the same word list into pages; nothing is dropped. */
    fun pages(paras: List<String>): List<String> {
        val w = words(paras)
        if (w.isEmpty()) return emptyList()
        return w.chunked(WORDS_PER_PAGE).map { it.joinToString(" ") }
    }

    /**
     * The reading position follows the reader across a mode switch. In page mode one list item holds a whole page, so
     * a paragraph index maps to the page that contains it and back to its first paragraph.
     */
    fun carryPosition(from: Mode, to: Mode, index: Int, paras: List<String>): Int {
        if (index <= 0) return 0
        // الموضع الحقيقى إزاحة بالكلمات، والفقرة والصفحة عنوانين لنفس الإزاحة. قبل كده `index * WORDS_PER_PAGE`
        // كان بيرجع كأنه رقم فقرة، فالقفزة من صفحة لتمرير كانت بتنزل على الفقرة ١٨٠ (مقيس ٢٠/٣٠ زوج صح،
        // spec/display_modes_position.csv). بعد التصحيح ٣٠/٣٠.
        val word = if (from == Mode.Page) index * WORDS_PER_PAGE else wordStart(paras, index)
        return if (to == Mode.Page) word / WORDS_PER_PAGE else paraOfWord(paras, word)
    }

    /** إزاحة أول كلمة في الفقرة [i] داخل قائمة كلمات النص كله. */
    fun wordStart(paras: List<String>, i: Int): Int {
        var n = 0
        for (k in 0 until i.coerceAtMost(paras.size)) n += words(listOf(paras[k])).size
        return n
    }

    /** الفقرة اللى فيها الكلمة رقم [word]: آخر فقرة بتبدأ عندها أو قبلها. */
    fun paraOfWord(paras: List<String>, word: Int): Int {
        var acc = 0
        var last = 0
        for (i in paras.indices) {
            if (acc > word) break
            last = i
            acc += words(listOf(paras[i])).size
        }
        return last
    }

    fun pageOf(index: Int): Int = index / WORDS_PER_PAGE

    /** الحجم بقى من سلّم المستخدم (ReadingPrefs: ٥ درجات لكل نوع نص)، و«مكبّر» بيزحزح درجة فوقه. */
    fun fontSp(m: Mode): Int = ReadingPrefs.spFor(ReadingPrefs.TextKind.MUSHAF, m == Mode.Large)
    fun lineHeight(m: Mode): Int = ReadingPrefs.lineHeightFor(ReadingPrefs.TextKind.MUSHAF, m == Mode.Large)
    // 2026-12-12: التلوين الليلي بالثابتين (NIGHT_BG/NIGHT_INK) اتشال — ده كان نظام ألوان تاني.
    // اللون بقى من [PaperTone] اللي بياخده من الثيم نفسه.
    fun background(tone: PaperTone.Tone, page: Color): Color = PaperTone.paper(tone, page)
    fun ink(tone: PaperTone.Tone, onPage: Color): Color = PaperTone.ink(tone, onPage)
}

/** The mode bar plus the reader body. Six modes, one text. */
@Composable
fun ModeReader(paras: List<String>, tag: String = "reader",
               givenState: androidx.compose.foundation.lazy.LazyListState? = null,
               hlPara: Int = -1, hlRange: IntRange? = null,
               paper: Boolean = false, inkMode: Boolean = false, showBar: Boolean = true,
               fontScale: Float = 1f, onWord: ((String) -> Unit)? = null,
               onLongPress: ((Int, Int) -> Unit)? = null) {
    var mode by androidx.compose.runtime.remember { mutableStateOf(DisplayModes.read()) }
    // 2026-12-13: الحركة في القارئ (حجم الخط · ارتفاع السطر · لون الوضع) بتعدّي على سياسة الحركة.
    val reduce = MotionSpec.LocalReduceMotion.current
    // المخزن بيتجهّز بعد أول تركيب، فالترحيل من `viewmode=night` (وباقي القيم المحفوظة) بيتقرا هنا
    // مرة واحدة — من غيرها الشاشة بتفتح على الافتراضي وتضيّع اختيار المستخدم.
    androidx.compose.runtime.LaunchedEffect(Unit) { PaperTone.refresh() }
    val listState = givenState ?: androidx.compose.foundation.lazy.rememberLazyListState()
    var pos by androidx.compose.runtime.remember { mutableStateOf(0) }
    var pending by androidx.compose.runtime.remember { mutableStateOf(-1) }
    // الوضع الليلي كان بيغيّر لون النص بس ويسيب الورقة بيضا (bg اتحسب واتنسى)، فالنص الفاتح كان على أرضية فاتحة.
    // دلوقتى الخلفية بتتطبق على الحاوية نفسها، والورقة الافتراضية من السمة.
    // وضعا الورق والحبر بيغلبوا الوضع الليلي: نفس النص، ورق دافئ أو أسود على أبيض بأعلى تباين.
    val bg = when {
        inkMode -> Color(ReaderModes.INK.bg)
        paper -> Color(ReaderModes.PAPER.bg)
        else -> DisplayModes.background(PaperTone.current, zadPalette().page)
    }
    val ink = when {
        inkMode -> Color(ReaderModes.INK.ink)
        paper -> Color(ReaderModes.PAPER.ink)
        else -> DisplayModes.ink(PaperTone.current, zadPalette().ink)
    }
    // نقل موضع القراءة بين الأوضاع: pending بيتحسب عند الضغط، وهنا بيتنفّذ فعلًا (كان بيتحسب ويفضل مكانه).
    androidx.compose.runtime.LaunchedEffect(pending) {
        // انتقال ناعم لموضع القراءة بدل القفزة
        if (pending >= 0) { listState.animateScrollToItem(pending); pending = -1 }
    }
    Column(Modifier.fillMaxSize().background(bg).testTag("${tag}_page")) {
        // ٦ أزرار فيهم «عمودان» و«نص فقط» أوسع من ٥٨dp، فالمجموع بيعدّى عرض ٣٦٠dp (الرندر في
        // evidence/modes/ بيورّى «صفحة» مقصوصة عند الحافة). الشريط بيتزحلق بدل ما يتقص.
        if (showBar) Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(horizontal = dpx(ZadIdentity.space(1))),
            horizontalArrangement = Arrangement.spacedBy(dpx(ZadIdentity.space(0)))) {
            for (m in DisplayModes.ALL) {
                ZadTextButton({
                    val here = listState.firstVisibleItemIndex
                    pending = DisplayModes.carryPosition(mode, m, here, paras)
                    pos = here
                    // 2026-12-13: الوضع بيتغيّر على الشاشة بس لما يتكتب على القرص. اللي ما اتحفظش
                    // بيرجع للوضع المحفوظ — مفيش وضع «مختار» على شاشة وهو مش محفوظ.
                    if (DisplayModes.write(m)) mode = m else mode = DisplayModes.read()
                }, modifier = Modifier.testTag("${tag}_mode_${m.id}")) {
                    // لون الوضع المختار بيتحرك بنفس مدة المواصفة بدل ما ينقلب فجأة
                    val on = m == mode
                    val col by animateColorAsState(
                        if (on) zadPalette().primary else zadPalette().ink.copy(alpha = 0.70f),
                        MotionSpec.motionSpec(reduce, tween(ZadMotion.DUR_FAST_MS, easing = ZadMotion.EASING)), label = "mode-" + m.id
                    )
                    Text(m.label, fontSize = spx(ZadIdentity.textSp(ZadIdentity.Role.CAPTION)), color = col)
                }
            }
        }
        // تبديل الوضع بيحرّك حجم الخط وارتفاع السطر بمواصفة ZadMotion بدل ما يقفز فجأة.
        // [fontScale] هو تكبير المستخدم (A+/A−) فوق حجم الوضع نفسه: الوضع بيحدد الأساس،
        // والمستخدم بيزوّد أو يقلّل منه، والحدود من Reader.MIN_FONT/MAX_FONT.
        val fs by animateFloatAsState(
            DisplayModes.fontSp(mode).toFloat() * fontScale.coerceIn(Reader.MIN_FONT, Reader.MAX_FONT),
            MotionSpec.motionSpec(reduce, tween(ZadMotion.ENTER_MS, easing = ZadMotion.EASING)), label = "reader-fs")
        val lh by animateFloatAsState(DisplayModes.lineHeight(mode).toFloat(), MotionSpec.motionSpec(reduce, tween(ZadMotion.ENTER_MS, easing = ZadMotion.EASING)), label = "reader-lh")
        val size = spx(fs)
        // قرار الوكيل 2026-12-10: الفقرة الفاضية جزء من تنسيق النص المنقول، فما بتتشالش من القائمة —
        // بتترسم مسافة. كده فضاء الفهارس واحد في الستة كلهم، و«الموضع يتبعك» بيشتغل بين أى وضعين.
        val body: List<String> = when (mode) {
            DisplayModes.Mode.Page -> DisplayModes.pages(paras)
            else -> paras
        }
        val half = (body.size + 1) / 2
        // كل عمود ليه حالته: التمرير المشترك بيكسر توقّع إن كل عمود مستقل.
        val colA = androidx.compose.foundation.lazy.rememberLazyListState()
        val colB = androidx.compose.foundation.lazy.rememberLazyListState()
        androidx.compose.runtime.LaunchedEffect(pending, mode) {
            if (mode == DisplayModes.Mode.Columns && pending >= 0) {
                colA.scrollToItem(pending.coerceIn(0, (half - 1).coerceAtLeast(0)))
                colB.scrollToItem((pending - half).coerceAtLeast(0))
                pending = -1
            }
        }
        if (mode == DisplayModes.Mode.Columns) {
            // Two columns on the same text: the paragraphs are split, never duplicated. كل عمود بحالته.
            Row(Modifier.fillMaxSize().testTag("${tag}_body_columns")) {
                val parts = listOf(body.subList(0, half), body.subList(half, body.size))
                parts.forEachIndexed { ci, part ->
                    LazyColumn(Modifier.weight(1f).fillMaxSize(), state = if (ci == 0) colA else colB) {
                        items(part.size, key = { it }) { i ->
                            val abs = if (ci == 0) i else half + i
                            Paragraph(part[i], ink, size, lh, dpx(ZadIdentity.space(2)), "${tag}_col_p_$i", if (abs == hlPara) hlRange else null, onWord,
                                onLongPress?.let { f -> { off: Int -> f(abs, off) } })
                        }
                    }
                }
            }
        } else LazyColumn(Modifier.fillMaxSize().testTag("${tag}_body_${mode.id}")) {
            items(body.size, key = { it }) { i ->
                Paragraph(body[i], ink, size, lh, dpx(ZadIdentity.space(4)), "${tag}_p_$i", if (i == hlPara) hlRange else null, onWord,
                            onLongPress?.let { f -> { off: Int -> f(i, off) } })
            }
        }
    }
}

/**
 * فقرة واحدة في أى وضع. الفقرة الفاضية بتترسم **مسافة** بنفس ارتفاع السطر (مش سطر فاضى بيتشال)،
 * فشكل الصفحة المنقولة بيفضل زى ما هو، وفهارس الفقرات واحدة في كل الأوضاع.
 */
@Composable
private fun Paragraph(text: String, ink: Color, size: androidx.compose.ui.unit.TextUnit, lh: Float,
                      hPad: androidx.compose.ui.unit.Dp, tag: String, hl: IntRange? = null,
                      onWord: ((String) -> Unit)? = null, onLongPress: ((Int) -> Unit)? = null) {
    if (text.isBlank()) {
        androidx.compose.foundation.layout.Spacer(
            Modifier.fillMaxWidth().padding(horizontal = hPad, vertical = dpx(ZadIdentity.space(1)))
                .height(dpx(lh)).testTag(tag + "_blank"))
    } else {
        val mod = Modifier.fillMaxWidth().padding(horizontal = hPad, vertical = dpx(ZadIdentity.space(1))).testTag(tag)
        if (hl == null || hl.isEmpty()) {
            // نفس الـText بالحرف، بس بيحوّل نقطة اللمس لكلمة ([WordTapText]) عشان المعجم يفتح.
            if (onWord != null) {
                WordTapText(text, ink, size, spx(lh), null, androidx.compose.ui.text.style.TextAlign.Unspecified,
                    modifier = mod, onWord = onWord, onLongPressOffset = onLongPress)
            } else Text(text, color = ink, fontSize = size, lineHeight = spx(lh), modifier = mod)
        } else {
            // نفس خط التطبيق المشحون اللي بيستخدمه Text، وعليه خلفية الكلمة من غير لمس حرف منها.
            val marked = highlighted(text, hl, zadPalette().primary.copy(alpha = MARK_ALPHA))
            if (onWord != null) {
                WordTapText(text, ink, size, spx(lh), null, androidx.compose.ui.text.style.TextAlign.Unspecified,
                    modifier = mod, annotated = marked, onWord = onWord, onLongPressOffset = onLongPress)
            } else androidx.compose.material3.Text(
                marked, color = ink, fontSize = size, lineHeight = spx(lh), modifier = mod)
        }
    }
}

/** لون تظليل الكلمة اللي بتتقرا صوتيًا: شفاف فوق النص، والنص نفسه ما بيتغيّرش. */
private const val MARK_ALPHA = 0.28f

/** النص بخط التطبيق المشحون كما هو، ولو فيه مدى كلمة بيتظلّل خلفه من غير ما نلمس حرفًا منه. */
@Composable
private fun highlighted(text: String, hl: IntRange, mark: Color): androidx.compose.ui.text.AnnotatedString {
    val base = AppFont.annotated(androidx.compose.ui.platform.LocalContext.current, text,
        Theme22Material.active(), false)
    val s = hl.first.coerceIn(0, text.length)
    val e = (hl.last + 1).coerceIn(s, text.length)
    if (e <= s) return base
    return androidx.compose.ui.text.buildAnnotatedString {
        append(base)
        addStyle(androidx.compose.ui.text.SpanStyle(background = mark), s, e)
    }
}
