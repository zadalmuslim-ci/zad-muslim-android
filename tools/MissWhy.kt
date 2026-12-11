import zadcore.*
import java.io.File

class D(val bk: String, val bn: String, val ord: Int, val title: String, val body: String)

fun main(a: Array<String>) {
    val docsPath = a[0]; val idxPath = a[1]; val goldPath = a[2]
    val docs = ArrayList<D>(310000)
    for (l in File(docsPath).readLines(Charsets.UTF_8)) {
        if (l.isEmpty()) continue
        val p = l.split('\t'); if (p.size < 5) continue
        docs.add(D(p[0], p[1], p[2].toInt(), p[3], p[4]))
    }
    val byKey = HashMap<String, D>(400000)
    for (d in docs) byKey[d.bk + "#" + d.ord] = d
    val idx = SearchIndex.open(File(idxPath))
    for (l in File(goldPath).readLines(Charsets.UTF_8)) {
        if (l.startsWith("#")) continue
        val p = l.split('\t'); if (p.size < 6 || p[2].isEmpty()) continue
        val qid = p[0]; val q = p[1]
        val want = setOf(p[2]) + (if (p[3].isEmpty()) emptyList() else p[3].split('|'))
        val hits = BookSearch.search(idx, q, limit = 60) { bk, ord -> byKey[bk + "#" + ord]?.body }
        val ids = hits.map { it.bookKey + "#" + it.ordinal }
        if (ids.take(3).any { it in want }) continue
        val terms = BookSearch.terms(q)
        val goldDoc = byKey[want.first()] ?: run { println("MISSING_DOC $qid"); continue }
        val tn = SearchNorm.norm(goldDoc.title)
        val allInTitle = terms.isNotEmpty() && terms.all { tn.contains(it) }
        val titleStartsName = terms.isNotEmpty() && tn.contains(terms.first())
        val rank = ids.indexOfFirst { it in want } + 1
        println("MISS qid=$qid rank=${if (rank == 0) ">60" else rank} allTermsInGoldTitle=$allInTitle firstTermInTitle=$titleStartsName terms=${terms.size} title=[${goldDoc.title.take(45)}]")
    }
    idx.close()
}
