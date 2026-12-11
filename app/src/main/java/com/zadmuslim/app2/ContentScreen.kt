package com.zadmuslim.app2

import android.content.ClipData
import android.content.ClipboardManager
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
import kotlinx.coroutines.launch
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
        if (l.isEmpty()) fallback(id, "empty lines") else l
    }

    /** The screen shows the fallback line instead of content: say why in the log, so a device report names the cause. */
    private fun fallback(id: String, why: String): List<String> {
        ErrLog.log("snap:$id", "fallback: $why")
        return listOf(FALLBACK)
    }

    fun total(id: String): Int = Guard.safe("snap-total:$id", 0) {
        val e = Jx.map(Snaps.map[id]) ?: return@safe 0
        Jx.int(e["n"]) ?: 0
    }

    /** Folds the letters that Arabic writes several ways and drops the marks, so a search matches the eye. */
    fun norm(s: String): String {
        val b = StringBuilder(s.length)
        for (c in s) {
            val ch = c.code
            if ((ch in 0x064B..0x0652) || ch == 0x0670 || (ch in 0x06D6..0x06ED) || ch == 0x0640) continue
            when (ch) {
                0x0623, 0x0625, 0x0622, 0x0671 -> b.append('ا')
                0x0649 -> b.append('ي')
                0x0629 -> b.append('ه')
                else -> b.append(c.lowercaseChar())
            }
        }
        return b.toString().split(' ', '\u00a0', '\n', '\t').filter { it.isNotEmpty() }.joinToString(" ")
    }

    /** Indices of the lines that match the query; every line when the query is blank. */
    fun hits(all: List<String>, q: String): List<Int> {
        val nq = norm(q)
        if (nq.isEmpty()) return all.indices.toList()
        val out = ArrayList<Int>()
        for (i in all.indices) if (norm(all[i]).contains(nq)) out.add(i)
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

    private fun put(name: String, v: String) {
        written[name] = v
        Guard.safe("reader-write", Unit) { CryptoStore.writeAsync(name, v.toByteArray()) }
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
}

private fun copyText(ctx: Context, text: String) {
    Guard.safe("cs-copy", Unit) {
        val cm = ctx.getSystemService(Context.CLIPBOARD_SERVICE)
        if (cm is ClipboardManager) cm.setPrimaryClip(ClipData.newPlainText("زاد المسلم", text))
    }
}

private fun shareText(ctx: Context, id: String, text: String) {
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
    // أدوات القارئ الخمسة من ReaderKit: كل واحدة ليها مدخل ظاهر في الشريط التانى، ومفيش واحدة بتتفتح لوحدها.
    var quote by remember(id) { mutableStateOf(false) }
    var map by remember(id) { mutableStateOf(false) }
    var note by remember(id) { mutableStateOf(false) }
    var dual by remember(id) { mutableStateOf(false) }
    var ruler by remember(id) { mutableStateOf(false) }
    var noteText by remember(id) { mutableStateOf(Notes.read(id, "screen")) }
    // الأربعة اللى كانت ناقصة + مفتاح القفل + عارض الصفحات
    var paper by remember(id) { mutableStateOf(false) }
    var inkMode by remember(id) { mutableStateOf(false) }
    var scan by remember(id) { mutableStateOf(false) }
    var lockOn by remember(id) { mutableStateOf(BiometricLock.enabled()) }
    var noteState by remember(id) { mutableStateOf("") }
    val speaker = remember(id) { Speaker(ctx) }
    // مفيش مصدر صفحات ممسوحة في هذه النسخة، فالمدخل بيظهر حالة فاضية صادقة بدل صفحة وهمية.
    val scanCount = 0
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
    // النص كله ومقاييس الأبواب بتتحسب مرة واحدة لكل شاشة: `all` نفسه محفوظ بـ`id`، فمفتاحها `id` بس.
    val body = remember(id) { all.joinToString("\n") }
    // خريطة الشاشة: عشرة أبواب متساوية، والتقدّم بيتقاس على موضع القراءة الحالى (مش رقم مكتوب بالإيد).
    val parts = 10
    val secLen = ((all.size + parts - 1) / parts).coerceAtLeast(1)
    val secLengths = remember(id) { (0 until parts).map { i -> all.drop(i * secLen).take(secLen).sumOf { it.length } } }
    val secParas = remember(id) { (0 until parts).map { i -> all.drop(i * secLen).take(secLen).size.coerceAtLeast(1) } }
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
                    modifier = Modifier.padding(horizontal = dpx(DesignTokens.SCREEN_MARGIN.toFloat()), vertical = dpx(ZadIdentity.space(1)))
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
            Text("${noteText.length} من ${Notes.MAX_CHARS}", color = ink, fontSize = Type.caption,
                modifier = Modifier.testTag("cs_note_count"))
            if (noteState.isNotEmpty()) {
                Text(noteState, color = ink, fontSize = Type.caption,
                    modifier = Modifier.testTag("cs_note_state"))
            }
        }
    }
    val scanPane: @Composable () -> Unit = {
        Column(Modifier.fillMaxSize().padding(Pad.s12)) {
            Text("الصفحات الممسوحة", color = ink, fontSize = Type.caption,
                modifier = Modifier.testTag("cs_scan_title"))
            if (scanCount > 0) {
                ScannedPageView(pageCount = scanCount, loadPage = { null }, tag = "cs_scan_view")
            } else {
                Text("لا توجد نسخة ممسوحة محفوظة لهذه الشاشة.", color = ink, fontSize = Type.caption,
                    modifier = Modifier.testTag("cs_scan_empty"))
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
            ZadTextButton(onClick = { book = !book; Reader.setBookmark(id, book) }, modifier = Modifier.testTag("cs_book")) {
                Text(if (book) "★" else "☆", color = ink, fontSize = spx(ZadIdentity.textSp(ZadIdentity.Role.TITLE)))
            }
            ZadTextButton(onClick = { font = Reader.bigger(font) }, modifier = Modifier.testTag("cs_font_up")) {
                Text("A+", color = ink, fontSize = Type.body)
            }
            ZadTextButton(onClick = { font = Reader.smaller(font) }, modifier = Modifier.testTag("cs_font_dn")) {
                Text("A−", color = ink, fontSize = Type.body)
            }
            ZadTextButton(onClick = { night = !night; Reader.setNight(night) }, modifier = Modifier.testTag("cs_night")) {
                Text("ليلى", color = ink, fontSize = Type.body)
            }
            ZadTextButton(onClick = { copyText(ctx, body) }, modifier = Modifier.testTag("cs_copy")) {
                Text("نسخ", color = ink, fontSize = Type.body)
            }
            ZadTextButton(onClick = { shareText(ctx, id, body) }, modifier = Modifier.testTag("cs_share")) {
                Text("مشاركة", color = ink, fontSize = Type.body)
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
            lock = ToolToggle(lockOn) { lockOn = it; BiometricLock.setEnabled(it); SecureScreen.apply(ctx, it) },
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
        ) {
            ZadTextButton(onClick = { scan = !scan }, modifier = Modifier.testTag("cs_scan")) {
                Text("صفحات", color = ink, fontSize = Type.body)
            }
        }
        Box(Modifier.fillMaxSize()) {
            when {
                dual -> DualReader(tag = "cs_dual_panes", left = { textPane() }, right = { notePane() })
                map -> BookMapView(
                    lengths = secLengths, readTo = secRead, paragraphs = secParas,
                    onOpen = { i -> scope.launch { list.scrollToItem((i * secLen).coerceIn(0, (all.size - 1).coerceAtLeast(0))) } }
                )
                note -> notePane()
                scan -> scanPane()
                else -> textPane()
            }
            if (ruler) ReadingRuler(lineHeightPx = 68f, tag = "cs_ruler_view")
        }
    }
}
