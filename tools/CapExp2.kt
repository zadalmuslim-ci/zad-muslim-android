/* مقارنة ترتيب: بلا / سقف ٢ لكل كتاب في التوب-١٠ و١ في التوب-٣ / قسمة الدرجة على لوغاريتم حجم الكتاب */
import zadcore.*
import java.io.File
import kotlin.math.ln

fun main(args: Array<String>) {
    val zsiPath = args[0]; val pairsPath = args[1]; val goldPath = args[2]
    val pool = if (args.size > 3) args[3].toInt() else 60
    val watch = setOf(6, 14, 17, 18, 19, 33, 42)
    val pairs = HashMap<String, ArrayList<Pair<String, String>>>()
    for (l in File(pairsPath).readLines(Charsets.UTF_8)) {
        if (l.isEmpty()) continue
        val a = l.split('\t'); if (a.size < 4) continue
        pairs.getOrPut(a[0]) { ArrayList() }.add(Pair(a[2], a[3]))
    }
    val size = HashMap<String, Int>()
    for ((k, v) in pairs) size[k] = v.size
    val resolve: (String, Int) -> LibSearch.Doc? = { bk, ord ->
        val ps = pairs[bk]
        if (ps == null) null else {
            val lines = ZsiDocs.pick(bk, ord, ps)
            if (lines == null) null else LibSearch.Doc(bk, lines.firstOrNull() ?: "", lines)
        }
    }
    val idx = SearchIndex.open(File(zsiPath))
    val gold = ArrayList<Triple<String, String, String>>()
    for (l in File(goldPath).readLines(Charsets.UTF_8)) {
        if (l.isBlank() || l.startsWith("#")) continue
        val a = l.split('\t'); if (a.size < 3) continue
        gold.add(Triple(a[0].trim(), a[1].trim(), a[2].trim()))
    }
    val base3 = HashMap<Int, Boolean>()
    val names = arrayOf("A-بلا", "B-سقف٢/١", "C-÷لوغ")
    for (v in 0..2) {
        var t1 = 0; var t3 = 0; var t10 = 0
        val pos = HashMap<Int, Int>()
        val gains = ArrayList<String>(); val losses = ArrayList<String>()
        val times = ArrayList<Long>()
        for ((i, g) in gold.withIndex()) {
            val qid = i + 1
            val t0 = System.nanoTime()
            val rows = LibFastRows.rows(idx, qid.let { g.first }, pool, resolve)
            val el = (System.nanoTime() - t0) / 1_000_000
            val ids = ArrayList<String>()
            if (v == 0) {
                for (r in rows) { ids.add(r.bookKey + "#" + r.ordinal); if (ids.size >= 10) break }
            } else if (v == 1) {
                val per = HashMap<String, Int>()
                for (r in rows) {
                    val c = per[r.bookKey] ?: 0
                    val capNow = if (ids.size < 3) 1 else 2
                    if (c >= capNow) continue
                    per[r.bookKey] = c + 1
                    ids.add(r.bookKey + "#" + r.ordinal)
                    if (ids.size >= 10) break
                }
            } else {
                val sorted = rows.sortedByDescending { it.score / ln((size[it.bookKey] ?: 1).toDouble() + 2.0) }
                for (r in sorted) { ids.add(r.bookKey + "#" + r.ordinal); if (ids.size >= 10) break }
            }
            val target = g.second + "#" + g.third
            if (ids.isNotEmpty() && ids[0] == target) t1++
            if (target in ids.take(3)) t3++
            if (target in ids) t10++
            times.add(el)
            if (qid in watch) pos[qid] = ids.indexOf(target) + 1
            if (v == 0) base3[qid] = target in ids.take(3)
            else {
                val now = target in ids.take(3)
                if (now && base3[qid] == false) gains.add("q" + qid)
                if (!now && base3[qid] == true) losses.add("q" + qid)
            }
        }
        val detail = watch.sorted().joinToString(" ") { "q" + it + "=" + (pos[it] ?: 0) } + " | GAIN " + gains.joinToString(",") + " LOSS " + losses.joinToString(",")
        val ss = times.sorted()
        println("p50=" + ss[ss.size / 2] + "ms p95=" + ss[minOf(ss.size - 1, (ss.size * 95) / 100)] + "ms max=" + ss.last() + "ms " + names[v] + " top1=" + t1 + "/" + gold.size + " top3=" + t3 + " top10=" + t10 + " | " + detail)
    }
    idx.close()
}
