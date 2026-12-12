/* تشخيص الفشل: موضع الإجابة في أول ٦٠ نتيجة + كلمات السؤال اللي مش في الفهرس */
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
    var qid = 0
    for (l in File(goldPath).readLines(Charsets.UTF_8)) {
        if (l.isBlank() || l.startsWith("#")) continue
        val a = l.split('\t'); if (a.size < 3) continue
        qid++
        val q = a[0].trim(); val target = a[1].trim() + "#" + a[2].trim()
        val rows = LibFastRows.rows(idx, q, 60, resolve)
        val pos = rows.indexOfFirst { it.bookKey + "#" + it.ordinal == target } + 1
        val terms = BookSearch.terms(q)
        val missing = terms.filter { idx.docFreq(it) == 0 }
        val top1 = if (rows.isEmpty()) "-" else rows[0].bookKey + "#" + rows[0].ordinal
        val top1title = if (rows.isEmpty()) "-" else rows[0].title.take(48)
        println(listOf("M", qid.toString(), pos.toString(), terms.size.toString(),
            missing.joinToString(",").ifEmpty { "-" }, target, top1, top1title).joinToString("\t"))
    }
    idx.close()
}
