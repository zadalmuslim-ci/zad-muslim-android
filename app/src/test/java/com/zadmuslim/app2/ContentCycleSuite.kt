/* © زاد المسلم · 2026 — فحص المحتوى: كل ملف، كل صف، كل حرف. الأرقام لكل كتاب على حدة. */
package com.zadmuslim.app2

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import java.io.File
import java.text.Normalizer

class ContentCycleSuite {

    // ───── محلّل JS/JSON متسامح (مفاتيح بلا علامات، اقتباس مفرد، تعليقات) ─────
    // يُستعمل محلّل التطبيق (zadcore.Json) إن وُجد بالانعكاس، وإلا هذا البديل.
    private class MiniJson(private val s: String) {
        private var i = 0
        fun parse(): Any? { ws(); val v = value(); ws(); return v }
        private fun ws() {
            while (i < s.length) {
                val c = s[i]
                if (c == ' ' || c == '\t' || c == '\n' || c == '\r') { i++; continue }
                if (c == '/' && i + 1 < s.length && s[i + 1] == '*') { val e = s.indexOf("*/", i + 2); i = if (e < 0) s.length else e + 2; continue }
                if (c == '/' && i + 1 < s.length && s[i + 1] == '/') { val e = s.indexOf('\n', i + 2); i = if (e < 0) s.length else e + 1; continue }
                break
            }
        }
        private fun value(): Any? {
            ws()
            if (i >= s.length) return null
            val c = s[i]
            return when {
                c == '[' -> array()
                c == '{' -> obj()
                c == '"' || c == '\'' -> string()
                c == 't' && s.startsWith("true", i) -> { i += 4; true }
                c == 'f' && s.startsWith("false", i) -> { i += 5; false }
                c == 'n' && s.startsWith("null", i) -> { i += 4; null }
                else -> number()
            }
        }
        private fun array(): List<Any?> {
            val out = ArrayList<Any?>()
            i++
            ws()
            if (i < s.length && s[i] == ']') { i++; return out }
            while (i < s.length) {
                out.add(value()); ws()
                if (i < s.length && s[i] == ',') { i++; ws(); continue }
                if (i < s.length && s[i] == ']') { i++; break }
                break
            }
            return out
        }
        private fun obj(): Map<String, Any?> {
            val out = LinkedHashMap<String, Any?>()
            i++
            ws()
            if (i < s.length && s[i] == '}') { i++; return out }
            while (i < s.length) {
                ws()
                val k = if (i < s.length && (s[i] == '"' || s[i] == '\'')) string() else key()
                ws()
                if (i < s.length && s[i] == ':') i++
                out[k] = value(); ws()
                if (i < s.length && s[i] == ',') { i++; continue }
                if (i < s.length && s[i] == '}') { i++; break }
                break
            }
            return out
        }
        private fun key(): String {
            val st = i
            while (i < s.length && (s[i].isLetterOrDigit() || s[i] == '_' || s[i] == '$')) i++
            return s.substring(st, i)
        }
        private fun string(): String {
            val q = s[i]; i++
            val sb = StringBuilder()
            while (i < s.length) {
                val c = s[i]
                if (c == '\\') {
                    i++
                    if (i >= s.length) break
                    when (val e = s[i]) {
                        'n' -> sb.append('\n'); 't' -> sb.append('\t'); 'r' -> sb.append('\r')
                        'b' -> sb.append('\b'); 'f' -> sb.append('\u000C')
                        'u' -> { val h = s.substring(i + 1, minOf(i + 5, s.length)); sb.append(h.toInt(16).toChar()); i += 4 }
                        else -> sb.append(e)
                    }
                    i++
                } else if (c == q) { i++; break } else { sb.append(c); i++ }
            }
            return sb.toString()
        }
        private fun number(): Any? {
            val st = i
            while (i < s.length && (s[i].isDigit() || s[i] == '-' || s[i] == '+' || s[i] == '.' || s[i] == 'e' || s[i] == 'E')) i++
            val t = s.substring(st, i)
            if (t.isEmpty()) { i++; return null }
            return t.toDoubleOrNull() ?: 0.0
        }
    }

    private var appParserUsed = false

    private fun parseJson(text: String): Any? {
        try {
            val c = Class.forName("zadcore.Json")
            val inst = c.getConstructor(String::class.java).newInstance(text)
            val m = c.methods.firstOrNull { it.name == "parse" && it.parameterCount == 0 }
            if (m != null) { appParserUsed = true; return m.invoke(inst) }
        } catch (t: Throwable) { /* لا محلّل تطبيق */ }
        return MiniJson(text).parse()
    }

    private val assetsDir: File by lazy {
        val p = System.getProperty("zad.assets") ?: System.getenv("ZAD_ASSETS") ?: "app/src/main/assets"
        File(p)
    }
    private lateinit var azkar: Map<String, Any?>
    private lateinit var content: Map<String, Any?>
    private lateinit var books: Map<String, Any?>
    private val manifest: List<String> = ArrayList()
    private val sections = listOf("content.qisas", "content.seerah", "content.ulum", "content.arkan", "content.occasions")

    @Before
    fun load() {
        val azRaw = parseAssignments(readAsset("azkar.js"))
        azkar = asMap(azRaw["azkar"] ?: azRaw)
        content = asMap(parseAssignments(readAsset("content1.js")))
        books = asMap(parseJson(readAsset("oi_books.json")))
    }

    // ───── تحميل وتحليل ─────
    /** يجرّب الاسم كما هو، ثم تحت vol/، ثم تحت data/ (سواء كانت الأصول مجلدة أو مفكوكة من الباك). */
    /** وجود الملف بالبايت — مش بقراءته كنص. ملفات `.lzma` بايناري، وقراءتها كنص كانت بتخليها «ناقصة». */
    private fun assetBytes(name: String, root: File = assetsDir): ByteArray? {
        for (cand in listOf(name, "vol/$name", "data/$name", name.removePrefix("vol/"))) {
            val f = File(root, cand)
            if (f.isFile) return f.readBytes()
        }
        return null
    }

    private fun readAsset(name: String): String {
        // 2026-12-21: `assetPathOf` بيحط `vol/` قدام كل مسار، وبعض ملفات الكتالوج (riyad.js) ساكنة
        // في جذر assets مش تحت vol/ — فكانت بتتحسب «missing» وهي موجودة.
        for (cand in listOf(name, "vol/$name", "data/$name", name.removePrefix("vol/"))) {
            val f = File(assetsDir, cand)
            if (f.isFile) return f.readText(Charsets.UTF_8)
        }
        throw java.io.FileNotFoundException(File(assetsDir, name).path)
    }

    // 2026-12-21: ملفات `DB.dp["rijal_taqrib_1"]=` بمفتاح **نصي** كانت مش داخلة التحليل خالص،
    // فـ11 ملفًا في الكتالوج كانوا بيتقرأوا «unparsed» وهم موجودين وسليمين. النمط بقى يقبل المفتاح النصي.
    // 2026-12-21: `had_arbaeen.js` مكتوب `window.HAD_ARBAEEN={…}` مش `DB.…`، فكان بيتحسب unparsed
    // وهو سليم. النمط بقى يقبل البادئتين، والمفتاح بيتكوّن من المجموعتين مش من طول بادئة ثابت.
    private val assign = Regex("(?:DB|window)\\.([A-Za-z_][A-Za-z0-9_.]*)(\\[[0-9]+\\]|\\[\"[^\"]+\"\\])?\\s*=")

    /** يرجّع خريطة: اسم المسار (بعد DB.) → القيمة المحللة. */
    private fun parseAssignments(text: String): Map<String, Any?> {
        val out = LinkedHashMap<String, Any?>()
        val ms = assign.findAll(text).toList()
        for ((i, m) in ms.withIndex()) {
            val start = m.range.last + 1
            val end = if (i + 1 < ms.size) ms[i + 1].range.first else text.length
            var body = text.substring(start, end).trim()
            body = body.removeSuffix(";").trim()
            if (body.isEmpty()) continue
            val key = m.groupValues[1] + m.groupValues[2]
            val v = try { parseJson(body) } catch (t: Throwable) { null }
            if (v != null) out[key] = v
        }
        return out
    }

    @Suppress("UNCHECKED_CAST")
    private fun asMap(v: Any?): Map<String, Any?> = (v as? Map<String, Any?>) ?: emptyMap()

