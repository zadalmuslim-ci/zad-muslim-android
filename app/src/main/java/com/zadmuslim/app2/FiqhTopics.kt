package com.zadmuslim.app2

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.ListItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag

/**
 * Fiqh by subject: the fiqh extracts are grouped by the chapter title each file carries itself, and under every
 * topic stands the book it came from with its author, taken from the catalogue entry of that book.
 * A book that sits in the library gets «افتح الكتاب»; the extracts whose book could not be identified are absent here.
 */
object FiqhTopics {
    class Src(val slug: String, val bookKey: String?)
    class Item(val slug: String, val title: String, val book: String, val author: String, val bookKey: String?)
    class Topic(val title: String, val items: List<Item>)

    /** The eleven extracts rebuilt from the corpus books (2026-12-09). Five of the old sixteen stay a declared gap:
     *  their topic has no chapter and no run of sections in the source book (see fiqh_extracts_gaps.tsv). */
    val SOURCES: List<Src> = listOf(
        Src("awrah", "z048"), Src("hazr", "z048"), Src("waqf_badai", "z048"), Src("wasiyya_badai", "z048"),
        Src("mahzurat", "z048"), Src("rikaz_badai", "z048"),
        Src("rikaz_rawd", "ome"), Src("waqf_rawdat", "ome"), Src("wasiyya_rawdat", "ome"),
        Src("minhaj", "ojp"), Src("rawd", "z143")
    )

    fun path(slug: String): String = "data/oi_lz/fiqh_$slug.lzma"

    /** Author read from the catalogue entry's own licence line: «X - الكاساني (ت 587هـ)…» or «المؤلف: النووي (ت 676 هـ)…». */
    fun authorOf(lic: String): String {
        val cut = lic.substringBefore("(ت").trim()
        val seg = if (cut.contains("المؤلف:")) cut.substringAfter("المؤلف:") else if (cut.contains(" - ")) cut.substringAfter(" - ") else ""
        return seg.trim().trim('،', '.', ' ', '؛', ',')
    }

    /** Groups the extracts by their own chapter title. A file whose first section carries no usable title takes its book name. */
    fun build(lib: OiLib?, reader: (String) -> List<BookSection>?): List<Topic> {
        val byTitle = LinkedHashMap<String, MutableList<Item>>()
        for (s in SOURCES) {
            val secs = reader(s.slug) ?: continue
            val first = secs.firstOrNull() ?: continue
            val cat = if (s.bookKey == null) null else lib?.book(s.bookKey)
            var book = cat?.name ?: ""
            var author = if (cat == null) "" else authorOf(cat.lic)
            if (book.isEmpty()) {
                val lines = first.text.split("\n").map { it.trim() }.filter { it.isNotEmpty() }
                book = lines.take(2).joinToString(" ")
                author = lines.firstOrNull { it.startsWith("لابن") }?.substring(1) ?: ""
            }
            val raw = first.title.trim()
            val title = if (raw.isEmpty() || raw.contains("EDITOR")) book else raw
            if (title.isEmpty()) continue
            byTitle.getOrPut(title) { ArrayList() }.add(Item(s.slug, title, book, author, s.bookKey))
        }
        return byTitle.map { Topic(it.key, it.value) }
    }

    /** The first section of an extract, read straight from its own text so a section with a missing title
     *  does not hide the whole file. Returns title (may be empty) and text. */
    fun firstSection(js: String): Pair<String, String>? {
        val i = js.indexOf("secs")
        if (i < 0) return null
        val t = field(js, i, "t")
        val x = field(js, i, "x")
        if (t == null && x == null) return null
        return Pair(t ?: "", x ?: "")
    }

    /** Reads the first "<name>":"..." string after [from], unescaping as it walks, with no backtracking. */
    private fun field(js: String, from: Int, name: String): String? {
        val key = js.indexOf("\"" + name + "\"", from)
        if (key < 0) return null
        val colon = js.indexOf(':', key + name.length + 2)
        if (colon < 0) return null
        var q = colon + 1
        while (q < js.length && (js[q] == ' ' || js[q] == '\n' || js[q] == '\r' || js[q] == '\t')) q++
        if (q >= js.length || js[q] != '"') return null
        q++
        val sb = StringBuilder()
        while (q < js.length) {
            val c = js[q]
            if (c == '\\' && q + 1 < js.length) {
                when (val n = js[q + 1]) { 'n' -> sb.append('\n'); 't' -> sb.append('\t'); else -> sb.append(n) }
                q += 2
            } else if (c == '"') return sb.toString()
            else { sb.append(c); q++ }
        }
        return null
    }

    /** Loads the extracts and groups them; a file the pack does not carry is skipped quietly. */
    /** سبب فشل بناء المواضيع — `null` = نجح. */
    @Volatile var lastBuildError: String? = null
        private set

    fun buildFromPack(lib: OiLib?): List<Topic> {
        // 2026-12-14: `?: ""` كانت بتخلي «مجلد مش مقروء» يبان «مجلد فاضي» — صفر موضوع بلا سبب.
        var missing = 0
        val out = build(lib) { slug ->
            val js = Oi.text(path(slug))
            if (js == null || js.isEmpty()) { missing++; null } else {
                val f = firstSection(js)
                if (f == null) null else listOf(BookSection(f.first, f.second))
            }
        }
        lastBuildError = if (missing > 0) "المواضيع — تعذّرت قراءة " + missing + " مجلد من الباك" else null
        lastBuildError?.let { ErrLog.log("READ", it) }
        return out
    }
}

/** Screen: topics, then the book and author behind each, then a way into the book itself when it is in the library. */
@Composable
fun FiqhTopicsScreen(lib: OiLib?, tag: String = "fiqhTopics") {
    val d = ZadIdentity.current
    val p = zadPalette(d)

    val topics = remember(lib) { FiqhTopics.buildFromPack(lib) }
    var open by remember { mutableStateOf<OiBook?>(null) }
    val target = open
    if (target != null) { OiLibScreen(lib, Assets.oiIndexOrStart(), tag, target); return }
    if (topics.isEmpty()) { Text("لا موضوعات متاحة الآن", Modifier.testTag("${tag}_empty")); return }
    ZadListState(
            count = topics.size,
            modifier = Modifier.fillMaxSize(),
            emptyTitle = "مفيش مواضيع في هذا الباب",
            emptyBody = "حزمة المحتوى ناقصة — استوردها من الإعدادات",
            emptyAction = { Nav.go("corpusImport", 1) },
            emptyActionLabel = "استورد حزمة المحتوى",
        ) {
        LazyColumn(Modifier.fillMaxSize()) {
        items(topics.size, key = { it }) { i ->
            val t = topics[i]
            Column {
                Text(t.title, style = ZadStyle(ZadIdentity.Role.TITLE, d), modifier = Modifier.testTag("${tag}_topic_$i"))
                t.items.forEachIndexed { j, it ->
                    ZadListRow(
                        d, p, it.book,
                        sub = if (it.author.isNotEmpty()) it.author else null,
                        tag = "${tag}_src_${i}_$j",
                        showDivider = false,
                        trailing = {
                            if (it.bookKey != null && lib != null) ZadTextButton({
                                open = lib.book(it.bookKey)
                            }, Modifier.testTag("${tag}_open_${i}_$j")) { Text("افتح الكتاب") }
                        },
                    )
                }
            }
        }
    }
        }
}
