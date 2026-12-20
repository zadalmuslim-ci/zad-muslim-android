/* جميع الحقوق محفوظة — دار حمزة للنشر والتوزيع */
/* © زاد المسلم · 2026 */
package zadcore.search

import java.io.BufferedReader
import java.io.File
import java.io.InputStreamReader

/**
 * مشغّل القياس من سطر الأوامر — نفس [CorpusIndexer.measure] بالظبط، بس على ملفات.
 *
 * الاستخدام:
 * ```
 * ./gradlew :core:searchBench --args="book.txt another.txt"
 * cat book.txt | ./gradlew :core:searchBench --args="-"
 * ./gradlew :core:searchBench --args="--budget=128 book.txt"
 * ```
 * بيطبع سطر لكل ملف بسطر الإحصاءات، وفي الآخر سطر مجموع (فقرات، كلمات، حجم الفهرس،
 * و**حجم الفهرس لكل ١٠٠ ألف كلمة**). الأرقام مقيسة من التشغيل، مش تقديرات.
 */
fun main(args: Array<String>) {
    var budget = IndexBuilder.DEFAULT_BUDGET
    val files = ArrayList<String>()
    for (a in args) {
        when {
            a.startsWith("--budget=") -> {
                val mb = a.removePrefix("--budget=").toLongOrNull() ?: 0L
                if (mb > 0) budget = mb shl 20
            }
            a.isNotBlank() -> files.add(a)
        }
    }
    if (files.isEmpty()) {
        println("usage: searchBench [--budget=MB] <file>... | - (stdin)")
        return
    }
    var paras = 0L; var words = 0L; var bytes = 0L; var ms = 0L; var capped = false
    for (f in files) {
        val reader = if (f == "-") InputStreamReader(System.`in`, Charsets.UTF_8) else File(f).reader(Charsets.UTF_8)
        val s = CorpusIndexer.measure(if (reader is BufferedReader) reader else reader.buffered(), budget)
        println("$f  " + s.line())
        paras += s.paragraphs; words += s.words; bytes += s.indexBytes; ms += s.ms
        capped = capped || s.capped
    }
    val per = if (words == 0L) 0.0 else bytes * 100_000.0 / words
    println(
        "TOTAL paragraphs=$paras words=$words index_bytes=$bytes " +
            "bytes_per_100k_words=" + "%.0f".format(java.util.Locale.US, per) +
            " ms=$ms capped=$capped budget_mb=" + (budget shr 20)
    )
}