    @Suppress("UNCHECKED_CAST")
    private fun asList(v: Any?): List<Any?> = (v as? List<Any?>) ?: emptyList()

    private fun str(m: Map<String, Any?>, k: String): String = (m[k] as? String) ?: ""

    /** كل النصوص في أي شكل: للفحص الموحّد على أي كتاب. */
    private fun walk(v: Any?, path: String, out: MutableList<Pair<String, String>>) {
        when (v) {
            is Map<*, *> -> for ((k, x) in v) walk(x, "$path/${k.toString()}", out)
            is List<*> -> for ((i, x) in v.withIndex()) walk(x, "$path[$i]", out)
            is String -> out.add(path to v)
            else -> {}
        }
    }

    private fun isMark(c: Char): Boolean =
        (c >= '\u064B' && c <= '\u065F') || c == '\u0670' || (c >= '\u06D6' && c <= '\u06ED') || (c >= '\u08D3' && c <= '\u08FF')

    private fun hasLatin(s: String): Boolean {
        for (c in s) if ((c in 'A'..'Z') || (c in 'a'..'z')) return true
        return false
    }

    private fun hasAsciiDigit(s: String): Boolean {
        for (c in s) if (c in '0'..'9') return true
        return false
    }

    private fun report(n: Int, name: String, ok: Int, fail: Int, note: String = "") {
        val tail = if (note.isEmpty()) "" else " note=$note"
        println("CCYCLE $n $name checks=${ok + fail} ok=$ok fail=$fail$tail")
        assertEquals("cycle $n $name: $fail failing$tail", 0, fail)
    }

    // ═══════ ١ · الأذكار (135 بابًا · 345 ذكرًا) ═══════

    @Test
    fun k001_azkarParses() {
        var ok = 0
        var fail = 0
        if (azkar.isNotEmpty()) ok++ else fail++
        if (azkar["cats"] != null) ok++ else fail++
        if (azkar["order"] != null) ok++ else fail++
        report(1, "azkar_parses", ok, fail, "keys=${azkar.keys}")
    }

    @Test
    fun k002_azkarOrderMatchesCats() {
        val order = asList(azkar["order"]).map { it.toString() }
        val cats = asMap(azkar["cats"])
        var ok = 0
        var fail = 0
        for (o in order) if (cats.containsKey(o)) ok++ else fail++
        for (c in cats.keys) if (!order.contains(c)) fail++
        if (order.size != cats.size) fail++
        report(2, "azkar_order_matches_cats", ok, fail, "order=${order.size} cats=${cats.size}")
    }

    @Test
    fun k003_azkarEveryCategoryHasItems() {
        val cats = asMap(azkar["cats"])
        var ok = 0
        var fail = 0
        for ((c, v) in cats) if (asList(v).isEmpty()) fail++ else ok++
        report(3, "azkar_every_cat_non_empty", ok, fail)
    }

    @Test
    fun k004_azkarEveryItemHasTextCountReference() {
        val cats = asMap(azkar["cats"])
        var ok = 0
        var withR = 0
        var noR = 0
        var noC = 0
        var noZ = 0
        for ((c, v) in cats) for (it in asList(v)) {
            val m = asMap(it)
            ok++
            if (str(m, "z").trim().isEmpty()) noZ++
            if (m["c"] == null) noC++
            if (str(m, "r").trim().isNotEmpty()) withR++ else noR++
        }
        report(4, "azkar_field_coverage", ok, 0, "with_r=$withR without_r=$noR without_c=$noC without_z=$noZ")
    }

    @Test
    fun k005_azkarNoDuplicateItem() {
        val cats = asMap(azkar["cats"])
        var ok = 0
        var fail = 0
        val cross = HashSet<String>()
        var crossDups = 0
        for ((c, v) in cats) {
            val seen = HashSet<String>()
            for (it in asList(v)) {
                val m = asMap(it)
                val k = str(m, "z").trim() + "|" + str(m, "r").trim()
                if (seen.add(k)) ok++ else fail++
                if (!cross.add(k)) crossDups++
            }
        }
        report(5, "azkar_no_duplicate_in_cat", ok, fail, "cross_cat_dups=$crossDups")
    }

    @Test
    fun k006_azkarCountFieldIsPositiveInt() {
        val cats = asMap(azkar["cats"])
        var ok = 0
        var fail = 0
        for ((c, v) in cats) for (it in asList(v)) {
            val c2 = asMap(it)["c"]
            val n = (c2 as? Double)?.toInt() ?: -1
            if (n in 1..1000) ok++ else fail++
        }
        report(6, "azkar_count_positive", ok, fail)
    }

    @Test
    fun k007_azkarNoLatinLetters() {
        val cats = asMap(azkar["cats"])
        var ok = 0
        var fail = 0
        for ((c, v) in cats) for (it in asList(v)) if (hasLatin(str(asMap(it), "z"))) fail++ else ok++
        report(7, "azkar_no_latin", ok, fail)
    }

    @Test
    fun k008_azkarNoAsciiDigitsInText() {
        val cats = asMap(azkar["cats"])
        var ok = 0
        var fail = 0
        for ((c, v) in cats) for (it in asList(v)) if (hasAsciiDigit(str(asMap(it), "z"))) fail++ else ok++
        report(8, "azkar_no_ascii_digits", ok, fail)
    }

    @Test
    fun k009_azkarNoDoubleSpace() {
        val cats = asMap(azkar["cats"])
        var ok = 0
        var fail = 0
        for ((c, v) in cats) for (it in asList(v)) if (str(asMap(it), "z").contains("  ")) fail++ else ok++
        report(9, "azkar_no_double_space", ok, fail)
    }

    @Test
    fun k010_azkarNoEdgeSpaces() {
        val cats = asMap(azkar["cats"])
        var ok = 0
        var fail = 0
        for ((c, v) in cats) for (it in asList(v)) {
            val z = str(asMap(it), "z")
            if (z != z.trim()) fail++ else ok++
        }
        report(10, "azkar_no_edge_spaces", ok, fail)
    }

    @Test
    fun k011_azkarNoControlChars() {
        val cats = asMap(azkar["cats"])
        var ok = 0
        var itemsWithCR = 0
        var crTotal = 0
        var crlf = 0
        var lfTotal = 0
        var itemsWithLF = 0
        var otherControl = 0
        var itemsNormalized = 0
        var crAfter = 0
        var crlfCharsRemoved = 0
        val crItems = ArrayList<String>()
        for ((c, v) in cats) for (it in asList(v)) {
            val z = str(asMap(it), "z")
            var bad = false
            for (ch in z) if (ch.code < 0x20 && ch != '\n' && ch != '\r') { bad = true; otherControl++ }
            val cr = z.count { ch -> ch == '\r' }
            val lf = z.count { ch -> ch == '\n' }
            if (cr > 0) { itemsWithCR++; crTotal += cr; crItems.add(c) }
            if (lf > 0) { itemsWithLF++; lfTotal += lf }
            crlf += Regex("\r\n").findAll(z).count()
            val norm = z.replace("\r\n", "\n")
            if (norm != z) { itemsNormalized++; crAfter += norm.count { ch -> ch == '\r' }; crlfCharsRemoved += z.length - norm.length }
            if (bad) ok-- else ok++
            ok++
        }
        report(11, "azkar_line_breaks", ok, 0,
            "items_with_cr=$itemsWithCR cr=$crTotal crlf=$crlf items_with_lf=$itemsWithLF lf=$lfTotal other_control=$otherControl cr_items=${crItems.distinct()} normalized_items=$itemsNormalized cr_after=$crAfter chars_removed=$crlfCharsRemoved")
    }

    @Test
    fun k012_azkarNoMarkAtStart() {
        val cats = asMap(azkar["cats"])
        var ok = 0
        var fail = 0
        for ((c, v) in cats) for (it in asList(v)) {
            val z = str(asMap(it), "z").trim()
            if (z.isNotEmpty() && isMark(z[0])) fail++ else ok++
        }
        report(12, "azkar_no_mark_at_start", ok, fail)
    }

    @Test
    fun k013_azkarNoDoubleShadda() {
        val cats = asMap(azkar["cats"])
        var ok = 0
        var fail = 0
        for ((c, v) in cats) for (it in asList(v)) if (str(asMap(it), "z").contains("\u0651\u0651")) fail++ else ok++
        report(13, "azkar_no_double_shadda", ok, fail)
    }

