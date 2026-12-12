/* فين وقت المقتطف؟ بنقيس resolve لوحده بعد ما نجيب الصفوف بدون مقتطفات */
import zadcore.*
import java.io.File

fun main(args: Array<String>) {
    val zsiPath = args[0]; val pairsPath = args[1]; val goldPath = args[2]
    val pairs = HashMap<String, ArrayList<Pair<String, String>>>()
    for (l in File(pairsPath).readLines(Charsets.UTF_8)) {
        if (l.isEmpty()) continue
        val a = l.split('\t'); if (a.size < 4) continue
        pairs.getOrPut(a[0]) { ArrayList() }.add(Pair(a[2], a[3]))
    }
    val resolve: (String, Int) -> LibSearch.Doc? = { bk, ord ->
        val ps = pairs[bk]
        if (ps == null) null else {
            val lines = ZsiDocs.pick(bk, ord, ps)
            if (lines == null) null else LibSearch.Doc(bk, lines.firstOrNull() ?: "", lines)
        }
    }
    val idx = SearchIndex.open(File(zsiPath))
    var rowsTotal = 0L; var pickTotal = 0L; var bodyTotal = 0L; var chars = 0L
    var worst = 0L; var worstQ = ""
    for (l in File(goldPath).readLines(Charsets.UTF_8)) {
        if (l.isBlank() || l.startsWith("#")) continue
        val a = l.split('\t'); if (a.size < 3) continue
        val q = a[0].trim()
        val rows = LibFastRows.rows(idx, q, 20, resolve)
        var qp = 0L
        for (r in rows) {
            val ps = pairs[r.bookKey] ?: continue
            val t0 = System.nanoTime()
            val lines = ZsiDocs.pick(r.bookKey, r.ordinal, ps)
            val t1 = System.nanoTime()
            val txt = if (lines == null) "" else ZsiDocs.body(r.bookKey, lines.firstOrNull() ?: "", lines.drop(1).joinToString(" "))
            val t2 = System.nanoTime()
            qp += (t2 - t0)
            pickTotal += (t1 - t0); bodyTotal += (t2 - t1)
            chars += txt.length
            rowsTotal++
        }
        if (qp > worst) { worst = qp; worstQ = q.take(30) }
    }
    println("rows=$rowsTotal pick=" + pickTotal / 1_000_000 + "ms body=" + bodyTotal / 1_000_000 +
        "ms total=" + (pickTotal + bodyTotal) / 1_000_000 + "ms chars=" + chars +
        " worst_query=" + worst / 1_000_000 + "ms (" + worstQ + ")")
    idx.close()
}
