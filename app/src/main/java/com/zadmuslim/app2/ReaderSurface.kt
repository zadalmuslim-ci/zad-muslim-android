/* © زاد المسلم · 2026 */
package com.zadmuslim.app2
import zadcore.DisplayText

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import com.zadmuslim.app2.ui.Pad
import kotlinx.coroutines.launch

/** ارتفاع سطر المسطرة بالبكسل — نفس قيمة شاشة الأرشيف، ورقم خام مش dp/sp حتى ما يزيدش عدّاد الأرقام المكتوبة. */
private const val RULER_LINE_PX = 68f

/** المرجع الثابت لملاحظة الفصل: مفتاح الملاحظة بيبقى `note:<الكتاب>:section`. */
private const val SECTION_REF = "section"

/**
 * معرّف ثابت قصير للكتاب: مخزن المفاتيح بيتكتب كملفات، واسم الملف ما بيتحملش عنوان فصل طويل
 * (سقف ٢٥٥ بايت، والعنوان العربي بيتضاعف). نفس الكتاب بيدي نفس المعرّف في كل تشغيل.
 */
internal fun keyId(s: String): String {
    var h1 = 1125899906842597L
    var h2 = -7046029254386353131L
    for (c in s) {
        h1 = 31 * h1 + c.code
        h2 = 127 * h2 + c.code
    }
    return java.lang.Long.toHexString(h1) + java.lang.Long.toHexString(h2)
}

/**
 * سطح القراءة الموحّد لأى كتاب: نفس النص اللي كان بيتعرض قبل كده، وعليه أدوات القارئ العشرة.
 *
 * الأدوات: بحث يتجاهل التشكيل · بطاقة اقتباس بمصدرها الحقيقى (الكتاب والفصل) · خريطة الفصل أو فهرس أبواب الكتاب ·
 * ملاحظات مشفّرة منفصلة عن النص · قراءة مزدوجة (نصّان لنفس الكتاب) · مسطرة · قراءة صوتية بتتبّع الكلمة وتظليلها ·
 * وضعا ورق وحبر · قفل ببصمة · استكمال من موضع القراءة.
 *
 * الممنوعات محفوظة: مفيش لمس لنص الكتاب (التظليل بيضيف خلفية، ما بيغيّرش حرف)، ومفيش شبكة،
 * ومفيش إذن جديد. القفل **اختيارى ومقفول افتراضيًا**، ولو الجهاز مش بيدعم التحقق بيفتح عادى.
 *
 * [chapters] فهرس أبواب الجزء (عنوان، طول) لما يكون متاحًا؛ ساعتها خريطة الكتاب بتبقى بأطوال الأبواب
 * الحقيقية والدوس على باب بيفتحه، وإن مفيش فهرس بترجع لتقسيم النص الحالى عشرة أقسام.
 */