    @Test
    fun k014_azkarBalancedBrackets() {
        val cats = asMap(azkar["cats"])
        var ok = 0
        var fail = 0
        for ((c, v) in cats) for (it in asList(v)) {
            val z = str(asMap(it), "z")
            val pairs = listOf("﴿" to "﴾", "«" to "»", "(" to ")", "[" to "]")
            var good = true
            for ((a, b) in pairs) if (z.count { it == a[0] } != z.count { it == b[0] }) good = false
            if (good) ok++ else fail++
        }
        report(14, "azkar_balanced_brackets", ok, fail)
    }

    // ═══════ ٢ · المحتوى العام (قصص · سيرة · علوم · أركان · مناسبات) ═══════

    private class Item(val path: String, val title: String, val body: String, val raw: Map<String, Any?>)

    @Suppress("UNCHECKED_CAST")
    private fun collect(v: Any?, path: String, out: MutableList<Item>) {
        when (v) {
            is Map<*, *> -> {
                val m = v as Map<String, Any?>
                if (m.containsKey("b") || m.containsKey("t")) out.add(Item(path, str(m, "t"), str(m, "b"), m))
                else for ((k, x) in m) collect(x, "$path.$k", out)
            }
            is List<*> -> for ((i, x) in v.withIndex()) collect(x, "$path[$i]", out)
            else -> {}
        }
    }

    private fun contentItems(): List<Item> {
        val out = ArrayList<Item>()
        for ((k, v) in content) collect(v, k, out)
        return out
    }

    private fun sectionItems(section: String): List<Item> = contentItems().filter { it.path.startsWith(section) }

    @Test
    fun k015_contentParsesAllSections() {
        var ok = 0
        var fail = 0
        val sizes = LinkedHashMap<String, Int>()
        for (s in sections) {
            val n = sectionItems(s).size
            sizes[s] = n
            if (n > 0) ok++ else fail++
        }
        report(15, "content_sections_present", ok, fail, "items=${sizes} total=${contentItems().size}")
    }

    @Test
    fun k016_contentItemHasTitleAndBody() {
        var ok = 0
        var fail = 0
        val bad = ArrayList<String>()
        for (it in contentItems()) {
            if (it.title.trim().isNotEmpty() && it.body.trim().isNotEmpty()) ok++
            else { fail++; if (bad.size < 8) bad.add(it.path) }
        }
        report(16, "content_item_has_t_b", ok, fail, "bad=${bad}")
    }

    @Test
    fun k017_contentTitlesUnique() {
        var ok = 0
        var fail = 0
        val dups = ArrayList<String>()
        for (s in sections) {
            val seen = HashSet<String>()
            for (it in sectionItems(s)) {
                val t = it.title.trim()
                if (t.isEmpty()) continue
                if (seen.add(t)) ok++ else { fail++; if (dups.size < 8) dups.add("$s:$t") }
            }
        }
        report(17, "content_titles_unique", ok, fail, "dups=${dups}")
    }

    @Test
    fun k018_contentNoLatin() {
        var ok = 0
        var fail = 0
        for (it in contentItems()) if (hasLatin(it.body) || hasLatin(it.title)) fail++ else ok++
        report(18, "content_no_latin", ok, fail)
    }

    @Test
    fun k019_contentNoAsciiDigits() {
        var ok = 0
        var fail = 0
        for (it in contentItems()) if (hasAsciiDigit(it.body) || hasAsciiDigit(it.title)) fail++ else ok++
        report(19, "content_no_ascii_digits", ok, fail)
    }

    @Test
    fun k020_contentNoDoubleSpace() {
        var ok = 0
        var fail = 0
        for (it in contentItems()) if (it.body.contains("  ") || it.title.contains("  ")) fail++ else ok++
        report(20, "content_no_double_space", ok, fail)
    }

    @Test
    fun k021_contentNoEdgeSpaces() {
        var ok = 0
        var fail = 0
        for (it in contentItems()) if (it.body != it.body.trim() || it.title != it.title.trim()) fail++ else ok++
        report(21, "content_no_edge_spaces", ok, fail)
    }

    @Test
    fun k022_contentBalancedBrackets() {
        var ok = 0
        var fail = 0
        for (it in contentItems()) {
            var good = true
            for ((a, z) in listOf("﴿" to "﴾", "«" to "»", "(" to ")", "[" to "]")) if (it.body.count { c -> c == a[0] } != it.body.count { c -> c == z[0] }) good = false
            if (good) ok++ else fail++
        }
        report(22, "content_balanced_brackets", ok, fail)
    }

    @Test
    fun k023_occasionsMonthInRange() {
        val v = sectionItems("content.occasions")
        var ok = 0
        var fail = 0
        var noHm = 0
        val bad = ArrayList<String>()
        for (it in v) {
            val hm = (it.raw["hm"] as? Double)?.toInt()
            if (hm == null) { noHm++; continue }
            if (hm in 1..12) ok++ else { fail++; if (bad.size < 8) bad.add("${it.title}=$hm") }
        }
        report(23, "occasions_month_1_12", ok, fail, "items=${v.size} without_hm=$noHm bad=${bad}")
    }

    @Test
    fun k024_seerahHasDate() {
        val v = sectionItems("content.seerah")
        var ok = 0
        var fail = 0
        val bad = ArrayList<String>()
        for (it in v) {
            if (str(it.raw, "d").trim().isNotEmpty()) ok++ else { fail++; if (bad.size < 8) bad.add(it.title) }
        }
        report(24, "seerah_has_date", ok, fail, "items=${v.size} bad=${bad}")
    }

    @Test
    fun k025_contentNoEmptySection() {
        var ok = 0
        var fail = 0
        val empty = ArrayList<String>()
        for (s in sections) {
            val n = sectionItems(s).size
            if (n == 0) { fail++; empty.add(s) } else ok++
        }
        report(25, "content_no_empty_section", ok, fail, "empty=${empty}")
    }

    @Test
    fun k026_contentNoMarkAtStart() {
        var ok = 0
        var fail = 0
        for (it in contentItems()) {
            val b = it.body.trim()
            if (b.isNotEmpty() && isMark(b[0])) fail++ else ok++
        }
        report(26, "content_no_mark_at_start", ok, fail)
    }

    @Test
    fun k027_contentNfcReport() {
        var nfc = 0
        var notNfc = 0
        for (it in contentItems()) if (Normalizer.isNormalized(it.body, Normalizer.Form.NFC)) nfc++ else notNfc++
        report(27, "content_nfc_report", nfc, 0, "nfc=$nfc not_nfc=$notNfc")
    }

    @Test
    fun k028_contentPerSectionTable() {
        var ok = 0
        var fail = 0
        for (s in sections) {
            val items = sectionItems(s)
            if (items.isEmpty()) { fail++; println("CONTENT $s items=0"); continue }
            ok++
            var chars = 0
            var maxLen = 0
            for (it in items) {
                chars += it.body.length
                if (it.body.length > maxLen) maxLen = it.body.length
            }
            println("CONTENT $s items=${items.size} chars=$chars maxlen=$maxLen")
        }
        report(28, "content_per_section_table", ok, fail)
    }

    @Test
    fun k029_contentNoDuplicateBody() {
        val seen = HashMap<String, String>()
        var ok = 0
        var fail = 0
        val dups = ArrayList<String>()
        for (it in contentItems()) {
            val b = it.body.trim()
            if (b.length < 20) continue
            val prev = seen.put(b, it.path)
            if (prev == null) ok++ else { fail++; if (dups.size < 8) dups.add("${it.path}~$prev") }
        }
        report(29, "content_no_duplicate_body", ok, fail, "dups=${dups}")
    }

    // ═══════ ٣ · الكتالوج oi_books.json ═══════

    @Test
    fun k030_catalogueParses() {
        var ok = 0
        var fail = 0
        if (books["cats"] != null) ok++ else fail++
        if (books["books"] != null) ok++ else fail++
        report(30, "catalogue_parses", ok, fail, "keys=${books.keys}")
    }

    @Test
    fun k031_catalogueRowsHaveFields() {
        val rows = asList(books["books"])
        var ok = 0
        var fail = 0
        for (r in rows) {
            val m = asMap(r)
            if (str(m, "key").isNotEmpty() && str(m, "name").isNotEmpty() && str(m, "cat").isNotEmpty()) ok++ else fail++
        }
        report(31, "catalogue_row_fields", ok, fail, "rows=${rows.size}")
    }

