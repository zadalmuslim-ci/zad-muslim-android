/* © زاد المسلم · 2026 */
import zadcore.BookSearch
import zadcore.SearchIndex
import zadcore.SearchNorm
import java.io.File

/**
 * مقياس البحث — أمر واحد يطبع الأرقام بصيغة ثابتة.
 *
 *   --index        فهرس ZSI1 لقياس R@k (gz أو خام)
 *   --gold-doc     TSV: qid · question · bookKey#ordinal · title · … · status   (status=mapped)
 *   --gold-answer  TSV: qid · question · bookKey#ordinal · topic · …
 *   --zero         TSV: qid · question
 *   --index-answer فهرس بديل لـANSWER_PRESENT/ZERO (افتراضي: --index)
 *   --limit        عدد النتائج (افتراضي ١٠)
 */
private fun help() {
    println("usage: SearchBench --index FILE --gold-doc TSV --gold-answer TSV --zero TSV [--index-answer FILE] [--limit N]")
}

private fun openIndex(path: String): SearchIndex {
    val f = File(path)
    if (!f.exists()) { System.err.println("::error::الفهرس مش موجود: $path"); kotlin.system.exitProcess(2) }
    val head = f.inputStream().use { val b = ByteArray(2); it.read(b); b }
    val raw = if (head.size == 2 && head[0] == 0x1f.toByte() && head[1] == 0x8b.toByte()) {
        val tmp = File.createTempFile("idx", ".bin")
        java.util.zip.GZIPInputStream(f.inputStream()).use { i -> tmp.outputStream().use { o -> i.copyTo(o) } }
        tmp
    } else f
    return SearchIndex.open(raw)
}

private val PRE = arrayOf("وال", "بال", "كال", "فال", "ال", "لل", "و", "ف", "ب", "ل", "ي", "ت", "ن", "م", "ات")
private val SUF = arrayOf("ات", "ين", "ون", "ان", "ها", "هم", "كم", "نا", "ة", "ه", "ي")

private fun stemForms(word: String): List<String> {
    val out = ArrayList<String>(6)
    fun add(w: String) { if (w.length >= 3 && w !in out) out.add(w) }
    add(word)
    var s = word
    for (p in PRE) if (s.length > p.length + 2 && s.startsWith(p)) { s = s.substring(p.length); add(s); break }
    var t = s
    for (x in SUF) if (t.length > x.length + 2 && t.endsWith(x)) { t = t.substring(0, t.length - x.length); add(t); break }
    for (r in listOf(s, t)) {
        if (r.length != 3) continue
        val a = r[0]; val b = r[1]; val c = r[2]
        add("$a" + "ا" + "$b$c"); add("$a" + "وا" + "$b$c"); add("ا" + "$a$b" + "ا" + "$c"); add("م" + "$a$b" + "و" + "$c")
    }
    return out
}

private val ENGINE_STEM: ((String) -> List<String>)? = run {
    val meth = try { BookSearch::class.java.getMethod("stemForms", String::class.java) } catch (e: Throwable) { null }
    if (meth == null) null
    else { w: String -> @Suppress("UNCHECKED_CAST") (meth.invoke(BookSearch, w) as List<String>) }
}

private fun stem(w: String): List<String> = ENGINE_STEM?.invoke(w) ?: stemForms(w)

private fun rows(path: String): List<List<String>> =
    File(path).readLines().filter { it.isNotBlank() && !it.startsWith("#") && !it.startsWith("qid") }
        .map { it.split("\t") }

fun main(args: Array<String>) {
    var index = ""; var goldDoc = ""; var goldAnswer = ""; var zero = ""; var indexAnswer = ""; var limit = 10
    var i = 0
    while (i < args.size) {
        when (args[i]) {
            "--index" -> { index = args[++i] }
            "--gold-doc" -> { goldDoc = args[++i] }
            "--gold-answer" -> { goldAnswer = args[++i] }
            "--zero" -> { zero = args[++i] }
            "--index-answer" -> { indexAnswer = args[++i] }
            "--limit" -> { limit = args[++i].toInt() }
            "--help", "-h" -> { help(); return }
            else -> { System.err.println("::error::خيار مش معروف: ${args[i]}"); help(); kotlin.system.exitProcess(2) }
        }
        i++
    }
    if (index.isEmpty()) { help(); kotlin.system.exitProcess(2) }
    println("STEM_SOURCE=" + (if (ENGINE_STEM != null) "ENGINE" else "STANDALONE"))

    if (goldDoc.isNotEmpty()) {
        val idx = openIndex(index)
        var hit10 = 0; var hit5 = 0; var n = 0
        for (r in rows(goldDoc)) {
            if (r.size < 6 || r[5] != "mapped") continue
            val key = r[2].substringBefore("#"); val ord = r[2].substringAfter("#").toIntOrNull() ?: -1
            n++
            val hits = BookSearch.search(idx, r[1], limit = limit)
            if (hits.any { it.bookKey == key && it.ordinal == ord }) hit10++
            if (hits.take(5).any { it.bookKey == key && it.ordinal == ord }) hit5++
        }
        println("R@$limit=$hit10/$n")
        println("R@5=$hit5/$n")
    }

    if (goldAnswer.isNotEmpty()) {
        val idx = openIndex(if (indexAnswer.isNotEmpty()) indexAnswer else index)
        val n = idx.docCount
        val titles = Array(n) { SearchNorm.norm(idx.titleOf(it)) }
        var ok = 0; var tot = 0
        for (r in rows(goldAnswer)) {
            if (r.size < 4) continue
            val topic = SearchNorm.norm(r[3]).split(' ').filter { it.length > 1 && !it.all { c -> c.isDigit() } }
            if (topic.isEmpty()) continue
            tot++
            val hits = BookSearch.search(idx, r[1], limit = limit)
            val found = hits.any { h ->
                val tt = HashSet<String>()
                for (w in titles[h.docId].split(' ')) if (w.isNotEmpty()) { tt.add(w); tt.addAll(stem(w)) }
                topic.all { t ->
                    val f = stem(t)
                    (if (f.isEmpty()) listOf(t) else f).any { it in tt }
                }
            }
            if (found) ok++
        }
        println("ANSWER_PRESENT=$ok/$tot")
    }

    if (zero.isNotEmpty()) {
        val idx = openIndex(if (indexAnswer.isNotEmpty()) indexAnswer else index)
        var z = 0; var tot = 0
        for (r in rows(zero)) {
            if (r.size < 2) continue
            tot++
            if (BookSearch.search(idx, r[1], limit = limit).isEmpty()) z++
        }
        println("ZERO_RESULT=$z/$tot")
    }
}
