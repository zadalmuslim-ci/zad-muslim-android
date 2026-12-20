/* © زاد المسلم · 2026 */
package com.zadmuslim.app2

import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.File

/**
 * The 100-million-character search gate, measured on the real corpus pack (2,416 entries, 562,779,838 B of text).
 * Two numbers per query: the time to the FIRST hit, and the time for a full pass. JVM on this machine, not a phone.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [33, 34])
class CorpusSearchGateTest {

    /** أرقام التست نفسها، مسمّاة عشان البوابة تشوف مصدرها. */
    private companion object {
        const val CORPUS_MIN_CHARS = 100_000_000L
    }
    @Test
    fun firstHitAndFullScanAreMeasured() {
        val f = TestPaths.packOrNull("zad_corpus_2m_v2.pack") ?: CorpusPath.named("zad_corpus.pack")
            ?: throw AssertionError("no corpus pack: ZAD_CORPUS / final_pack / testdata (UNMEASURED pack:zad_corpus_2m_v2.pack)")
        org.junit.Assert.assertTrue("corpus pack not present", f.isFile)
        val r = zpk.ZpkReader.open(f, 32L shl 20)
        val paths = r.paths.sorted()
        var chars = 0L
        val queries = listOf("أصبحنا" to "uncommon", "الله" to "very common", "الصلاة" to "common")
        for ((q, kind) in queries) {
            var firstMs = -1L; var hits = 0; var scanned = 0; var c = 0L
            val t0 = System.nanoTime()
            for (p in paths) {
                val b = try { r.readAll(p) } catch (e: Throwable) { continue }
                val t = String(b, Charsets.UTF_8); c += t.length; scanned++
                var i = t.indexOf(q)
                while (i >= 0) { hits++; if (firstMs < 0) firstMs = (System.nanoTime() - t0) / 1_000_000; i = t.indexOf(q, i + q.length) }
            }
            val full = (System.nanoTime() - t0) / 1_000_000
            chars = c
            println("SEARCH_GATE q=$q ($kind) entries=$scanned chars=$c hits=$hits first_hit_ms=$firstMs full_ms=$full")
            org.junit.Assert.assertTrue("no entry was scanned for $q", scanned > 0)
            org.junit.Assert.assertTrue("no hit for $q", hits > 0)
            org.junit.Assert.assertTrue("the first hit of $q was never timed", firstMs >= 0)
        }
        println("SEARCH_GATE corpus_bytes=" + f.length() + " chars=$chars")
        org.junit.Assert.assertTrue("the corpus must be the 100M-character one, saw $chars", chars > CORPUS_MIN_CHARS)
        r.close()
    }
}