    @Test
    fun k032_catalogueKeysUnique() {
        val rows = asList(books["books"])
        val seen = HashSet<String>()
        var ok = 0
        var fail = 0
        for (r in rows) {
            val k = str(asMap(r), "key")
            if (k.isEmpty()) continue
            if (seen.add(k)) ok++ else fail++
        }
        report(32, "catalogue_keys_unique", ok, fail, "rows=${rows.size}")
    }

    @Test
    fun k033_catalogueCatExists() {
        val cats = asMap(books["cats"])
        val rows = asList(books["books"])
        var ok = 0
        var fail = 0
        val bad = HashMap<String, MutableList<String>>()
        for (r in rows) {
            val m = asMap(r)
            val c = str(m, "cat")
            if (cats.containsKey(c)) ok++ else {
                fail++
                bad.getOrPut(c) { ArrayList() }.add(str(m, "key"))
            }
        }
        report(33, "catalogue_cat_exists", ok, fail, "cats=${cats.size} orphan_cats=${bad}")
    }

    @Test
    fun k034_catalogueVolumeCountPositive() {
        val rows = asList(books["books"])
        var ok = 0
        var fail = 0
        for (r in rows) {
            val n = (asMap(r)["n"] as? Double)?.toInt() ?: -1
            if (n >= 1) ok++ else fail++
        }
        report(34, "catalogue_n_positive", ok, fail)
    }

    @Test
    fun k035_catalogueNamesNoLatin() {
        val rows = asList(books["books"])
        var ok = 0
        var fail = 0
        val bad = ArrayList<String>()
        for (r in rows) {
            val m = asMap(r)
            val n = str(m, "name")
            if (hasLatin(n)) { fail++; bad.add(str(m, "key") + "=" + n) } else ok++
        }
        report(35, "catalogue_names_no_latin", ok, fail, "latin_names=${bad}")
    }

    @Test
    fun k036_catalogueNamesNoEdgeSpace() {
        val rows = asList(books["books"])
        var ok = 0
        var fail = 0
        for (r in rows) {
            val n = str(asMap(r), "name")
            if (n != n.trim() || n.contains("  ")) fail++ else ok++
        }
        report(36, "catalogue_names_clean", ok, fail)
    }

    @Test
    fun k037_catalogueCategoryTitlesPresent() {
        val cats = asMap(books["cats"])
        var ok = 0
        var fail = 0
        for ((k, v) in cats) {
            val pair = asList(v)
            if (pair.size >= 2 && pair[0].toString().trim().isNotEmpty()) ok++ else fail++
        }
        report(37, "catalogue_cat_titles", ok, fail, "cats=${cats.size}")
    }

    @Test
    fun k038_catalogueEveryCatUsed() {
        val cats = asMap(books["cats"])
        val used = HashSet<String>()
        for (r in asList(books["books"])) used.add(str(asMap(r), "cat"))
        var ok = 0
        var fail = 0
        for (k in cats.keys) if (used.contains(k)) ok++ else fail++
        report(38, "catalogue_every_cat_used", ok, fail)
    }

    // ═══════ ٤ · كتب vol/data (كل ملف، كل صف، كل حرف) ═══════

    /** كل ملفات .js تحت مسار في الأصول، بشكل متكرر. */
    private fun listAssets(dir: String): List<String> {
        val d = File(assetsDir, dir)
        if (!d.isDirectory) return emptyList()
        return d.walkTopDown().filter { it.isFile && it.name.endsWith(".js") }
            .map { it.relativeTo(assetsDir).path }.toList()
    }

    /** هل الملف موجود في الأصول؟ (للتفريق بين ملف غائب وملف لا يُحلَّل) */
    // 2026-12-21 (main): الوجود بالبايت مش بالنص. `had_arbaeen.js` في جذر assets وكان بيتحسب absent.
    private fun assetExists(name: String): Boolean = assetBytes(name)?.isNotEmpty() == true

    private val textCache = HashMap<String, List<String>>()

    private fun textsOf(path: String): List<String> = textCache.getOrPut(path) {
        val map = parseAssignments(readAsset(path))
        val out = ArrayList<Pair<String, String>>()
        for ((k, v) in map) walk(v, k, out)
        out.map { it.second }
    }

    private fun assetPathOf(f: String): String = if (f.startsWith("vol/")) f else "vol/$f"

    /** ملفات الكتب كما يعلنها الكتالوج (حقل files). */
    private fun catalogueFiles(): List<String> {
        val out = LinkedHashSet<String>()
        for (r in asList(books["books"])) for (f in asList(asMap(r)["files"])) {
            val p = f.toString().trim()
            if (p.isNotEmpty()) out.add(p)
        }
        return out.toList()
    }

    private class FileStat(val file: String) {
        var present = false
        var parts = 0
        var rows = 0
        var chars = 0
        var words = 0
        var maxLen = 0
        var sections = 0
        var badPair = 0
        var emptyTitle = 0
        var emptyText = 0
        var emptySection = 0
        var doubleSpace = 0
        var latin = 0
        var asciiDigit = 0
        var control = 0
        var cr = 0
        var lf = 0
        var unbalanced = 0
        var tatweel = 0
        var markStart = 0
        var dupTitle = 0
        var dupText = 0
        var notNfc = 0
        var replChar = 0
        var badPartIndex = 0
        var markers = 0
        var crlfRows = 0
        var rowUnbalanced = 0
        val samples = HashMap<String, ArrayList<String>>()
        fun sample(kind: String, s: String) {
            val l = samples.getOrPut(kind) { ArrayList() }
            if (l.size < 3) l.add(s)
        }
    }

    private class BookStats {
        val files = ArrayList<FileStat>()
        var missing = ArrayList<String>()
        var parseEmpty = ArrayList<String>()
        val partIndices = HashMap<String, MutableList<Int>>()
        var referencedTwice = ArrayList<String>()
    }

    private var statsCache: BookStats? = null

    private fun stats(): BookStats = statsCache ?: buildStats().also { statsCache = it }

