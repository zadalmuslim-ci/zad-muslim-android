/* © زاد المسلم · 2026 */
import zadcore.LibFastRoute
import zadcore.SearchIndex
import zadcore.ZsiDocs
import java.io.File

/**
 * هارنس قياس البحث على gold — بيمر من نفس مسار الشاشة (`LibFastRoute` → `LibFastRows`)، مش من محرك تاني.
 * المخرج سطر لكل سؤال: `Q <qid> <ms> <source> <book#section,…>`، والمقارنة والـrc في `tools/search_gold.py`.
 */
fun main(args: Array<String>) {
    // القياس بيقرا المرادفات من مجلد (ZAD_ALIAS_DIR) لأن أصول الـassets مش في الشجرة وقت الـbench.
    System.getenv("ZAD_ALIAS_DIR")?.let { d ->
        zadcore.SearchAliases.ensure { p -> java.io.File(d, p).takeIf { it.isFile }?.readText(Charsets.UTF_8) }
    }
    var indexPath = ""; var goldPath = ""; var pairsPath = ""; var limit = 10
    var i = 0
    while (i < args.size) {
        when (args[i]) {
            "--index" -> { indexPath = args[i + 1]; i++ }
            "--gold" -> { goldPath = args[i + 1]; i++ }
            "--pairs" -> { pairsPath = args[i + 1]; i++ }
            "--limit" -> { limit = args[i + 1].toIntOrNull() ?: 10; i++ }
        }
        i++
    }
    if (indexPath.isEmpty() || goldPath.isEmpty()) {
        System.err.println("usage: SearchGold --index FILE --gold FILE [--pairs FILE] [--limit N]")
        kotlin.system.exitProcess(2)
    }
    val pairs = HashMap<String, MutableList<Pair<String, String>>>()
    if (pairsPath.isNotEmpty()) {
        for (l in File(pairsPath).readLines(Charsets.UTF_8)) {
            if (l.isEmpty()) continue
            val a = l.split('\t'); if (a.size < 4) continue
            pairs.getOrPut(a[0]) { ArrayList() }.add(Pair(a[2], a[3]))
        }
    }
    val resolve: (String, Int) -> zadcore.LibSearch.Doc? = { bk, ord ->
        val ps = pairs[bk]
        if (ps == null) null else {
            val lines = ZsiDocs.pick(bk, ord, ps)
            if (lines == null) null else zadcore.LibSearch.Doc(bk, lines.firstOrNull() ?: "", lines)
        }
    }
    val idx = SearchIndex.open(File(indexPath))
    println("INDEX docs=" + idx.docCount + " terms=" + idx.termCount + " books=" + idx.bookCount())
    var seq = 0
    for (l in File(goldPath).readLines(Charsets.UTF_8)) {
        if (l.isBlank() || l.startsWith("#")) continue
        val a = l.split('\t')
        if (a.size < 3) continue
        if (a[0].trim().lowercase() == "question") continue
        // عقد الـgold: question · expected_book_key · expected_section_id (من غير qid)
        val q = a[0].trim()
        val qid = (++seq).toString()
        val t0 = System.nanoTime()
        val out = LibFastRoute.search(idx, q, limit, resolve, thin = 3) { null }
        val ms = (System.nanoTime() - t0) / 1_000_000
        val ids = out.rows.joinToString(",") { it.bookKey + "#" + it.ordinal }
        println("Q\t" + qid + "\t" + ms + "\t" + out.source + "\t" + ids)
        // تكرار كل كلمة في الفهرس — بيشرح الفشل: كلمة مش في الفهرس ≠ ترتيب غلط.
        // الفتح مش البحث: هل القسم اللي الفهرس قصده بيتفتح فعلًا؟
        val tgtKey = a[1].trim(); val tgtSec = a[2].trim()
        val tgtOpened = if (tgtKey.isEmpty() || tgtSec.isEmpty()) -1 else
            (if (resolve(tgtKey, tgtSec.toIntOrNull() ?: -1) != null) 1 else 0)
        val topOpened = if (out.rows.isEmpty()) -1 else
            (if (resolve(out.rows[0].bookKey, out.rows[0].ordinal) != null) 1 else 0)
        println("O\t" + qid + "\t" + tgtOpened + "\t" + topOpened)
        val ts = zadcore.SearchNorm.terms(q)
        val dfs = ts.joinToString(",") { it + "=" + idx.docFreq(it) }
        println("T\t" + qid + "\t" + dfs)
    }
    idx.close()
}
