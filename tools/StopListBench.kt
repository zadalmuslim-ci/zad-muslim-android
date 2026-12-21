/* قياس الستوب-ليست الهيكلية: قبل/بعد على نفس الأسئلة ونفس الفهرس. */
import zadcore.BookSearch
import zadcore.SearchIndex
import java.io.File

private val STRUCT = setOf("شروط", "احكام", "باب", "كتاب", "فصل", "مساله", "حكم", "حكمه")

private fun openIndex(path: String): SearchIndex {
    val f = File(path)
    val head = f.inputStream().use { val b = ByteArray(2); it.read(b); b }
    val raw = if (head.size == 2 && head[0] == 0x1f.toByte() && head[1] == 0x8b.toByte()) {
        val tmp = File.createTempFile("idx", ".bin")
        java.util.zip.GZIPInputStream(f.inputStream()).use { i -> tmp.outputStream().use { o -> i.copyTo(o) } }
        tmp
    } else f
    return SearchIndex.open(raw)
}

private fun expandAliases(q: String, rules: List<Pair<String, String>>): String {
    var s = " " + q + " "
    for (r in rules) {
        s = if (r.second.isEmpty()) s.replace(" " + r.first + " ", " ")
        else s.replace(" " + r.first + " ", " " + r.second + " ")
    }
    return s.trim().replace(Regex("\\s+"), " ")
}

fun main(args: Array<String>) {
    val index = openIndex(args[0])
    val gold = File(args[1])
    val aliasPath = args[2]
    val rules = ArrayList<Pair<String, String>>()
    for (line in File(aliasPath).readLines()) {
        val l = line.trim()
        if (l.isEmpty() || l.startsWith("#")) continue
        val a = l.split('\t')
        if (a.size < 2) continue
        if (a[0].trim().isNotEmpty()) rules.add(a[0].trim() to a[1].trim())
    }
    println("aliases=" + rules.size)
    var n = 0; var b1 = 0; var b3 = 0; var b10 = 0
    var a1 = 0; var a3 = 0; var a10 = 0
    var affected = 0; var lost = 0; var gained = 0
    for (raw in gold.readLines()) {
        if (raw.startsWith("#") || raw.isBlank()) continue
        val c = raw.split('\t')
        if (c.size < 3) continue
        val q = c[1].trim()
        if (q.isEmpty()) continue
        val goldSet = HashSet<String>()
        for (k in listOf(c[2], if (c.size > 3) c[3] else "")) {
            for (piece in k.split(';', ',', ' ')) {
                val p = piece.trim()
                if (p.contains('#')) goldSet.add(p)
            }
        }
        if (goldSet.isEmpty()) continue
        n++
        val e0 = expandAliases(q, rules)
        val kept = e0.split(' ').filter { it.isNotBlank() && it !in STRUCT }
        val e1 = if (kept.isEmpty()) e0 else kept.joinToString(" ")
        val hasStruct = e0.split(' ').any { it in STRUCT }
        if (hasStruct) affected++
        val h0 = BookSearch.search(index, e0, limit = 10)
        val h1 = BookSearch.search(index, e1, limit = 10)
        fun rank(h: List<zadcore.SearchHit>): Int {
            for (i in h.indices) if (goldSet.contains(h[i].bookKey + "#" + h[i].ordinal)) return i + 1
            return 0
        }
        val r0 = rank(h0); val r1 = rank(h1)
        if (r0 in 1..1) b1++
        if (r0 in 1..3) b3++
        if (r0 in 1..10) b10++
        if (r1 in 1..1) a1++
        if (r1 in 1..3) a3++
        if (r1 in 1..10) a10++
        if (r0 in 1..10 && r1 !in 1..10) { lost++; println("LOST qid=" + c[0] + " before=" + r0 + " after=0") }
        if (r0 !in 1..10 && r1 in 1..10) { gained++; println("GAINED qid=" + c[0] + " before=0 after=" + r1) }
        if (r0 != r1) println("DIFF qid=" + c[0] + " " + r0 + "->" + r1 + " | " + q.take(40))
    }
    println("----")
    println("N=" + n + " affected=" + affected)
    println("before: top1=" + b1 + "/" + n + " top3=" + b3 + "/" + n + " top10=" + b10 + "/" + n)
    println("after : top1=" + a1 + "/" + n + " top3=" + a3 + "/" + n + " top10=" + a10 + "/" + n)
    println("lost=" + lost + " gained=" + gained)
}