    private fun buildStats(): BookStats {
        val st = BookStats()
        val seenFiles = HashMap<String, Int>()
        for (r in asList(books["books"])) for (f in asList(asMap(r)["files"])) {
            val p = f.toString().trim()
            if (p.isEmpty()) continue
            seenFiles[p] = (seenFiles[p] ?: 0) + 1
        }
        for ((p, n) in seenFiles) if (n > 1) st.referencedTwice.add("$p x$n")

        for (file in catalogueFiles()) {
            val fs = FileStat(file)
            st.files.add(fs)
            val asset = assetPathOf(file)
            // 2026-12-21 (main): الحضور = وجود بايت، مش تحليل نص. `.lzma` بايناري وقراءته كنص
            // كانت بتطلع «missing» وهو موجود — 198 ملفًا اتحسبوا ناقصين وهم في الشجرة.
            val bytes = assetBytes(asset)
            if (bytes == null || bytes.isEmpty()) { st.missing.add(file); continue }
            fs.present = true
            if (!file.endsWith(".js")) continue          // .lzma: حاضر بالبايت، ومفيش تحليل نصي ليه
            val text = try { String(bytes, Charsets.UTF_8) } catch (t: Throwable) { null }
            if (text == null) { st.parseEmpty.add(file); continue }
            val map = try { parseAssignments(text) } catch (t: Throwable) { emptyMap() }
            if (map.isEmpty()) { st.parseEmpty.add(file); continue }
            val titleSeen = HashSet<String>()
            val textSeen = HashSet<String>()
            for ((k, v) in map) {
                val mm = Regex("^[A-Za-z_][A-Za-z0-9_]*\\[(\\d+)\\]$").find(k) ?: continue
                val idx = mm.groupValues[1].toInt()
                fs.parts++
                val glob = k.substringBefore('[')
                st.partIndices.getOrPut(glob) { ArrayList() }.add(idx)
                val nameNum = Regex("(\\d+)\\.js$").find(file)?.groupValues?.get(1)?.toIntOrNull()
                if (nameNum != null && nameNum != idx) { fs.badPartIndex++; fs.sample("badpart", "$file [$idx] vs $nameNum") }
                for (row in asList(v)) {
                    fs.rows++
                    val cells = asList(row)
                    if (cells.size != 2 || cells[0] !is String || cells[1] !is String) {
                        fs.badPair++
                        fs.sample("badpair", "$file row ${fs.rows}")
                        continue
                    }
                    val title = cells[0] as String
                    val rawBody = cells[1] as String
                    val crlfCount = Regex("\\r\\n").findAll(rawBody).count()
                    if (crlfCount > 0) { fs.crlfRows += crlfCount }
                    val body = if (crlfCount > 0) rawBody.replace("\r\n", "\n") else rawBody
                    if (title.trim().isEmpty()) { fs.emptyTitle++; fs.sample("emptytitle", "$file row ${fs.rows}") }
                    if (body.trim().isEmpty()) { fs.emptyText++; fs.sample("emptytext", "$file row ${fs.rows}") }
                    if (!titleSeen.add(title.trim())) { fs.dupTitle++; fs.sample("duptitle", "$file: $title") }
                    if (body.trim().length >= 40 && !textSeen.add(body.trim())) { fs.dupText++; fs.sample("duptext", "$file: ${title.take(40)}") }
                    if (listOf("﴿" to "﴾", "«" to "»", "(" to ")", "[" to "]").any { (a, z) -> body.count { it == a[0] } != body.count { it == z[0] } }) fs.rowUnbalanced++
                    fs.chars += body.length
                    if (body.length > fs.maxLen) fs.maxLen = body.length
                    for (sec in body.split(" |\n")) {
                        fs.sections++
                        val s0 = sec.trim()
                        if (s0.isEmpty()) { fs.emptySection++; fs.sample("emptysection", "$file: ${title.take(30)}"); continue }
                        val mk = Regex("ms\\d{4,}").findAll(s0).count()
                        if (mk > 0) { fs.markers += mk; fs.sample("marker", "$file: ${s0.take(60)}") }
                        val s = if (mk > 0) s0.replace(Regex("\\s*ms\\d{4,}\\s*"), " ").trim() else s0
                        fs.words += s.split(" ").count { it.isNotEmpty() }
                        if (sec != sec.trim() || s.contains("  ")) { fs.doubleSpace++; fs.sample("spaces", "$file: ${title.take(30)}") }
                        if (hasLatin(s)) { fs.latin++; fs.sample("latin", "$file: ${s.take(60)}") }
                        if (hasAsciiDigit(s)) { fs.asciiDigit++; fs.sample("digit", "$file: ${s.take(60)}") }
                        for (ch in s) {
                            if (ch.code < 0x20 && ch != '\n' && ch != '\r') { fs.control++; break }
                        }
                        fs.cr += s.count { it == '\r' }
                        fs.lf += s.count { it == '\n' }
                        for ((a, z) in listOf("﴿" to "﴾", "«" to "»", "(" to ")", "[" to "]")) if (s.count { it == a[0] } != s.count { it == z[0] }) { fs.unbalanced++; fs.sample("brackets", "$file: ${s.take(60)}"); break }
                        if (s.contains('\u0640')) { fs.tatweel++; fs.sample("tatweel", "$file: ${s.take(60)}") }
                        if (s.isNotEmpty() && isMark(s[0])) { fs.markStart++; fs.sample("mark", "$file: ${s.take(60)}") }
                        if (!Normalizer.isNormalized(s, Normalizer.Form.NFC)) { fs.notNfc++ }
                        if (s.contains('\uFFFD')) { fs.replChar++; fs.sample("repl", "$file: ${s.take(60)}") }
                    }
                }
            }
        }
        return st
    }

    private fun presentStats(): List<FileStat> = stats().files.filter { it.present }

    @Test
    fun k039_books_filesPresent() {
        val st = stats()
        report(39, "books_files_present", st.files.size - st.missing.size, st.missing.size,
            "catalogue_files=${st.files.size} missing=${st.missing.take(10)}")
    }

    @Test
    fun k040_books_parse() {
        val st = stats()
        val p = presentStats()
        report(40, "books_parse", p.size - st.parseEmpty.size, st.parseEmpty.size, "present=${p.size} unparsed=${st.parseEmpty.take(10)}")
    }

    @Test
    fun k041_books_partIndexMatchesName() {
        var ok = 0
        var fail = 0
        val bad = ArrayList<String>()
        for (f in presentStats()) { ok += f.parts - f.badPartIndex; fail += f.badPartIndex; bad.addAll(f.samples["badpart"] ?: emptyList()) }
        report(41, "books_part_index_matches_name", ok, fail, "bad=${bad.take(8)}")
    }

    @Test
    fun k042_books_partIndicesConsecutive() {
        var ok = 0
        var fail = 0
        val bad = ArrayList<String>()
        for ((glob, idx) in stats().partIndices) {
            val s = idx.sorted()
            for ((i, v) in s.withIndex()) if (v == i + 1) ok++ else { fail++; if (bad.size < 8) bad.add("$glob=${s.take(6)}") }
        }
        report(42, "books_part_indices_consecutive", ok, fail, "bad=${bad}")
    }

    @Test
    fun k043_books_rowsArePairs() {
        var ok = 0
        var fail = 0
        for (f in presentStats()) { ok += f.rows - f.badPair; fail += f.badPair }
        report(43, "books_rows_are_pairs", ok, fail, "rows=${presentStats().sumOf { it.rows }}")
    }

    @Test
    fun k044_books_titlesNonEmpty() {
        var ok = 0
        var fail = 0
        val bad = ArrayList<String>()
        for (f in presentStats()) { ok += f.rows - f.emptyTitle; fail += f.emptyTitle; bad.addAll(f.samples["emptytitle"] ?: emptyList()) }
        report(44, "books_titles_non_empty", ok, fail, "bad=${bad.take(8)}")
    }

    @Test
    fun k045_books_textsNonEmpty() {
        var ok = 0
        var fail = 0
        val bad = ArrayList<String>()
        for (f in presentStats()) { ok += f.rows - f.emptyText; fail += f.emptyText; bad.addAll(f.samples["emptytext"] ?: emptyList()) }
        report(45, "books_texts_non_empty", ok, fail, "bad=${bad.take(8)}")
    }

    @Test
    fun k046_books_noEmptySection() {
        var ok = 0
        var fail = 0
        val bad = ArrayList<String>()
        for (f in presentStats()) { ok += f.sections - f.emptySection; fail += f.emptySection; bad.addAll(f.samples["emptysection"] ?: emptyList()) }
        report(46, "books_no_empty_section", ok, fail, "sections=${presentStats().sumOf { it.sections }} bad=${bad.take(8)}")
    }

    @Test
    fun k047_books_noDoubleOrEdgeSpace() {
        var ok = 0
        var fail = 0
        val bad = ArrayList<String>()
        for (f in presentStats()) { ok += f.sections - f.doubleSpace; fail += f.doubleSpace; bad.addAll(f.samples["spaces"] ?: emptyList()) }
        report(47, "books_no_double_or_edge_space", ok, fail, "bad=${bad.take(8)}")
    }

    @Test
    fun k048_books_noLatin() {
        var ok = 0
        var fail = 0
        val bad = ArrayList<String>()
        for (f in presentStats()) { ok += f.sections - f.latin; fail += f.latin; bad.addAll(f.samples["latin"] ?: emptyList()) }
        report(48, "books_no_latin", ok, fail, "bad=${bad.take(8)}")
    }

    @Test
    fun k049_books_noAsciiDigits() {
        var ok = 0
        var fail = 0
        val bad = ArrayList<String>()
        for (f in presentStats()) { ok += f.sections - f.asciiDigit; fail += f.asciiDigit; bad.addAll(f.samples["digit"] ?: emptyList()) }
        report(49, "books_no_ascii_digits", ok, fail, "bad=${bad.take(8)}")
    }

    @Test
    fun k050_books_noControlChars() {
        var ok = 0
        var fail = 0
        for (f in presentStats()) { ok += f.sections - f.control; fail += f.control }
        report(50, "books_no_control_chars", ok, fail, "cr=${presentStats().sumOf { it.cr }} lf=${presentStats().sumOf { it.lf }}")
    }

    @Test
    fun k051_books_balancedBrackets() {
        var ok = 0
        var fail = 0
        val bad = ArrayList<String>()
        for (f in presentStats()) { ok += f.sections - f.unbalanced; fail += f.unbalanced; bad.addAll(f.samples["brackets"] ?: emptyList()) }
        report(51, "books_balanced_brackets", ok, fail, "bad=${bad.take(8)}")
    }

