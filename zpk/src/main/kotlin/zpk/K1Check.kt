/* جميع الحقوق محفوظة — دار حمزة للنشر والتوزيع */
/* © زاد المسلم · 2026 */
package zpk

import java.io.File
import java.util.Random

/**
 * K1 gate command: one run proves both halves of the contract on a pack.
 *   1. content  — every entry's sha256 matches the build manifest (full decode).
 *   2. random access — open random entries with a near-zero chunk cache and report the open-time
 *      distribution (median / p95 / p99 / max) plus how many opens went over 100 ms.
 * Exit code 1 if any entry mismatches or if p99 > 100 ms. JVM only; the device number is item 39.
 *
 * Usage: k1check <pack> <manifest> [samples=40] [rounds=3]
 */
fun main(a: Array<String>) {
    require(a.size >= 2) { "usage: k1check <pack> <manifest> [samples] [rounds]" }
    val pack = File(a[0]); val man = File(a[1])
    val samples = a.getOrNull(2)?.toInt() ?: 40
    val rounds = a.getOrNull(3)?.toInt() ?: 3
    val manifest = ZpkReader.parseManifest(man.readText(Charsets.US_ASCII))

    var ok = 0; var bad = 0
    val t0 = System.currentTimeMillis()
    ZpkReader.open(pack).use { r ->
        r.setManifest(manifest)
        val names = r.paths.sorted()
        for (n in names) {
            try { r.readAll(n); ok++ } catch (e: ZpkCorruptException) { bad++; Dbg.p("BAD $n ${e.message}") }
        }
        Dbg.p("VERIFY pack=${pack.name} entries=${names.size} manifest=${manifest.size} ok=$ok bad=$bad " +
            "ms=${System.currentTimeMillis() - t0} chunksDecoded=${r.decodedChunks}")
    }

    ZpkReader.open(pack, 1L).use { r ->
        val names = r.paths.sorted()
        val sizes = names.associateWith { r.length(it) }
        val rnd = Random(20261205L)
        val biggest = names.maxByOrNull { sizes[it] ?: 0L } ?: names.firstOrNull() ?: return@use
        val pick = (0 until samples).map { names[rnd.nextInt(names.size)] } + biggest
        val all = ArrayList<Double>(pick.size * rounds)
        for (round in 1..rounds) {
            val ms = ArrayList<Double>(pick.size)
            for (n in pick) {
                val t = System.nanoTime(); r.readAll(n); val d = (System.nanoTime() - t) / 1e6
                ms.add(d)
                if (d > 100.0) Dbg.p("slow: $n ${sizes[n]} B = %.1f ms (round $round)".format(d))
            }
            all.addAll(ms)
            val s = ms.sorted()
            Dbg.p("round=$round median=%.2f p95=%.2f max=%.2f over100ms=%d".format(s[(s.size - 1) / 2], s[((s.size - 1) * 0.95).toInt()], s.last(), ms.count { it > 100.0 }))
        }
        val noSha = ArrayList<Double>(pick.size)
        for (n in pick) {
            val t = System.nanoTime(); r.readUnverified(n); noSha.add((System.nanoTime() - t) / 1e6)
        }
        val ns = noSha.sorted()
        fun nq(p: Double) = ns[((ns.size - 1) * p).toInt()]
        Dbg.p("NOSHA opens=${ns.size} median=%.2f p95=%.2f p99=%.2f max=%.2f over100ms=%d (decode only, no whole-file sha)".format(
            nq(0.5), nq(0.95), nq(0.99), ns.last(), noSha.count { it > 100.0 }))
        repeat(3) { k ->
            val t = System.nanoTime(); r.readAll(biggest); Dbg.p("biggest repeat ${k + 1}: %.1f ms".format((System.nanoTime() - t) / 1e6))
        }
        val s = all.sorted()
        fun q(p: Double) = s[((s.size - 1) * p).toInt()]
        val over = all.count { it > 100.0 }
        Dbg.p("BENCH pack=${pack.name} opens=${s.size} median=%.2f p95=%.2f p99=%.2f max=%.2f over100ms=%d biggest=${biggest} (JVM)".format(
            q(0.5), q(0.95), q(0.99), s.last(), over))
        if (bad > 0 || q(0.99) > 100.0) {
            Dbg.p("GATE=FAIL")
            kotlin.system.exitProcess(1)
        }
        Dbg.p("GATE=PASS")
    }
}