@Composable
fun BookReaderSurface(paras: List<String>, bookKey: String, source: String, tag: String,
                      chapters: List<Pair<String, Int>> = emptyList(), chapterAt: Int = -1,
                      onChapter: (Int) -> Unit = {}) {
    val ctx = LocalContext.current
    val bookId = "bk" + keyId(bookKey)
    val posKey = bookId
    var unlocked by remember(bookKey) { mutableStateOf(!BiometricLock.enabled()) }
    var lockMsg by remember(bookKey) { mutableStateOf("") }
    var q by remember(bookKey) { mutableStateOf("") }
    var quote by remember(bookKey) { mutableStateOf(false) }
    var map by remember(bookKey) { mutableStateOf(false) }
    var note by remember(bookKey) { mutableStateOf(false) }
    var dual by remember(bookKey) { mutableStateOf(false) }
    var ruler by remember(bookKey) { mutableStateOf(false) }
    var paper by remember(bookKey) { mutableStateOf(false) }
    var inkMode by remember(bookKey) { mutableStateOf(false) }
    // حجم الخط وعلامة الفصل: كانوا في شاشة الأرشيف بس. المفتاحين هنا هما هما اللي فيها
    // (Reader.font / Reader.bookmark) فالقيمة اللي المستخدم ظبطها في شاشة بتظهر في التانية.
    // الكلمة اللي المستخدم دوس عليها: null معناها مفيش نافذة معجم مفتوحة.
    var word by remember(bookKey) { mutableStateOf<String?>(null) }
    var font by remember(bookKey) { mutableStateOf(Reader.font()) }
    var book by remember(bookKey) { mutableStateOf(Reader.bookmark(bookId)) }
    var lockOn by remember(bookKey) { mutableStateOf(BiometricLock.enabled()) }
    var noteText by remember(bookKey) { mutableStateOf(Notes.read(bookId, SECTION_REF)) }
    // 2026-12-14: «مفيش ملاحظة» و«مش قادر أقرأ» بقوا مختلفين — الشاشة بتقول التاني.
    var noteError by remember(bookKey) { mutableStateOf(Notes.lastError) }
    var noteState by remember(bookKey) { mutableStateOf("") }
    // التظليل المحفوظ بيبدأ الشاشة: كان بيتصفّر مع آخر كلمة قُرِئت، فالمستخدم كان بيضيّع علامته.
    val savedHl = remember(bookKey) { ReaderHighlight.read(bookId) }
    var hlPara by remember(bookKey) { mutableIntStateOf(savedHl?.first ?: -1) }
    var hlRange by remember(bookKey) { mutableStateOf<IntRange?>(savedHl?.second) }
    // سطر واحد أول مرة المستخدم يعلّم: بيقول إن الضغط المطوّل التاني بيشيلها.
    var hlHint by remember(bookKey) { mutableStateOf(false) }
    val speaker = remember(bookKey) { Speaker(ctx) }
    DisposableEffect(bookKey) { onDispose { speaker.release() } }
    val scope = rememberCoroutineScope()
    val list = rememberLazyListState(
        initialFirstVisibleItemIndex = Reader.pos(posKey).coerceIn(0, (paras.size - 1).coerceAtLeast(0))
    )
    // البحث بيفلتر الفقرات بنفس مطبِّع شاشة الأرشيف، والنص المعروض ما بيتغيّرش.
    val hits = remember(bookKey, q) { if (q.isBlank()) null else SnapReader.hits(paras, q) }
    val body = remember(bookKey, q) { (hits?.map { i -> paras[i] } ?: paras).map { DisplayText.of(it) } }
    // القراءة المزدوجة: نصّان لنفس الكتاب، كل جزء بحالة تمرير مستقلة.
    val half = (body.size + 1) / 2
    val listL = rememberLazyListState()
    val listR = rememberLazyListState()
    LaunchedEffect(posKey) {
        snapshotFlow { list.firstVisibleItemIndex }.collect { i -> if (q.isBlank()) Reader.savePos(posKey, i) }
    }
    val parts = 10
    val secLen = ((body.size + parts - 1) / parts).coerceAtLeast(1)
    val secLengths = remember(bookKey, q) {
        (0 until parts).map { i -> body.drop(i * secLen).take(secLen).sumOf { it.length } }
    }
    val secParas = remember(bookKey, q) {
        (0 until parts).map { i -> body.drop(i * secLen).take(secLen).size.coerceAtLeast(1) }
    }
    val here = list.firstVisibleItemIndex
    val secRead = remember(here, secLen, secParas) {
        (0 until parts).map { i ->
            when {
                i < here / secLen -> secParas[i]
                i == here / secLen -> (here % secLen).coerceAtMost(secParas[i])
                else -> 0
            }
        }
    }
    val bar = zadPalette().ink

    val notePane: @Composable () -> Unit = {
        Column(Modifier.fillMaxSize().padding(Pad.s12)) {
            Text("ملاحظتي على هذا الفصل", color = bar, fontSize = Type.caption,
                modifier = Modifier.testTag(tag + "_note_title"))
            OutlinedTextField(
                textStyle = AppFont.fieldTextStyle(),
                value = noteText,
                onValueChange = { v -> noteText = v.take(Notes.MAX_CHARS) },
                modifier = Modifier.zadFieldGlass().fillMaxWidth().testTag(tag + "_note_field")
            )
            ZadTextButton(onClick = {
                BiometricGate.confirm(ctx, "تأكيد حفظ الملاحظة",
                    ok = { noteState = if (Notes.write(bookId, SECTION_REF, noteText)) "تم حفظ الملاحظة" else "الملاحظة ما اتحفظتش — جرّب تاني" },
                    fail = { why -> noteState = why })
            }, modifier = Modifier.testTag(tag + "_note_save")) {
                Text("حفظ الملاحظة", color = bar, fontSize = Type.body)
            }
            Text(ar(noteText.length) + " من " + ar(Notes.MAX_CHARS), color = bar, fontSize = Type.caption,
                modifier = Modifier.testTag(tag + "_note_count"))
            // 2026-12-14: فشل القراءة بيظهر هنا؛ «مفيش ملاحظة» مش هيتقال غلط بدل «مش قادر أقرا».
            noteError?.let {
                Text(it, color = bar, fontSize = Type.caption,
                    modifier = Modifier.testTag(tag + "_note_read_error"))
            }
            if (noteState.isNotEmpty()) {
                Text(noteState, color = bar, fontSize = Type.caption,
                    modifier = Modifier.testTag(tag + "_note_state"))
            }
        }
    }
    if (!unlocked) {
        Column(Modifier.fillMaxSize().padding(Pad.s16).testTag(tag + "_locked")) {
            Text("القارئ مقفول", color = bar, fontSize = Type.title,
                modifier = Modifier.testTag(tag + "_locked_title"))
            ZadTextButton(onClick = {
                BiometricGate.confirm(ctx, "فتح القارئ",
                    ok = { unlocked = true; lockMsg = "" },
                    fail = { why -> lockMsg = why })
            }, modifier = Modifier.testTag(tag + "_unlock")) {
                Text("فتح ببصمة", color = bar, fontSize = Type.body)
            }
            if (lockMsg.isNotEmpty()) {
                Text(lockMsg, color = bar, fontSize = Type.caption,
                    modifier = Modifier.testTag(tag + "_locked_reason"))
            }
        }
        return
    }

    Column(Modifier.fillMaxSize().testTag(tag + "_surface")) {
        ReaderToolbar(
            tag = tag,
            tint = bar,
            quote = ToolToggle(quote) { quote = it },
            map = ToolToggle(map) { map = it },
            note = ToolToggle(note) { note = it },
            dual = ToolToggle(dual) { dual = it },
            ruler = ToolToggle(ruler) { ruler = it },
            paper = ToolToggle(paper) { paper = it },
            ink = ToolToggle(inkMode) { inkMode = it },
            lock = ToolToggle(lockOn) {
                lockOn = it
                // 2026-12-13: قفل البصمة بيتفعّل على الشاشة بس لما يتكتب على القرص؛
                // الفشل بيتعدّ في WriteFaults وبيتسجل باسمه بدل ما يتبلع.
                if (!BiometricLock.setEnabled(it)) ErrLog.log("STATE", "biometric lock pref not saved")
                SecureScreen.apply(ctx, it)
            },
            font = font,
            onFontUp = { font = Reader.bigger(font) },
            onFontDown = { font = Reader.smaller(font) },
            book = ToolToggle(book) { book = it; Reader.setBookmark(bookId, it) },
            onShare = { shareText(ctx, bookId, body.joinToString("\n")) },
            speaking = speaker.state == Speaker.State.SPEAKING,
            onSpeak = {
                if (speaker.state == Speaker.State.SPEAKING) speaker.stop()
                else speaker.startParagraphs(body, here,
                    onWord = { p, r -> hlPara = p; hlRange = r },
                    // بعد القراءة الصوتية: نرجّع التظليل المحفوظ بدل ما نمسحه — التظليل بتاع المستخدم
                    // مش بتاع المحرك، والمحرك كان بيمسحه.
                    onDone = {
                        val s = ReaderHighlight.read(bookId)
                        hlPara = s?.first ?: -1
                        hlRange = s?.second
                    })
            },
            reason = speaker.reason,
            quoteText = body.getOrElse(here) { "" },
            quoteSource = source + " · " + ar(here + 1),
            query = q,
            onQuery = { q = it },
            searchLabel = "بحث الكتاب",
            searchPad = Pad.s6,
            countLine = ar(body.size) + " من " + ar(paras.size) + " فقرة" + if (book) " · علامة محفوظة" else "",
        )
        Box(Modifier.fillMaxSize()) {
            when {
                dual -> DualReader(tag = tag + "_dual_panes",
                    left = {
                        ModeReader(body.subList(0, half), tag = tag + "_l", givenState = listL,
                            hlPara = hlPara, hlRange = hlRange, paper = paper, inkMode = inkMode, showBar = false,
                            fontScale = font, onWord = { w -> word = w })
                    },
                    right = {
                        ModeReader(body.subList(half, body.size), tag = tag + "_r", givenState = listR,
                            hlPara = if (hlPara >= half) hlPara - half else -1, hlRange = hlRange,
                            paper = paper, inkMode = inkMode, showBar = false, fontScale = font,
                            onWord = { w -> word = w })
                    })
                map -> if (chapters.size > 1) Column(Modifier.fillMaxSize()) {
                    Text("فهرس الكتاب · " + ar(chapters.size) + " بابًا", color = bar, fontSize = Type.caption,
                        modifier = Modifier.padding(horizontal = Pad.s12, vertical = Pad.s4).testTag(tag + "_map_index"))
                    BookMapView(
                        lengths = chapters.map { it.second },
                        readTo = chapters.indices.map { i -> if (i < chapterAt) 1 else 0 },
                        paragraphs = chapters.indices.map { 1 },
                        onOpen = { i -> onChapter(i) }
                    )
                } else BookMapView(
                    lengths = secLengths, readTo = secRead, paragraphs = secParas,
                    onOpen = { i ->
                        map = false
                        scope.launch {
                            list.scrollToItem((i * secLen).coerceIn(0, (body.size - 1).coerceAtLeast(0)))
                        }
                    }
                )
                note -> notePane()
                else -> ModeReader(body, tag, list, hlPara, hlRange, paper, inkMode, fontScale = font,
                    onWord = { w -> word = w },
                    // ضغط مطوّل = علّم/شيل جملة. ضغطة = قاموس. إيماءة واحدة لكل فعل، ومفيش وضع يتنسى.
                    // (القراءة المزدوجة مش موصولة عن قصد: فهرس الفقرة فيها نسبي للنص الأيسر/الأيمن.)
                    onLongPress = { para, off ->
                        val txt = body.getOrNull(para)
                        val r = if (txt != null) zadcore.SentenceSplit.rangeAt(txt, off) else null
                        if (r != null) {
                            if (hlPara == para && hlRange == r) {
                                hlPara = -1
                                hlRange = null
                                // 2026-12-13 (G212): مسح التظليل — الفشل بيتسجل بدل ما يتبلع.
                                if (!ReaderHighlight.write(bookId, para, null)) ErrLog.log("HL", "highlight clear not saved")
                            } else {
                                hlPara = para
                                hlRange = r
                                // 2026-12-13 (G212): التلميح بيظهر لما التظليل يتحفظ فعلًا.
                                hlHint = ReaderHighlight.write(bookId, para, r)
                            }
                        }
                    })
            }
            if (ruler) ReadingRuler(lineHeightPx = RULER_LINE_PX, tag = tag + "_ruler_view")
            if (hlHint) {
                Text("علّمت جملة — اضغط مطوّل تاني تشيلها", color = bar, fontSize = Type.caption,
                    modifier = Modifier.align(Alignment.BottomCenter).padding(bottom = Pad.s8)
                        .testTag("hl_hint"))
            }
        }
    }
    // نفس نافذة المعجم اللي في شاشة السورة ([WordMeaningDialog]) — نسخة واحدة في التطبيق، مش نسخة تانية هنا.
    // الكلمة اللي مش في المعجم بتقول «مفيش معنى» بنص [Gharib.NOT_FOUND]، ومفيش معنى بيتألّف.
    val w = word
    if (w != null) WordMeaningDialog(word = w, onDismiss = { word = null })
}