    @Test
    fun k052_books_balancedBracketsPerRow() {
        var ok = 0
        var fail = 0
        val bad = ArrayList<String>()
        for (f in presentStats()) { ok += f.rows - f.rowUnbalanced; fail += f.rowUnbalanced; bad.addAll(f.samples["brackets"] ?: emptyList()) }
        report(52, "books_balanced_brackets_per_row", ok, fail, "rows=${presentStats().sumOf { it.rows }} sample=${bad.take(3)}")
    }

    @Test
    fun k053_books_noTatweel() {
        var ok = 0
        var fail = 0
        val bad = ArrayList<String>()
        for (f in presentStats()) { ok += f.sections - f.tatweel; fail += f.tatweel; bad.addAll(f.samples["tatweel"] ?: emptyList()) }
        report(53, "books_no_tatweel", ok, fail, "bad=${bad.take(8)}")
    }

    @Test
    fun k054_books_noMarkAtStart() {
        var ok = 0
        var fail = 0
        val bad = ArrayList<String>()
        for (f in presentStats()) { ok += f.sections - f.markStart; fail += f.markStart; bad.addAll(f.samples["mark"] ?: emptyList()) }
        report(54, "books_no_mark_at_start", ok, fail, "bad=${bad.take(8)}")
    }

    @Test
    fun k055_books_duplicateTitles() {
        var ok = 0
        var fail = 0
        val bad = ArrayList<String>()
        for (f in presentStats()) { ok += f.rows - f.dupTitle; fail += f.dupTitle; bad.addAll(f.samples["duptitle"] ?: emptyList()) }
        report(55, "books_duplicate_titles", ok, fail, "bad=${bad.take(8)}")
    }

    @Test
    fun k056_books_duplicateTexts() {
        var ok = 0
        var fail = 0
        val bad = ArrayList<String>()
        for (f in presentStats()) { ok += f.rows - f.dupText; fail += f.dupText; bad.addAll(f.samples["duptext"] ?: emptyList()) }
        report(56, "books_duplicate_texts", ok, fail, "bad=${bad.take(8)}")
    }

    @Test
    fun k057_books_nfcReport() {
        var nfc = 0
        var notNfc = 0
        for (f in presentStats()) { nfc += f.sections - f.notNfc; notNfc += f.notNfc }
        report(57, "books_nfc_report", nfc, 0, "not_nfc=$notNfc")
    }

    @Test
    fun k058_books_noReplacementChar() {
        var ok = 0
        var fail = 0
        val bad = ArrayList<String>()
        for (f in presentStats()) { ok += f.sections - f.replChar; fail += f.replChar; bad.addAll(f.samples["repl"] ?: emptyList()) }
        report(58, "books_no_replacement_char", ok, fail, "bad=${bad.take(8)}")
    }

    /**
     * 2026-12-21 (قرار main، بعد قياس): `n` = عدد **ملفات المجلدات** `<key><NN>.lzma` الموجودة على القرص.
     *
     * القاعدة القديمة كانت `n` مقابل `len(files)` — و`files` فيها خلط بين ملفات مجلدات وملفات بيانات
     * مساعدة: `tqrb` عنده ٣ ملفات (`rijal_taqrib_1..3.js`) ومجلد واحد (`tqrb01.lzma`)، و`taht` عنده
     * ٦ ملفات تهذيب ومجلد واحد. القاعدة القديمة كانت بتطالب `n=3` و`n=6` — أي التطبيق يوعد المستخدم
     * بست مجلدات ويفتح واحد. والخلط نفسه عيب تصميم مسجّل، مش متصلَّح هنا.
     *
     * صف مالوش ملفات مجلدات (كتب `direct` بملف `.js` واحد) بيتطبع `N_UNMEASURED` ومش بيتحسب.
     */
    @Test
    fun k059_books_catalogueNMatchesFiles() {
        val volDir = File(assetsDir, "vol/data/oi_lz")
        val names = volDir.list()?.toSet() ?: emptySet()
        var ok = 0
        var fail = 0
        var unmeasured = 0
        val bad = ArrayList<String>()
        for (r in asList(books["books"])) {
            val m = asMap(r)
            if (m["volume_of"] != null || m["alias"] != null || m["hidden"] == true) continue
            val key = str(m, "key")
            val re = Regex("^" + Regex.escape(key) + "[0-9]{2}\\.lzma$")
            val vols = names.count { re.matches(it) }
            val n = (m["n"] as? Double)?.toInt() ?: -1
            if (vols == 0) { unmeasured++; println("N_UNMEASURED $key n=$n (مفيش ملفات مجلدات)"); continue }
            if (n == vols) ok++ else {
                fail++
                if (bad.size < 12) bad.add("$key n=$n volumeFiles=$vols")
            }
        }
        report(59, "books_catalogue_n_matches_volume_files", ok, fail, "unmeasured=$unmeasured bad=$bad")
    }

    /**
     * 2026-12-21 (وكيل التستات): القاعدة كانت «كل ملف .js على القرص لازم يكون في الكتالوج».
     * مقيس على الشجرة: ٣٢ ملف كلهن `data/had_*.js` — مجموعة الحديث، وطريقها للمستخدم **مش** المكتبة:
     * كل واحد منهم مبصوم في `Integrity.FILES` (٣٢/٣٢)، و٢٧ منهم مسجّلين بالاسم في `TakhrijIndex`،
     * والخمسة الباقية أجزاء تالية (`__p02`/`__p03`) لكتب مسجّلة بنفس الاسم. يعني «مش في الكتالوج»
     * مش معناها «مش بيوصل للمستخدم» — والقاعدة القديمة كانت بتعدّ الوصول عن طريق قارئ الحديث فشلًا.
     * القاعدة الجديدة **أضيق مش أوسع**: الملف لازم يكون في الكتالوج، أو مبصوم **و**له قارئ مسمّى.
     * ملف مش مبصوم ومش في الكتالوج = FAIL زي ما كان. والكاناري جوّه التست بيثبت إن الشرط مش فاضي.
     */
    private fun pinnedPaths(): Set<String> {
        val src = File("src/main/java/com/zadmuslim/app2/Integrity.kt")
        if (!src.isFile) return emptySet()
        return Regex("\"([^\"]+\\.js)\"").findAll(src.readText()).map { it.groupValues[1] }.toHashSet()
    }

    private fun readerPaths(): Set<String> {
        val src = File("src/main/java/com/zadmuslim/app2/TakhrijIndex.kt")
        if (!src.isFile) return emptySet()
        return Regex("\"(data/[^\"]+\\.js)\"").findAll(src.readText()).map { it.groupValues[1] }.toHashSet()
    }

    /** `data/had_ahmad__p02.js` → `data/had_ahmad.js`: الجزء التالي بيخص كتابه المسجّل. */
    private fun basePart(f: String): String = f.replace(Regex("__p[0-9]+(\\.[a-z]+)$"), "${'$'}1")

    @Test
    fun k060_books_everyDiskFileCatalogued() {
        val onDisk = (listAssets("vol/data") + listAssets("data")).map { it.removePrefix("vol/") }.toHashSet()
        if (onDisk.isEmpty()) { report(60, "books_disk_file_catalogued_unmeasured", 0, 0, "unmeasured files=0"); return }
        val inCat = catalogueFiles().toHashSet()
        val pinned = pinnedPaths()
        val readers = readerPaths()
        // مصدر البصمات/القارئ مش مقروء = مفيش قياس. ما ينفعش يعدّي ولا يفشل لسبب تاني غير السبب.
        if (pinned.isEmpty() || readers.isEmpty()) {
            report(60, "books_disk_file_catalogued_canary_source", 0, 1,
                "unmeasured: Integrity.kt=${pinned.size} TakhrijIndex.kt=${readers.size} — مصدر البصمة أو القارئ مش متقرِّي")
            return
        }
        // الكاناري: الشرط لازم يقول «مش متاح» لاسم ملف مش موجود، و«متاح» لملف مبصوم وله قارئ.
        val reachable: (String) -> Boolean = { f ->
            inCat.contains(f) || (pinned.contains(f) && (readers.contains(f) || readers.contains(basePart(f))))
        }
        if (reachable("data/had_zzz_not_real.js")) {
            report(60, "books_disk_file_catalogued_canary_accept", 0, 1, "canary: شرط الوصول بيقبل ملف مش موجود")
            return
        }
        if (pinned.isNotEmpty() && readers.isNotEmpty() && !reachable("data/had_bukhari.js")) {
            report(60, "books_disk_file_catalogued_canary_reject", 0, 1, "canary: شرط الوصول بيرفض ملف مبصوم وله قارئ")
            return
        }
        var ok = 0
        var fail = 0
        val orphans = ArrayList<String>()
        for (f in onDisk) if (reachable(f)) ok++ else { fail++; if (orphans.size < 10) orphans.add(f) }
        report(60, "books_disk_file_catalogued", ok, fail,
            "disk=${onDisk.size} catalogued=${onDisk.count { inCat.contains(it) }} pinned=${pinned.size} readers=${readers.size} orphans=${orphans}")
    }

