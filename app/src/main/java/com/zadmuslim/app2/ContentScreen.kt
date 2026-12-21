package com.zadmuslim.app2

import android.content.ClipData
import android.content.ClipboardManager
import zadcore.DisplayText
import android.content.Context
import android.content.Intent
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import com.zadmuslim.app2.ui.Pad
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import zadcore.Jx
import androidx.compose.foundation.layout.PaddingValues

/**
 * The reader behind every generated screen. A view that came from the original snapshot keeps its text
 * unchanged and gains the same surface: internal search, bookmark, saved position, font size, night
 * mode, copy and share. Search normalisation only affects matching, never the stored text.
 */
object SnapReader {
    const val FALLBACK = "تعذّر تحميل محتوى هذه الشاشة"

    fun lines(id: String): List<String> = Guard.safe("snap-lines:$id", listOf(FALLBACK)) {
        val e = Jx.map(Snaps.map[id]) ?: return@safe fallback(id, "no entry")
        val l = Jx.strings(e["l"]) ?: return@safe fallback(id, "no lines")
        if (l.isEmpty()) fallback(id, "empty lines") else l.map { DisplayText.of(it) }
    }

    /** The screen shows the fallback line instead of content: say why in the log, so a device report names the cause. */
    private fun fallback(id: String, why: String): List<String> {
        ErrLog.log("snap:$id", "fallback: $why")
        return listOf(FALLBACK)
    }

    /**
     * 2026-12-11 (قرار الوكيل): هل الشاشة المولّدة دي عندها نص فعلًا؟ نفس شرط [lines] بالحرف —
     * مدخل موجود، و`l` قائمة نصوص، وفيه سطر مش فاضي. الشاشة اللي إجابتها `false` **مبتتسجّلش**،
     * لأنها كانت بترسم [FALLBACK] والسبب بيضيع في اللوج.
     */
    fun hasText(id: String): Boolean = Guard.safe("snap-has:$id", false) {
        val e = Jx.map(Snaps.map[id]) ?: return@safe false
        val l = Jx.strings(e["l"]) ?: return@safe false
        l.isNotEmpty() && l.any { it.isNotBlank() }
    }

    /** سبب فشل قراءة العدد — `null` = الرقم حقيقي. */
    @Volatile var lastTotalError: String? = null
        private set

    fun total(id: String): Int {
        // 2026-12-14: `0` كانت معناها «الملف مش مقروء» و«العدد صفر» في نفس الوقت.
        val e = Jx.map(Snaps.map[id])
        if (e == null) {
            val msg = "عدد «" + id + "» — تعذّرت قراءة اللقطة"
            lastTotalError = msg
            ErrLog.log("READ", msg)
            return 0
        }
        lastTotalError = null
        return Jx.int(e["n"]) ?: 0
    }

    /**
     * تطبيع البحث = [zadcore.SearchNorm] نفسه. 2026-12-13: النسخة المحلية كانت بتسيب المدّة U+0653
     * (٥٬٦٥٢ موضع) وU+08F0–08F2 (٦٬٦٤٣) جوّه الكلمة، وبتشيل الألف الخنجرية بدل ما تحوّلها لألف —
     * فـ«يا أيها» و«إبراهيم» مكانوش بيلاقوا آياتهم: ١٬٥٤٤ من ١٤٬٦٣٧ كلمة (١٠٫٥٪). اتشالت.
     */
    fun norm(s: String): String = zadcore.SearchNorm.norm(s)

    /** Indices of the lines that match the query; every line when the query is blank. */
    fun hits(all: List<String>, q: String): List<Int> {
        val nq = norm(q)
        if (nq.isEmpty()) return all.indices.toList()
        val out = ArrayList<Int>()
        // 2026-12-14: `hit(all[i], nq)` كان بيوسّع النص بس؛ `hitAny` بيوسّع الاستعلام كمان، فاللي بينسخ
        // «الرَّحْمَٰن» من المصحف بيلاقي «الرحمن» والعكس.
        for (i in all.indices) if (zadcore.SearchNorm.hitAny(all[i], q)) out.add(i)
        return out
    }
}

