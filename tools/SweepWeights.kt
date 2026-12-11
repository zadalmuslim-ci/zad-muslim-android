import zadcore.*
import java.io.File

class D(val bk: String, val bn: String, val ord: Int, val title: String, val body: String)

fun main(a: Array<String>) {
    val docsPath = a[0]; val idxPath = a[1]; val goldPath = a[2]; val inbodyPath = a[3]
    val gold = LinkedHashMap<String, Pair<String, List<String>>>()
    val qs = ArrayList<Pair<String, String>>()
    for (l in File(goldPath).readLines(Charsets.UTF_8)) {
        if (l.startsWith("#")) continue
        val p = l.split('\t'); if (p.size < 6 || p[2].isEmpty()) continue
        qs.add(p[0] to p[1])
        gold[p[0]] = p[2] to (if (p[3].isEmpty()) emptyList() else p[3].split('|'))
    }
    val inbody = File(inbodyPath).readLines(Charsets.UTF_8).filter { it.isNotBlank() }
    val docs = ArrayList<D>(310000)
    for (l in File(docsPath).readLines(Charsets.UTF_8)) {
        if (l.isEmpty()) continue
        val p = l.split('\t'); if (p.size < 5) continue
        docs.add(D(p[0], p[1], p[2].toInt(), p[3], p[4]))
    }
    val byKey = HashMap<String, D>(400000)
    for (d in docs) byKey[d.bk + "#" + d.ord] = d
    val idx = SearchIndex.open(File(idxPath))

    val configs = listOf(
        TitleWeights(),
        TitleWeights(prefix = 8.0, additive = 3.0, exact = 20.0, ordered = 12.0, partial = 4.0),
        TitleWeights(prefix = 16.0, additive = 6.0, exact = 40.0, ordered = 24.0, partial = 8.0),
        TitleWeights(prefix = 32.0, additive = 12.0, exact = 80.0, ordered = 50.0, partial = 16.0)
    )
    for (w in configs) {
        var top1 = 0; var top3 = 0; var top10 = 0
        for ((qid, q) in qs) {
            val g = gold[qid] ?: run { println("MISSING_GOLD qid=$qid"); continue }
            val want = (listOf(g.first) + g.second).toSet()
            val hits = BookSearch.search(idx, q, limit = 60, w = w) { bk, ord -> byKey[bk + "#" + ord]?.body }
            val ids = hits.map { it.bookKey + "#" + it.ordinal }
            if (ids.firstOrNull() in want) top1++
            if (ids.take(3).any { it in want }) top3++
            if (ids.take(10).any { it in want }) top10++
        }
        var ibHits = 0; var ibBodyOnly = 0
        for (q in inbody) {
            val terms = BookSearch.terms(q)
            val hits = BookSearch.search(idx, q, limit = 10, w = w) { bk, ord -> byKey[bk + "#" + ord]?.body }
            ibHits += hits.size
            for (h in hits) {
                val d = byKey[h.bookKey + "#" + h.ordinal] ?: continue
                val tn = SearchNorm.norm(d.title)
                val bodyOnly = terms.isNotEmpty() && terms.none { tn.contains(it) } && terms.all { SearchNorm.norm(d.body).contains(it) }
                if (bodyOnly) ibBodyOnly++
            }
        }
        println("W $w | gold39 top1=$top1 top3=$top3 top10=$top10 | inbody10 hits=$ibHits bodyOnlyTop10=$ibBodyOnly")
    }
    idx.close()
}
