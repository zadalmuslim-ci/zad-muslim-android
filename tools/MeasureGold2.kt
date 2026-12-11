import zadcore.*
import java.io.File

class D(val bk: String, val bn: String, val ord: Int, val title: String, val body: String)

// كلمات السؤال اللي مش بتحمل دلالة بحث
val STOP = setOf("مين","عايز","اعرف","إيه","ايه","اللي","عندنا","عن","كلمني","حكايه","حكاية","في","من","هو","هي","دي","ده","ازاي","امتى","فيه","ذكره","ترجمته","سيره","سيرة","اخبار","أخبار","كلام","قال","ما","لا","لم","له","لها","به","بها","ثم","قد","كان","و","او","أو","اي","أي","كل","بعض","هذا","هذه","ذلك","التي","الذي","مولى","مولي","هل","اين","أين","متى","كم","ليه","ليه؟")

fun clean(q: String): String {
    val w = SearchNorm.norm(q).split(' ').filter { it.isNotEmpty() && it !in STOP }
    return if (w.isEmpty()) q else w.joinToString(" ")
}

fun main(a: Array<String>) {
    val docsPath = a[0]; val idxBody = a[1]; val goldPath = a[2]
    val gold = LinkedHashMap<String, Pair<String, Int>>()
    val qs = ArrayList<Pair<String, String>>()
    for (l in File(goldPath).readLines(Charsets.UTF_8)) {
        val p = l.split('\t'); if (p.size < 6) continue
        qs.add(p[0] to p[1]); if (p[2].isNotEmpty()) gold[p[0]] = p[2] to p[3].toInt()
    }
    val docs = ArrayList<D>(310000)
    for (l in File(docsPath).readLines(Charsets.UTF_8)) {
        if (l.isEmpty()) continue
        val p = l.split('\t'); if (p.size < 5) continue
        docs.add(D(p[0], p[1], p[2].toInt(), p[3], p[4]))
    }
    val byKey = HashMap<String, String>(400000)
    for (d in docs) byKey[d.bk + "#" + d.ord] = d.body
    val idx = SearchIndex.open(File(idxBody))
    for (mode in listOf("raw", "cleaned")) {
        var top1 = 0; var top3 = 0; var top10 = 0; var n = 0
        val times = ArrayList<Long>()
        for ((qid, q) in qs) {
            val g = gold[qid] ?: continue
            val want = g.first + "#" + g.second
            val t0 = System.nanoTime()
            val hits = BookSearch.search(idx, if (mode == "cleaned") clean(q) else q, limit = 60) { bk, ord -> byKey[bk + "#" + ord] }
            times.add((System.nanoTime() - t0) / 1_000_000)
            n++
            val ids = hits.map { it.bookKey + "#" + it.ordinal }
            if (ids.firstOrNull() == want) top1++
            if (ids.take(3).contains(want)) top3++
            if (ids.take(10).contains(want)) top10++
        }
        val st = times.sorted()
        println("ZSI1 $mode gold=$n top1=$top1 top3=$top3 top10=$top10 p50=${st[st.size / 2]}ms p95=${st[(st.size * 95) / 100]}ms")
    }
    idx.close()
}