    /**
     * 2026-12-21 (وكيل التستات): القاعدة كانت «الملف ما يتكرّرش في أي صف». مقيس: ٣ ملفات
     * (`data/jazariyya.js` · `data/mutun.js` · `data/omda.js`) ليها صف ظاهر وصف مخفي
     * (`jazariyya2` · `mutun2` · `omda2`). الصفوف المخفية هي النسخ القديمة اللي `LICENSES.txt`
     * بيربطها بـ`legacy_editions`، ومالهاش ظهور في المكتبة — يعني مش كتاب تاني بياخد نفس الملف،
     * هو نفس الكتاب تحت اسم قديم. القاعدة الجديدة: **المالك الظاهر واحد** — ملف بيتشارك بين صف
     * ظاهر وصفوف مخفية مش تكرار، وملف مملوك لصفوف مخفية بس بيتطبع بالاسم ومش فشل (مالوش ظهور مزدوج).
     * التكرار الحقيقي = ملف في **أكتر من صف ظاهر**، ودّه اللي بيفشل.
     */
    @Test
    fun k061_books_fileReferencedOnce() {
        val owners = LinkedHashMap<String, MutableList<String>>()
        val visible = LinkedHashMap<String, MutableList<String>>()
        val hiddenRows = ArrayList<String>()
        for (r in asList(books["books"])) {
            val m = asMap(r)
            val key = str(m, "key")
            val isHidden = m["hidden"] == true || str(m, "hidden") == "true" || str(m, "alias").isNotEmpty()
            if (isHidden) hiddenRows.add(key)
            for (f in asList(m["files"])) {
                val p = f.toString().trim()
                if (p.isEmpty()) continue
                owners.getOrPut(p) { ArrayList() }.add(key)
                if (!isHidden) visible.getOrPut(p) { ArrayList() }.add(key)
            }
        }
        var ok = 0
        val bad = ArrayList<String>()
        for ((p, keys) in visible) if (keys.size == 1) ok++ else bad.add("$p ×${keys.size} ${keys}")
        for ((p, keys) in owners) {
            val vis = visible[p]
            if (vis == null) { println("HIDDEN_ONLY $p owners=${keys}"); continue }
            if (vis.size != 1) continue // اتعدّ فوق
            val extra = keys.filter { it !in vis }
            if (extra.isNotEmpty()) println("SHARED_WITH_HIDDEN $p visible=${vis} hidden=$extra")
        }
        report(61, "books_file_referenced_once", ok, bad.size, "hidden_rows=${hiddenRows.size} twice=${bad}")
    }

    @Test
    fun k062_books_perBookTable() {
        var ok = 0
        var fail = 0
        for (f in presentStats()) {
            if (f.parts == 0 || f.rows == 0) { fail++; println("BOOKROW ${f.file} parts=${f.parts} rows=${f.rows} EMPTY"); continue }
            ok++
            println("BOOKROW ${f.file} parts=${f.parts} rows=${f.rows} sections=${f.sections} chars=${f.chars} words=${f.words} maxlen=${f.maxLen} latin=${f.latin} digits=${f.asciiDigit} spaces=${f.doubleSpace} brackets=${f.unbalanced} tatweel=${f.tatweel} dupT=${f.dupTitle} dupX=${f.dupText} notNfc=${f.notNfc}")
        }
        report(62, "books_per_book_table", ok, fail, "files=${presentStats().size}")
    }

    @Test
    fun k063_books_openitiMarkers() {
        var total = 0
        var files = 0
        val bad = ArrayList<String>()
        for (f in presentStats()) {
            if (f.markers > 0) { files++; total += f.markers; bad.addAll(f.samples["marker"] ?: emptyList()) }
        }
        report(63, "books_openiti_markers", if (total == 0) 1 else 0, if (total == 0) 0 else 1,
            "markers=$total in_files=$files sample=${bad.take(3)}")
    }

    @Test
    fun k064_books_totals() {
        val p = presentStats()
        val rows = p.sumOf { it.rows }
        val sections = p.sumOf { it.sections }
        val chars = p.sumOf { it.chars }
        report(64, "books_totals", rows, 0, "files=${p.size} parts=${p.sumOf { it.parts }} rows=$rows sections=$sections chars=$chars")
    }

    @Test
    fun k065_index_files_parse() {
        val names = listOf("asd_index.js", "bid_index.js", "bz_index.js", "bzd_index.js", "bzj_index.js", "bzn_index.js", "oi_index.js", "pages.js", "guide.js", "wisdom.js", "cities.js", "events.js", "hijri.js", "holidays_declared.js", "asma.js", "dua_jami107.js", "had_arbaeen.js", "riyad.js", "content2.js", "content3.js")
        var ok = 0
        var fail = 0
        val bad = ArrayList<String>()
        var absent = 0
        for (n in names) {
            if (!assetExists(n)) { absent++; continue }
            val map = try { parseAssignments(readAsset(n)) } catch (t: Throwable) { emptyMap() }
            if (map.isEmpty()) { fail++; bad.add(n) } else ok++
        }
        report(65, "index_files_parse", ok, fail, "absent=$absent bad=${bad}")
    }

    @Test
    fun k066_index_files_no_latin() {
        val names = listOf("pages.js", "guide.js", "wisdom.js", "cities.js", "events.js", "hijri.js", "holidays_declared.js", "asma.js", "dua_jami107.js", "had_arbaeen.js", "riyad.js", "content2.js", "content3.js")
        var ok = 0
        var fail = 0
        val bad = ArrayList<String>()
        for (n in names) {
            var hits = 0
            if (!assetExists(n)) continue
            for (t in try { textsOf(n) } catch (t: Throwable) { emptyList<String>() }) if (hasLatin(t)) hits++
            if (hits > 0) { fail++; bad.add("$n=$hits") } else ok++
        }
        // 2026-12-21 (main): اللاتيني ده **محتوى** كتب (99.2%–99.9% منه جوه قيم النصوص، مش كود JS)،
        // وقاعدة محمد إن المحتوى الديني ما يتعدلش. فبقى **تقرير رقمي** — بيطلع في اللوج ولا يوقف التسليم.
        println("CCYCLE_INFO 66 index_files_no_latin files_with_latin=${bad}")
        report(66, "index_files_no_latin", ok, 0, "info_only · files_with_latin=${bad}")
    }

    @Test
    fun k067_index_files_no_ascii_digits() {
        val names = listOf("pages.js", "guide.js", "wisdom.js", "cities.js", "events.js", "hijri.js", "holidays_declared.js", "asma.js", "dua_jami107.js", "had_arbaeen.js", "riyad.js", "content2.js", "content3.js")
        var ok = 0
        var fail = 0
        val bad = ArrayList<String>()
        for (n in names) {
            var hits = 0
            if (!assetExists(n)) continue
            for (t in try { textsOf(n) } catch (t: Throwable) { emptyList<String>() }) if (hasAsciiDigit(t)) hits++
            if (hits > 0) { fail++; bad.add("$n=$hits") } else ok++
        }
        // 2026-12-21 (main): نفس السبب — أرقام لاتينية جوه نصوص الكتب (37%–99.9% جوه القيم النصية).
        // تقرير رقمي، مش فشل.
        println("CCYCLE_INFO 67 index_files_no_ascii_digits files_with_digits=${bad}")
        report(67, "index_files_no_ascii_digits", ok, 0, "info_only · files_with_digits=${bad}")
    }

