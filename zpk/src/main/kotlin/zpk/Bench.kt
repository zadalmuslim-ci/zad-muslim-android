/* جميع الحقوق محفوظة — دار حمزة للنشر والتوزيع */
/* © زاد المسلم · 2026 */
package zpk

import java.io.File
import java.util.Random

/**
 * K1 random-access gate probe (JVM only, not a device measurement).
 *
 * Opens random entries from a ZPK pack with a near-zero chunk cache, so every read
 * decodes only that entry's own chunks from disk. Prints per-file open times plus
 * median / p95 / max. Gate: <= 100 ms per random open (final number: item 39, device).
 *
 * Usage: bench <pack> [samples=40] [cacheBytes=1]
 */
fun main(a: Array<String>) {
    require(a.isNotEmpty()) { "usage: bench <pack> [samples] [cacheBytes]" }
    val pack = File(a[0])
    require(pack.isFile) { "no such pack: $pack" }
    val samples = a.getOrNull(1)?.toInt() ?: 40
    val cache = a.getOrNull(2)?.toLong() ?: 1L
    val rounds = a.getOrNull(3)?.toInt() ?: 3
    ZpkReader.open(pack, cache).use { r ->
        val names = r.paths.sorted()
        val sizes = names.associateWith { r.length(it) }
        val rnd = Random(20261205L)
        val biggest = names.maxByOrNull { sizes[it] ?: 0L } ?: names.firstOrNull() ?: return@use
        val pick = (0 until samples).map { names[rnd.nextInt(names.size)] } + biggest
        val all = ArrayList<Double>(pick.size * rounds)
        for (round in 1..rounds) {
            val ms = ArrayList<Double>(pick.size)
            for (n in pick) {
                val t = System.nanoTime()
                r.readAll(n)
                ms.add((System.nanoTime() - t) / 1e6)
            }
            val s = ms.sorted()
            fun q(p: Double) = s[((s.size - 1) * p).toInt()]
            all.addAll(ms)
            val over = ms.count { it > 100.0 }
            Dbg.p("round=$round files=${s.size} median=%.2f p95=%.2f max=%.2f over100ms=%d".format(q(0.5), q(0.95), s.last(), over))
        }
        val s = all.sorted()
        fun q(p: Double) = s[((s.size - 1) * p).toInt()]
        val over = all.count { it > 100.0 }
        Dbg.p(
            "BENCH pack=${pack.name} entries=${names.size} opens=${s.size} rounds=$rounds cache=${cache}B " +
                "median=%.2f p95=%.2f p99=%.2f max=%.2f over100ms=%d (%.1f%%) biggest=${biggest} (JVM)".format(
                    q(0.5), q(0.95), q(0.99), s.last(), over, 100.0 * over / s.size
                )
        )
    }
}
