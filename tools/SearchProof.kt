/* جميع الحقوق محفوظة — دار حمزة للنشر والتوزيع */
/* © زاد المسلم · 2026 */
import zadcore.BookSearch
import zadcore.LibSearch
import zadcore.Quran
import zadcore.SearchIndex
import zadcore.SearchNorm
import java.io.File

/**
 * دليل البحث المشحون: بيسأل الفهرس (oi_search.idx) و/أو نص القرآن (quran.js) وبيطبع الأرقام.
 *
 * الاستخدام:
 *   SearchProof --index oi_search.idx [--docs docs.tsv] --query-file q.txt
 *   SearchProof --quran app/src/main/assets/quran.js --query-file q.txt
 *
 * السؤال بيتقرأ من ملف UTF-8 (مش من الـargv) عشان الطرفية بتاكل الحروف العربية.
 * `--docs` اختياري: ملف docs.tsv بيستخدم للمقتطف بس، مش للترتيب.
 */
fun main(args: Array<String>) {
    var idxPath = ""
    var docsPath = ""
    var quranPath = ""
    var query = ""
    var limit = 2000
    var i = 0
    while (i < args.size) {
        when (args[i]) {
            "--index" -> { idxPath = args[i + 1]; i++ }
            "--docs" -> { docsPath = args[i + 1]; i++ }
            "--quran" -> { quranPath = args[i + 1]; i++ }
            "--query-file" -> { query = File(args[i + 1]).readLines(Charsets.UTF_8).first().trim(); i++ }
            "--limit" -> { limit = args[i + 1].toInt(); i++ }
        }
        i++
    }
    if (query.isEmpty()) {
        System.err.println("محتاج --query-file")
        kotlin.system.exitProcess(2)
    }
    println("QUERY [$query] norm=[${SearchNorm.norm(query)}]")

    if (idxPath.isNotEmpty()) {
        val byKey = HashMap<String, String>()
        if (docsPath.isNotEmpty()) {
            for (l in File(docsPath).readLines(Charsets.UTF_8)) {
                if (l.isEmpty()) continue
                val p = l.split('\t')
                if (p.size >= 5) byKey[p[0] + "#" + p[2]] = p[4]
            }
        }
        val idx = SearchIndex.open(File(idxPath))
        val t0 = System.nanoTime()
        val hits = BookSearch.search(idx, query, limit = limit) { bk, ord -> byKey[bk + "#" + ord] }
        val ms = (System.nanoTime() - t0) / 1_000_000
        println("INDEX ${File(idxPath).name} docs=${idx.docCount} terms=${idx.termCount} hits=${hits.size} ms=$ms")
        for (h in hits.take(3)) {
            println("  hit ${h.bookKey}#${h.ordinal} score=${"%.2f".format(h.score)} :: ${h.snippet.replace("\n", " ").take(140)}")
        }
        idx.close()
    }

    if (quranPath.isNotEmpty()) {
        val surahs = Quran.parse(File(quranPath).readText(Charsets.UTF_8))
        val plan = LibSearch.plan(query)
        if (plan == null) {
            println("QURAN plan=null (الاستعلام كله تشكيل/فراغات)")
        } else {
            var matched = 0
            val first = ArrayList<String>()
            for (s in surahs) for ((k, v) in s.verses.withIndex()) {
                if (LibSearch.match(SearchNorm.norm(v), plan)) {
                    matched++
                    if (first.size < 3) first.add("${s.name} ${k + 1} :: ${v.take(70)}")
                }
            }
            println("QURAN surahs=${surahs.size} ayahs=${surahs.sumOf { it.verses.size }} plan=${plan.terms} ayahsMatched=$matched")
            for (f in first) println("  $f")
        }
    }
}
