/* © زاد المسلم · 2026 */
package com.zadmuslim.app2

import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import java.io.File

/**
 * The content count the app itself reports. JVM (Robolectric), not a device.
 * Packs are the shipped ones: the corpus (zad_corpus.pack) plus fatawa_plain.pack and oi_new6.pack.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [33, 34])
class ContentCheckTest {
    private fun readers(): List<zpk.ZpkReader> {
        val specs = listOf(
            CorpusPath.pack() to null,
            TestPaths.asset("fatawa_plain.pack") to "fatawa_plain",
            TestPaths.asset("oi_new6.pack") to "oi_new6")
        return specs.mapNotNull { (f, id) ->
            if (!f.isFile) throw AssertionError("pack missing: ${f.path}") else (if (id == null) zpk.ZpkReader.open(f) else TestPacks.open(f, id)).also { r ->
                val m = File(f.path.replace(".pack", ".manifest")); if (m.isFile) r.setManifest(zpk.ZpkReader.parseManifest(m.readText(Charsets.US_ASCII)))
            }
        }
    }

    @Test fun everyContentFileIsReachable() {
        val rs = readers(); org.junit.Assert.assertEquals("all three must open (corpus, fatawa_plain, oi_new6)", 3, rs.size) // design: behavior
        BookPack.corpusReader = rs[0]; BookPack.fatawaReader = rs[1]; BookPack.newReader = rs[2]
        try {
            val ctx = RuntimeEnvironment.getApplication()
            val r = ContentCheck.count(ctx)
            println("CONTENT_COUNT ok=${r.ok} total=${r.total} inApk=${r.inApk} inCorpus=${r.inCorpus} missing=${r.missing.size} sample=${r.missing.take(5)}")
            assertEquals(emptyList<String>(), r.missing)
            assertEquals(r.total, r.ok)
        } finally { BookPack.corpusReader = null; BookPack.fatawaReader = null; BookPack.newReader = null; rs.forEach { it.close() } }
    }

    /** The device layout: the three packs extracted from the APK assets by the app's own Packs.init, plus the corpus file. */
    @Test fun countWithTheShippedLayout() {
        val corpus = CorpusPath.pack(); org.junit.Assert.assertTrue("input missing: ${corpus.path}", corpus.isFile)
        val ctx = RuntimeEnvironment.getApplication()
        Packs.init(ctx)
        org.junit.Assert.assertTrue("bundled packs did not open: KeyRing.state=${KeyRing.state}", Packs.ready)
        val dst = Packs.corpusFile(ctx)
        if (!dst.isFile) {
            try { java.nio.file.Files.createSymbolicLink(dst.toPath(), corpus.toPath()) } catch (e: Exception) { corpus.copyTo(dst, overwrite = true) }
        }
        org.junit.Assert.assertTrue("corpus did not open: KeyRing.state=${KeyRing.state}", Packs.openCorpus(ctx))
        val r = ContentCheck.count(ctx)
        println("CONTENT_LAYOUT ok=${r.ok} total=${r.total} inApk=${r.inApk} inCorpus=${r.inCorpus} missing=${r.missing.size}")
        assertEquals(emptyList<String>(), r.missing)
        assertEquals(r.total, r.ok)
        // The shipped layout changed: every content file now lives in the APK's packs, the corpus carries only oi_lz.
        assertEquals("every manifest entry must resolve from the APK packs", r.total, r.inApk)
        assertEquals("nothing in the manifest should need the corpus", 0, r.inCorpus) // design: behavior
        assertEquals("manifest size", ContentCheck.manifest(ctx).size, r.total)
    }

    @Test fun shaSpotCheckOnEverySourceKind() {
        val rs = readers(); org.junit.Assert.assertEquals("all three must open (corpus, fatawa_plain, oi_new6)", 3, rs.size) // design: behavior
        BookPack.corpusReader = rs[0]; BookPack.fatawaReader = rs[1]; BookPack.newReader = rs[2]
        try {
            val ctx = RuntimeEnvironment.getApplication()
            val m = ContentCheck.manifest(ctx)
            val sample = listOf(m.first(), m[m.size / 3], m[m.size / 2], m[m.size * 2 / 3], m.last())
            var ok = 0
            for ((want, p) in sample) {
                val b = ContentCheck.bytesForTest(ctx, p)
                val got = b?.let { java.security.MessageDigest.getInstance("SHA-256").digest(it).joinToString("") { x -> "%02x".format(x) } }
                if (got == want) ok++
                // One line per sample: which path, from where, and the two hashes. A mismatch is a named defect, never a number.
                println("CONTENT_SHA_ROW ok=${got == want} where=${ContentCheck.where(ctx, p)} path=$p bytes=${b?.size ?: -1} want=$want got=$got")
            }
            println("CONTENT_SHA_SPOT ok=$ok of ${sample.size}")
            assertEquals(sample.size, ok)
        } finally { BookPack.corpusReader = null; BookPack.fatawaReader = null; BookPack.newReader = null; rs.forEach { it.close() } }
    }
}