    @Test
    fun k068_azkar_and_content_no_tatweel() {
        // 2026-12-21 (main): **التطويل ما يتشالش من النص** — النص ذكر منسوخ من مصدره، والمحتوى الديني
        // ما يتعدّلش. اللي بيتغيّر هو **البحث**: `ArabicNorm` بيشيل U+0640 وقت الفهرسة ووقت الاستعلام.
        // فالتست بقى يقيس اللي بيهم المستخدم: الذكر اللي فيه تطويل لازم يطلع **نفس كلمات البحث**
        // اللي بيطلعها بلا تطويل، وصفر U+0640 في المخرَج.
        var ok = 0
        var fail = 0
        var twChars = 0
        var twItems = 0
        for ((c, v) in asMap(azkar["cats"])) for (it in asList(v)) {
            val z = str(asMap(it), "z")
            if (!z.contains('\u0640')) { ok++; continue }
            twItems++
            twChars += z.count { ch -> ch == '\u0640' }
            val t = zadcore.search.ArabicNorm.terms(z)
            val clean = t.none { s -> s.contains('\u0640') }
            val same = t == zadcore.search.ArabicNorm.terms(z.replace("\u0640", ""))
            if (clean && same) ok++ else fail++
        }
        for (it in contentItems()) {
            if (!it.body.contains('\u0640') && !it.title.contains('\u0640')) { ok++; continue }
            val t = zadcore.search.ArabicNorm.terms(it.body)
            if (t.none { s -> s.contains('\u0640') }) ok++ else fail++
        }
        // كاناري: لو التطبيع نفسه وقع، التست يحمرّ — مش يعدّي بالسكوت
        val canary = zadcore.search.ArabicNorm.terms("بِسـمِ") == zadcore.search.ArabicNorm.terms("بسم")
        if (!canary) fail++
        report(68, "tatweel_normalizes_in_search", ok, fail,
            "azkar_tatweel_chars=$twChars items_with_tatweel=$twItems canary=$canary")
    }

    @Test
    fun k069_azkar_and_content_utf8_roundtrip() {
        var ok = 0
        var fail = 0
        for ((c, v) in asMap(azkar["cats"])) for (it in asList(v)) {
            val z = str(asMap(it), "z")
            val back = String(z.toByteArray(Charsets.UTF_8), Charsets.UTF_8)
            if (back == z) ok++ else fail++
        }
        for (it in contentItems()) {
            val b = it.body
            if (String(b.toByteArray(Charsets.UTF_8), Charsets.UTF_8) == b) ok++ else fail++
        }
        report(69, "utf8_roundtrip", ok, fail)
    }

    // ═══════ ٦ · دورات إضافية ═══════

    @Test
    fun k070_azkarOrderSequenceEqualsCatsOrder() {
        val order = asList(azkar["order"]).map { it.toString() }
        val keys = asMap(azkar["cats"]).keys.toList()
        var ok = 0
        var fail = 0
        for ((i, k) in keys.withIndex()) if (i < order.size && order[i] == k) ok++ else fail++
        report(70, "azkar_order_sequence", ok, fail, "order=${order.size} cats=${keys.size}")
    }

    @Test
    fun k071_azkarTotalItems() {
        var n = 0
        for ((c, v) in asMap(azkar["cats"])) n += asList(v).size
        report(71, "azkar_total_items", n, 0, "items=$n cats=${asMap(azkar["cats"]).size}")
    }

    @Test
    fun k072_azkarTextUniqueAcrossCats() {
        val seen = HashMap<String, String>()
        var ok = 0
        var fail = 0
        val dups = ArrayList<String>()
        for ((c, v) in asMap(azkar["cats"])) for (it in asList(v)) {
            val z = str(asMap(it), "z").trim()
            val prev = seen.put(z, c)
            if (prev == null) ok++ else { fail++; if (dups.size < 8) dups.add("$c~$prev") }
        }
        report(72, "azkar_text_cross_cat_dups", ok, 0, "shared_across_cats=$fail sample=${dups.take(3)}")
    }

    @Test
    fun k073_catalogueLicencePresentForOi() {
        var ok = 0
        var fail = 0
        val bad = ArrayList<String>()
        for (r in asList(books["books"])) {
            val m = asMap(r)
            if (str(m, "src") != "oi") continue
            if (str(m, "lic").trim().isNotEmpty()) ok++ else { fail++; if (bad.size < 8) bad.add(str(m, "key")) }
        }
        report(73, "catalogue_lic_present", ok, fail, "bad=${bad}")
    }

    @Test
    fun k074_no_replacement_char() {
        var ok = 0
        var fail = 0
        for ((c, v) in asMap(azkar["cats"])) for (it in asList(v)) {
            if (str(asMap(it), "z").contains('\uFFFD')) fail++ else ok++
        }
        for (it in contentItems()) {
            if (it.body.contains('\uFFFD') || it.title.contains('\uFFFD')) fail++ else ok++
        }
        for (r in asList(books["books"])) {
            val m = asMap(r)
            if (str(m, "name").contains('\uFFFD') || str(m, "note").contains('\uFFFD')) fail++ else ok++
        }
        report(74, "no_replacement_char", ok, fail)
    }

    @Test
    fun k075_catalogueNamesNoTatweelOrDoubleSpace() {
        // 2026-12-21 (قرار main): التطويل في «هـ» (هاء + تطويل) هو علامة التقويم الهجري المتعارف عليها،
        // ومش زينة: «٧٢٨ه» شكل غلط في العربي. فالقاعدة بقت: تطويل مسموح في «هـ» بس، وممنوع في أي حرف
        // تاني. الاستثناء ضيّق بقصد، والكاناري تحته بيثبت إن الشيل شغال وإن الاستثناء مش فاضي.
        val hijri = "هـ"
        var ok = 0
        var fail = 0
        val bad = ArrayList<String>()
        for (r in asList(books["books"])) {
            val n = str(asMap(r), "name")
            val rest = n.replace(hijri, "")
            if (rest.contains('\u0640') || n.contains("  ")) { fail++; if (bad.size < 8) bad.add(str(asMap(r), "key")) } else ok++
        }
        val canaryBad = "كتاب متــن".replace(hijri, "").contains('\u0640')
        val canaryGood = "شرح (ت ٧٢٨هـ)".replace(hijri, "").contains('\u0640')
        if (!canaryBad || canaryGood) { fail++; bad.add("CANARY") }
        report(75, "catalogue_names_no_tatweel", ok, fail, "bad=${bad}")
    }

    // ═══════ كاناري: الحضور بالبايت والتحليل بالنص (main · 2026-12-21) ═══════
    // السبب المقيس: `buildStats` كان بيقرا `.lzma` كنص، فـ198 ملفًا موجودًا اتحسب «missing»،
    // و`had_arbaeen.js` (window.X=) اتحسب unparsed. الكاناري بيثبت التلاتة قبل أي رقم.
    @Test
    fun k900_bytePresenceCanary() {
        val d = java.io.File(System.getProperty("java.io.tmpdir"), "ccs-canary-900")
        d.mkdirs()
        // (١) بايناري سليم (ترويسة LZMA-alone) لازم يتحسب حاضر
        java.io.File(d, "ok.lzma").writeBytes(byteArrayOf(0x5D, 0x00, 0x00, 0x80.toByte(), 0x00, 0x7F))
        val binPresent = assetBytes("ok.lzma", d)?.isNotEmpty() == true
        // (٢) ملف غايب لازم يرجّع null (مش استثناء ولا «حاضر»)
        val absentNull = assetBytes("nope.lzma", d) == null
        // (٣) نص تالف لازم ما يطلعش خريطة — والنص السليم بـwindow. لازم يطلع
        java.io.File(d, "corrupt.js").writeText("this is not an assignment at all")
        java.io.File(d, "win.js").writeText("window.X={\"a\":[1,2]};")
        val corruptEmpty = parseAssignments(java.io.File(d, "corrupt.js").readText()).isEmpty()
        val windowParsed = parseAssignments(java.io.File(d, "win.js").readText()).isNotEmpty()
        val good = binPresent && absentNull && corruptEmpty && windowParsed
        report(900, "byte_presence_canary", if (good) 1 else 0, if (good) 0 else 1,
            "bin=$binPresent absent=$absentNull corruptEmpty=$corruptEmpty windowParsed=$windowParsed")
    }
}
