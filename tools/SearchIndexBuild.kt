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
    var i = 0
    while (i < args.size) {
        when (args[i]) {
            "--docs" -> { docs = args[i + 1]; i++ }
            "--out" -> { out = args[i + 1]; i++ }
            "--tmp" -> { tmp = args[i + 1]; i++ }
            "--text" -> { text = args[i + 1]; i++ }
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

    val it = File(docs).readLines(Charsets.UTF_8).asSequence()
        .filter { it.isNotEmpty() }
        .map { l ->
            val p = l.split('\t')
            val title = p.getOrElse(3) { "" }
            val body = p.getOrElse(4) { "" }
            when (text) {
                "title" -> DocText(p[0], p[1], p[2].toInt(), title, title)
                "body" -> DocText(p[0], p[1], p[2].toInt(), "", body)
                else -> DocText(p[0], p[1], p[2].toInt(), title, body)
            }
        }.iterator()

    val st = SearchIndex.build(it, outFile, tmpDir, buckets = 32, sparseStep = 32, minDf = 1, storeTitle = false)
    println("BUILD docs=${st.docs} terms=${st.terms} pairs=${st.pairs} bytes=${st.bytes} ms=${st.buildMs} text=$text")
}