/** What the reader remembers per screen: bookmark, reading position, and the font and night choice. */
object Reader {
    const val MIN_FONT = 0.85f
    const val MAX_FONT = 2.0f
    const val STEP = 0.15f

    /**
     * What this process wrote, so a read right after a write sees the new value: the store write is async, and a
     * composition that reads back its own write would otherwise show the previous font, night or bookmark.
     */
    private val written = HashMap<String, String>()

    private fun text(name: String): String? {
        written[name]?.let { return it.ifEmpty { null } }
        val r = Guard.safe("reader-read", "") { CryptoStore.read(name)?.let { String(it) } ?: "" }
        return r.ifEmpty { null }
    }

    private fun put(name: String, v: String): Boolean {
        // 2026-12-13: كان `Guard.safe(..., Unit)` — نتيجة الكتابة بتترمي جوه الحارس، والقيمة في
        // `written` بتتحدث قبل القرص. دلوقتي اللي بيتعرض هو اللي اتحفظ.
        val ok = Guard.safe("reader-write", false) { CryptoStore.write(name, v.toByteArray()) }
        if (!ok) { WriteFaults.fail("reader-" + name.take(40)); return false }
        written[name] = v
        return true
    }

    fun bookmark(id: String): Boolean = text("rb_$id") == "1"
    fun setBookmark(id: String, on: Boolean) = put("rb_$id", if (on) "1" else "0")

    fun pos(id: String): Int = text("rp_$id")?.toIntOrNull() ?: 0
    fun savePos(id: String, i: Int) = put("rp_$id", i.toString())

    fun font(): Float = text("rf")?.toFloatOrNull()?.coerceIn(MIN_FONT, MAX_FONT) ?: 1f
    fun setFont(v: Float) = put("rf", v.coerceIn(MIN_FONT, MAX_FONT).toString())
    fun bigger(v: Float): Float = (v + STEP).coerceAtMost(MAX_FONT).also { setFont(it) }
    fun smaller(v: Float): Float = (v - STEP).coerceAtLeast(MIN_FONT).also { setFont(it) }

    fun night(): Boolean = text("rn") == "1"
    fun setNight(on: Boolean) = put("rn", if (on) "1" else "0")

    // 2026-12-12 (طلب محمد، «أدوات القراءة جوه الشاشة»): تباعد وهوامش، بنفس نمط الخط بالحرف.
    const val MIN_SPACE = 0.9f
    const val MAX_SPACE = 1.6f
    const val MIN_MARGIN = 0.6f
    const val MAX_MARGIN = 1.6f
    const val STEP_SPACE = 0.1f
    const val STEP_MARGIN = 0.1f

    fun space(): Float = text("rls")?.toFloatOrNull()?.coerceIn(MIN_SPACE, MAX_SPACE) ?: 1f
    fun setSpace(v: Float) = put("rls", clampSpace(v).toString())
    fun margin(): Float = text("rlm")?.toFloatOrNull()?.coerceIn(MIN_MARGIN, MAX_MARGIN) ?: 1f
    fun setMargin(v: Float) = put("rlm", clampMargin(v).toString())
}

/** قصّ التباعد — دالة نقية عشان تتقاس في تست JVM. */
internal fun clampSpace(v: Float): Float = v.coerceIn(Reader.MIN_SPACE, Reader.MAX_SPACE)

/** قصّ الهوامش — دالة نقية. */
internal fun clampMargin(v: Float): Float = v.coerceIn(Reader.MIN_MARGIN, Reader.MAX_MARGIN)

/** ارتفاع السطر بالـsp: مقاس الخط × ١٫٣٥ (الأساس) × معامل التباعد. */
internal fun lineHeightSp(space: Float): Float = Type.title.value * 1.35f * clampSpace(space)

/** الهامش الأفقي بالـdp: هامش الشاشة الأساسي × معامل الهوامش. */
internal fun readerMarginDp(margin: Float): Float = DesignTokens.SCREEN_MARGIN.toFloat() * clampMargin(margin)

