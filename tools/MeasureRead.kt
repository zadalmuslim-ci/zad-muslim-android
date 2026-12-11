import zadcore.*
import java.io.File

class D(val bk: String, val bn: String, val ord: Int, val title: String, val body: String)

fun main(a: Array<String>) {
    val docsPath = a[0]; val idxPath = a[1]; val goldPath = a[2]
    val gold = LinkedHashMap<String, Triple<String, List<String>, String>>()
    val qs = ArrayList<Pair<String, String>>()
    for (l in File(goldPath).readLines(Charsets.UTF_8)) {
        if (l.startsWith("#")) continue
        val p = l.split('\t'); if (p.size < 6) continue
        if (p[2].isEmpty()) continue
        qs.add(p[0] to p[1])
        val alts = if (p[3].isEmpty()) emptyList() else p[3].split('|')
        gold[p[0]] = Triple(p[2], alts, p[4])
    }
    val docs = ArrayList<D>(310000)
    for (l in File(docsPath).readLines(Charsets.UTF_8)) {
        if (l.isEmpty()) continue
        val p = l.split('\t'); if (p.size < 5) continue
        docs.add(D(p[0], p[1], p[2].toInt(), p[3], p[4]))
    }
    val byKey = HashMap<String, String>(400000)
    for (d in docs) byKey[d.bk + "#" + d.ord] = d.body
    val idx = SearchIndex.open(File(idxPath))
    var top1 = 0; var top3 = 0; var top10 = 0
    val times = ArrayList<Long>()
    for ((qid, q) in qs) {
        val g = gold[qid] ?: run { println("MISSING_GOLD qid=$qid"); continue }
        val want = (listOf(g.first) + g.second).toSet()
        val t0 = System.nanoTime()
        val hits = BookSearch.search(idx, q, limit = 60) { bk, ord -> byKey[bk + "#" + ord] }
        times.add((System.nanoTime() - t0) / 1_000_000)
        val ids = hits.map { it.bookKey + "#" + it.ordinal }
        if (ids.firstOrNull() in want) top1++
        if (ids.take(3).any { it in want }) top3++
        if (ids.take(10).any { it in want }) top10++
    }
    val st = times.sorted()
    println("${File(idxPath).name} n=${qs.size} top1=$top1 top3=$top3 top10=$top10 p50=${st[st.size / 2]}ms")
    idx.close()
}
