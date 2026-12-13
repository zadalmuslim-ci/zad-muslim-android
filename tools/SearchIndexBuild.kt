/* © زاد المسلم · 2026 */
import zadcore.DocText
import zadcore.SearchIndex
import java.io.File

/**
 * باني فهرس البحث المشحون — بيتنادى من `tools/search_index_build.py`، ومش بيتشحن في التطبيق.
 *
 * المدخل `docs.tsv`: `bookKey · bookName · ordinal · title · body` (مخرج نفس السكربت).
 * المخرج: ملف ZSI1 اللي `SearchIndex.open` بيقراه.
 *
 * `--text` بيحدد إيه اللي بيتفهرس:
 *   `title` (الافتراضي، وهو اللي الفهرس المشحون اتبنى بيه) — العنوان بس. عمود العنوان في ١٢ كتاب من ١٣
 *           هو بداية فقرة مقطوعة عند ~٦٨ حرف، ومع كده هو اللي بيحمل الاسم اللي المستخدم بيسأل عنه؛
 *           النص الكامل بيتقرأ من الباك وقت العرض. فهرسة النصوص كلها بتضخّم الملف ٣٣.٤ ميجا مقابل ١٤.٣.
 *   `body`  — النص الكامل بس، من غير عنوان.
 *   `both`  — الاتنين.
 */
fun main(args: Array<String>) {
    var docs = ""
    var out = ""
    var tmp = ""
    var text = "title"
    var storeTitle = true
    var titleCap = 0
    var i = 0
    while (i < args.size) {
        when (args[i]) {
            "--docs" -> { docs = args[i + 1]; i++ }
            "--out" -> { out = args[i + 1]; i++ }
            "--tmp" -> { tmp = args[i + 1]; i++ }
            "--text" -> { text = args[i + 1]; i++ }
            "--store-title" -> { storeTitle = args[i + 1].equals("true", true); i++ }
            "--title-cap" -> { titleCap = args[i + 1].toInt(); i++ }
        }
        i++
    }
    if (docs.isEmpty() || out.isEmpty()) {
        System.err.println("usage: SearchIndexBuild --docs docs.tsv --out index.bin [--tmp DIR] [--text title|body|both]")
        kotlin.system.exitProcess(2)
    }
    if (text !in setOf("title", "body", "both")) {
        System.err.println("--text لازم تكون title أو body أو both")
        kotlin.system.exitProcess(2)
    }
    val outFile = File(out)
    val tmpDir = File(if (tmp.isEmpty()) File(outFile.absoluteFile.parentFile, "idx_tmp").path else tmp)

    // `--title-cap`: the shipped index keeps only the first 40 characters of the title. Titles in the
    // tarajim books are the name the user asks about, so they must be indexed and stored; the tail is a
    // death-date/grade trailer that only adds terms. 0 keeps the whole title.
    fun cut(t: String): String = if (titleCap > 0 && t.length > titleCap) t.substring(0, titleCap) else t

    val st = File(docs).useLines(Charsets.UTF_8) { lines ->
        val it = lines
            .filter { it.isNotEmpty() }
            .map { l ->
                val p = l.split('\t', limit = 5)
                val title = p.getOrElse(3) { "" }
                val body = p.getOrElse(4) { "" }
                when (text) {
                    "title" -> DocText(p[0], p[1], p[2].toInt(), cut(title), cut(title))
                    "body" -> DocText(p[0], p[1], p[2].toInt(), "", body)
                    else -> DocText(p[0], p[1], p[2].toInt(), cut(title), body)
                }
            }.iterator()

        SearchIndex.build(it, outFile, tmpDir, buckets = 32, sparseStep = 32, minDf = 1, storeTitle = storeTitle)
    }
    println("BUILD docs=${st.docs} terms=${st.terms} pairs=${st.pairs} bytes=${st.bytes} ms=${st.buildMs} text=$text storeTitle=$storeTitle titleCap=$titleCap")
}