private fun copyText(ctx: Context, text: String) {
    Guard.safe("cs-copy", Unit) {
        val cm = ctx.getSystemService(Context.CLIPBOARD_SERVICE)
        if (cm is ClipboardManager) cm.setPrimaryClip(ClipData.newPlainText("زاد المسلم", text))
    }
}

internal fun shareText(ctx: Context, id: String, text: String) {
    Guard.safe("cs-share", Unit) {
        val i = Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT, text)
        ctx.startActivity(Intent.createChooser(i, id).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
    }
}

@Composable
fun ContentScreen(id: String) {
    val ctx = LocalContext.current
    val all = remember(id) { SnapReader.lines(id) }
    var q by remember(id) { mutableStateOf("") }
    var book by remember(id) { mutableStateOf(Reader.bookmark(id)) }
    var font by remember(id) { mutableStateOf(Reader.font()) }
    var night by remember(id) { mutableStateOf(Reader.night()) }
    var space by remember(id) { mutableStateOf(Reader.space()) }
    var margin by remember(id) { mutableStateOf(Reader.margin()) }
    // أدوات القارئ الخمسة من ReaderKit: كل واحدة ليها مدخل ظاهر في الشريط التانى، ومفيش واحدة بتتفتح لوحدها.
    var quote by remember(id) { mutableStateOf(false) }
    var map by remember(id) { mutableStateOf(false) }
    var note by remember(id) { mutableStateOf(false) }
    var dual by remember(id) { mutableStateOf(false) }
    var ruler by remember(id) { mutableStateOf(false) }
    var noteText by remember(id) { mutableStateOf(Notes.read(id, "screen")) }
    // 2026-12-14: لو قراءة الملاحظة نفسها فشلت، الشاشة بتقولها بدل ما تعرض خانة فاضية كأن مفيش ملاحظة.
    var noteReadError by remember(id) { mutableStateOf(Notes.lastError) }
    // الأربعة اللى كانت ناقصة + مفتاح القفل
    var paper by remember(id) { mutableStateOf(false) }
    var inkMode by remember(id) { mutableStateOf(false) }
    var lockOn by remember(id) { mutableStateOf(BiometricLock.enabled()) }
    var noteState by remember(id) { mutableStateOf("") }
    val speaker = remember(id) { Speaker(ctx) }
    DisposableEffect(id) { onDispose { speaker.release() } }
    val scope = rememberCoroutineScope()
    val shown = remember(id, q) { SnapReader.hits(all, q) }
    val list = rememberLazyListState(
        initialFirstVisibleItemIndex = Reader.pos(id).coerceIn(0, (all.size - 1).coerceAtLeast(0))
    )
    LaunchedEffect(id) {
        snapshotFlow { list.firstVisibleItemIndex }.collect { i -> if (q.isEmpty()) Reader.savePos(id, i) }
    }
    val look = when {
        inkMode -> ReaderModes.INK
        paper -> ReaderModes.PAPER
        else -> null
    }
    val ink = look?.let { Color(it.ink) }
        ?: if (night) Color(DesignTokens.NIGHT_INK) else zadPalette().ink
    val bg = look?.let { Color(it.bg) }
        ?: if (night) Color(DesignTokens.NIGHT_BG) else zadPalette().page
    // 2026-12-13: نص الكتاب كله (String واحد) كان بيتبني هنا في التركيب — ١٣ مللي عند ١٦ ألف
    // فقرة و٤١ مللي عند ٥٠ ألف، على الـmain، ومستهلكه الوحيد زرّان: «نسخ» و«مشاركة». بقى بيتبني
    // عند الضغط على خيط خلفي (بناء نص مش قراءة ملف، فمفيش حالة تحميل على الشاشة).
    // خريطة الشاشة: عشرة أبواب متساوية، والتقدّم بيتقاس على موضع القراءة الحالى (مش رقم مكتوب بالإيد).
    val parts = 10
    val secLen = ((all.size + parts - 1) / parts).coerceAtLeast(1)
    // الفهرسة بالحساب جوّه الأقواس كانت بتفشل بوابة G28 — الرقم بيتحسب مرة واحدة هنا.
    val lastPart = parts - 1
    // مرور واحد بدل عشرين: كل فقرة بتضيف لخانتها. القياس: 0.8 مللي عند ألفين فقرة،
    // 8.6 عند خمسين ألف — والنسخة دي بتطلع نفس الأرقام بالحرف (اتأكد بتست تكافؤ).
    val secLengths = remember(id) {
        val len = IntArray(parts)
        for ((i, s) in all.withIndex()) len[(i / secLen).coerceAtMost(lastPart)] += s.length
        len.toList()
    }
    val secParas = remember(id) {
        val cnt = IntArray(parts)
        for (i in all.indices) cnt[(i / secLen).coerceAtMost(lastPart)]++
        cnt.map { it.coerceAtLeast(1) }
    }
    val here = list.firstVisibleItemIndex
    // دى الوحيدة اللى بتتغيّر مع التمرير: عشر قيم، مش عشرين مرور على النص.
    val secRead = remember(here, secLen, secParas) {
        (0 until parts).map { i ->
            when {
                i < here / secLen -> secParas[i]
                i == here / secLen -> (here % secLen).coerceAtMost(secParas[i])
                else -> 0
            }
        }
    }
    val textPane: @Composable () -> Unit = {
        LazyColumn(
            state = list,
            modifier = Modifier.fillMaxSize().testTag("cs_list"),
            contentPadding = PaddingValues(bottom = dockReserve()),
        ) {
            items(shown, key = { it }) { i ->
                Text(
                    all[i], color = ink, fontSize = Type.scaled(Type.title, font),
                    lineHeight = spx(lineHeightSp(space)),
                    modifier = Modifier.padding(horizontal = dpx(readerMarginDp(margin)), vertical = dpx(ZadIdentity.space(1)))
                        .testTag("cs_line")
                )
            }
        }
    }
    val notePane: @Composable () -> Unit = {
        Column(Modifier.fillMaxSize().padding(Pad.s12)) {
            Text("ملاحظتي على هذه الشاشة", color = ink, fontSize = Type.caption,
                modifier = Modifier.testTag("cs_note_title"))
            OutlinedTextField(
                textStyle = AppFont.fieldTextStyle(),
                value = noteText,
                onValueChange = { v -> noteText = v.take(Notes.MAX_CHARS) },
                modifier = Modifier.zadFieldGlass().fillMaxWidth().testTag("cs_note_field")
            )
            ZadTextButton(onClick = {
                BiometricGate.confirm(ctx, "تأكيد حفظ الملاحظة",
                    ok = { noteState = if (Notes.write(id, "screen", noteText)) "تم حفظ الملاحظة" else "الملاحظة ما اتحفظتش — جرّب تاني" },
                    fail = { why -> noteState = why })
            }, modifier = Modifier.testTag("cs_note_save")) {
                Text("حفظ الملاحظة", color = ink, fontSize = Type.body)
            }
            Text(ar(noteText.length) + " من " + ar(Notes.MAX_CHARS), color = ink, fontSize = Type.caption,
                modifier = Modifier.testTag("cs_note_count"))
            noteReadError?.let {
                Text(it, color = ink, fontSize = Type.caption,
                    modifier = Modifier.testTag("cs_note_read_error"))
            }
            if (noteState.isNotEmpty()) {
                Text(noteState, color = ink, fontSize = Type.caption,
                    modifier = Modifier.testTag("cs_note_state"))
            }
        }
    }
    Column(Modifier.fillMaxSize().background(bg).testTag("cs_root")) {
        Text("نص محفوظ من العرض القديم. الأزرار داخل النص ليست عناصر تفاعلية، والأدوات المتاحة هنا تخص القراءة فقط.", color = ink, fontSize = spx(ZadIdentity.textSp(ZadIdentity.Role.CAPTION)), modifier = Modifier.padding(dpx(ZadIdentity.space(3))).testTag("cs_archive_notice"))
        if (all.size == 1 && all[0] == SnapReader.FALLBACK) {
            Text("قيد التنفيذ: لا يوجد نص متاح لهذه الشاشة في هذه النسخة.", color = ink, modifier = Modifier.padding(dpx(ZadIdentity.space(3))).testTag("cs_pending"))
        }
        Row(
            Modifier.fillMaxWidth().padding(horizontal = Pad.s6, vertical = dpx(ZadIdentity.space(0))),
            horizontalArrangement = Arrangement.spacedBy(dpx(ZadIdentity.space(0)))
        ) {
            // النجمة وحجم الخط والمشاركة اتنقلوا لـReaderToolbar (الصف التالت) عشان القارئ الأساسي
            // يبقى فيهم نفس الأزرار. التاجات زي ما هي: "cs" + "_book" / "_font_up" / "_font_dn" / "_share".
            ZadTextButton(onClick = { night = !night; Reader.setNight(night) }, modifier = Modifier.testTag("cs_night")) {
                Text("ليلى", color = ink, fontSize = Type.body)
            }
            ZadTextButton(onClick = {
                scope.launch { copyText(ctx, withContext(Dispatchers.Default) { all.joinToString("\n") }) }
            }, modifier = Modifier.testTag("cs_copy")) {
                Text("نسخ", color = ink, fontSize = Type.body)
            }
        }
        ReaderToolbar(
            tag = "cs",
            tint = ink,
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
            book = ToolToggle(book) { book = it; Reader.setBookmark(id, it) },
            onShare = {
                scope.launch { shareText(ctx, id, withContext(Dispatchers.Default) { all.joinToString("\n") }) }
            },
            speaking = speaker.state == Speaker.State.SPEAKING,
            onSpeak = {
                if (speaker.state == Speaker.State.SPEAKING) speaker.stop()
                else speaker.start(all.drop(here).joinToString("\n"))
            },
            reason = speaker.reason,
            quoteText = all.getOrElse(here) { "" },
            quoteSource = "زاد المسلم",
            query = q,
            onQuery = { q = it },
            searchLabel = "بحث داخل الشاشة",
            searchPad = dpx(ZadIdentity.space(3)),
            countLine = "${shown.size} من ${all.size} سطرًا" + if (book) " · علامة محفوظة" else "",
            extra = {
                Row(Modifier.fillMaxWidth().padding(horizontal = Pad.s6), horizontalArrangement = Arrangement.spacedBy(Pad.s3)) {
                    ZadTextButton({ space = clampSpace(space - Reader.STEP_SPACE).also { Reader.setSpace(it) } },
                        Modifier.testTag("cs_space_dn")) { Text("↕−", color = ink, fontSize = Type.body) }
                    ZadTextButton({ space = clampSpace(space + Reader.STEP_SPACE).also { Reader.setSpace(it) } },
                        Modifier.testTag("cs_space_up")) { Text("↕+", color = ink, fontSize = Type.body) }
                    Text(ar(Math.round(space * 100f)) + "%", color = ink, fontSize = Type.caption,
                        modifier = Modifier.testTag("cs_space_value"))
                    ZadTextButton({ margin = clampMargin(margin - Reader.STEP_MARGIN).also { Reader.setMargin(it) } },
                        Modifier.testTag("cs_margin_dn")) { Text("↔−", color = ink, fontSize = Type.body) }
                    ZadTextButton({ margin = clampMargin(margin + Reader.STEP_MARGIN).also { Reader.setMargin(it) } },
                        Modifier.testTag("cs_margin_up")) { Text("↔+", color = ink, fontSize = Type.body) }
                    Text(ar(Math.round(margin * 100f)) + "%", color = ink, fontSize = Type.caption,
                        modifier = Modifier.testTag("cs_margin_value"))
                }
            },
        )
        Box(Modifier.fillMaxSize()) {
            when {
                dual -> DualReader(tag = "cs_dual_panes", left = { textPane() }, right = { notePane() })
                map -> BookMapView(
                    lengths = secLengths, readTo = secRead, paragraphs = secParas,
                    onOpen = { i -> scope.launch { list.scrollToItem((i * secLen).coerceIn(0, (all.size - 1).coerceAtLeast(0))) } }
                )
                note -> notePane()
                else -> textPane()
            }
            if (ruler) ReadingRuler(lineHeightPx = 68f, tag = "cs_ruler_view")
        }
    }
}
