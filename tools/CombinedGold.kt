/* قياس المسار المدمج: فهرس العناوين (ZSI1) + البديل (SearchEngine على فهرس المتن) — زي CorpusSearchIndex.search */
import zadcore.*
import java.io.File

fun main(args: Array<String>) {
    val zsiPath = args[0]; val fullPath = args[1]; val pairsPath = args[2]; val goldPath = args[3]
    val limit = if (args.size > 4) args[4].toInt() else 10
    val thin = if (args.size > 5) args[5].toInt() else 3
    if (args.size > 6) zadcore.BookSearch.BOOK_NAME_BOOST = args[6].toDouble()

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
    val zsi = SearchIndex.open(File(zsiPath))
    val full = SearchIndex.open(File(fullPath))
    println("ZSI docs=" + zsi.docCount + " terms=" + zsi.termCount + " | FULL docs=" + full.docCount + " terms=" + full.termCount)

    var n = 0; var t1 = 0; var t3 = 0; var t10 = 0; var fbCount = 0
    val times = ArrayList<Long>()
    for (l in File(goldPath).readLines(Charsets.UTF_8)) {
        if (l.isBlank() || l.startsWith("#")) continue
        val a = l.split('\t'); if (a.size < 3) continue
        if (a[0].trim().lowercase() == "question") continue
        val q = a[0].trim()
        var book = a[1].trim(); var sec = a[2].trim()
        val ci = sec.indexOf(':')
        if (ci >= 0) { val b2 = sec.substring(0, ci).trim(); if (book.isEmpty()) book = b2; sec = sec.substring(ci + 1).trim() }
        n++
        val t0 = System.nanoTime()
        val rows = try { LibFastRows.rows(zsi, q, limit, resolve) } catch (e: Throwable) { emptyList<LibFastRows.Row>() }
        val fb = if (rows.size < thin) BookSearch.search(full, q, limit, textOf = null) else emptyList()
        val ms = (System.nanoTime() - t0) / 1_000_000
        times.add(ms)
        if (fb.isNotEmpty() || rows.size < thin) fbCount++
        val ids = ArrayList<String>()
        for (r in rows) ids.add(r.bookKey + "#" + r.ordinal)
        for (h in fb) { val id = h.bookKey + "#" + h.ordinal; if (id !in ids) ids.add(id) }
        val target = book + "#" + sec
        if (ids.isNotEmpty() && ids[0] == target) t1++
        if (target in ids.take(3)) t3++
        if (target in ids.take(10)) t10++
        println("Q\t" + n + "\t" + ms + "\t" + (if (rows.size < thin) "index+scan" else "index") + "\t" + ids.take(10).joinToString(","))
    }
    val s = times.sorted()
    val p50 = if (s.isEmpty()) 0L else s[s.size / 2]
    val p95 = if (s.isEmpty()) 0L else s[minOf(s.size - 1, (s.size * 95) / 100)]
    println("COMBINED n=" + n + " top1=" + t1 + " top3=" + t3 + " top10=" + t10 +
        " p50=" + p50 + "ms p95=" + p95 + "ms fallback=" + fbCount + "/" + n + " max=" + (s.lastOrNull() ?: 0L) + "ms")
    zsi.close(); full.close()
}
