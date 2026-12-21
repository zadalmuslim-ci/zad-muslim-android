/* © زاد المسلم · 2026 */
import zadcore.AnswerEngine
import zadcore.LibSearch
import zadcore.SearchIndex
import java.io.File
import java.io.RandomAccessFile

/**
 * هارنس قياس محرك الجواب على الكوربوس الحقيقي — بيمر من [AnswerEngine] نفسه اللي الشاشة بتنادي عليه.
 *
 * المخرج: سطر لكل سؤال `Q <n> <status> <ms> <why> <book#section>`، وفي الآخر `RESULT ...`.
 * الأقسام بتتقرأ من `docs.tsv` بالـoffset (زي ما التطبيق بيقرأ من الحزمة)، مش من الذاكرة.
 */
fun main(a: Array<String>) {
    var idxPath = ""; var gold = ""; var offsPath = ""; var docsPath = ""; var catsPath = ""
    var i = 0
    while (i < a.size) {
        when (a[i]) {
            "--index" -> { idxPath = a[++i] }
            "--gold" -> { gold = a[++i] }
            "--offsets" -> { offsPath = a[++i] }
            "--docs" -> { docsPath = a[++i] }
            "--cats" -> { catsPath = a[++i] }
        }
        i++
    }
    val idx = SearchIndex.open(File(idxPath))
    val offs = HashMap<String, LongArray>()
    for (l in File(offsPath).readLines(Charsets.UTF_8)) {
        val p = l.split('\t'); if (p.size < 4) continue
        offs[p[0] + "#" + p[1]] = longArrayOf(p[2].toLong(), p[3].toLong())
    }
    val cats = HashMap<String, String>()
    if (catsPath.isNotEmpty()) for (l in File(catsPath).readLines(Charsets.UTF_8)) {
        val p = l.split('\t'); if (p.size >= 2) cats[p[0]] = p[1]
    }
    val raf = RandomAccessFile(docsPath, "r")
    val resolve: (String, Int) -> LibSearch.Doc? = { bk, ord ->
        val o = offs[bk + "#" + ord]
        if (o == null) null else {
            val buf = ByteArray(o[1].toInt())
            raf.seek(o[0]); raf.readFully(buf)
            val s = String(buf, Charsets.UTF_8)
            val p = s.split('\t', limit = 5)
            LibSearch.Doc(bk, if (p.size > 3) p[3] else "", listOf(if (p.size > 4) p[4] else ""))
        }
    }
    var n = 0; var ans = 0; var noText = 0; var ansChars = 0L; var fullChars = 0L
    val times = ArrayList<Long>()
    for (l in File(gold).readLines(Charsets.UTF_8)) {
        if (l.isBlank() || l.startsWith("#")) continue
        val p = l.split('\t'); if (p.size < 2) continue
        val q = p[0].trim()
        n++
        val t0 = System.nanoTime()
        val r = AnswerEngine.ask(idx, q, resolve, { k -> cats[k] })
        val ms = (System.nanoTime() - t0) / 1_000_000
        times.add(ms)
        if (r.status == AnswerEngine.Status.ANSWER) { ans++; ansChars += r.passage.length; fullChars += r.fullText.length } else noText++
        println("Q\t" + n + "\t" + r.status + "\t" + ms + "\t" + r.why + "\t" + r.bookKey + "#" + r.ordinal +
            "\t" + r.sourceLine + "\t" + r.passage.length + "\t" + r.fullText.length + "\t" + (if (r.truncated) 1 else 0))
    }
    times.sort()
    println("RESULT n=" + n + " answer=" + ans + " no-text=" + noText +
        " p50=" + times[times.size / 2] + " max=" + times.last() +
        " answerChars=" + ansChars + " fullChars=" + fullChars)
}
