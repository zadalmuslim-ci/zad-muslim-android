/* جميع الحقوق محفوظة — دار حمزة للنشر والتوزيع */
/* © زاد المسلم · 2026 */
package zpk

import java.io.File

/** Lists every entry at or above a size threshold with three cold-cache open times each.
 *  Used to see every entry that could approach the 100 ms random-access gate, not just the worst one.
 *  Usage: biglist <pack> [minBytes=1048576] */
fun main(a: Array<String>) {
    val pack = File(a[0])
    val min = a.getOrNull(1)?.toLong() ?: (1L shl 20)
    ZpkReader.open(pack, 1L).use { r ->
        val names = r.paths.sorted()
        val big = names.map { it to r.length(it) }.filter { it.second >= min }.sortedByDescending { it.second }
        Dbg.p("entries >= $min B: ${big.size} of ${names.size} (cache=1B, JVM)")
        for ((n, len) in big) {
            val t = (1..3).map { val t0 = System.nanoTime(); r.readAll(n); (System.nanoTime() - t0) / 1e6 }
            Dbg.p("%-46s %10d B  %s ms".format(n, len, t.joinToString("/") { "%.1f".format(it) }))
        }
    }
}
