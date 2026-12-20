/* جميع الحقوق محفوظة — دار حمزة للنشر والتوزيع */
/* © زاد المسلم · 2026 */
package com.zadmuslim.app2

import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import java.io.File
import java.security.MessageDigest

/**
 * Content reachability proof (proof contract item 3 / M1-4 correction).
 * The 2416 files carried by the main pack are proven by ArchiveFingerprintFullTest (every entry decoded, sha vs manifest).
 * Here every content file the main pack does NOT carry (the 398) is actually read through the loaders the app has
 * (root assets, assets/vol, the extra packs) and sha256-compared with the corrected reference tree.
 * Prints CONTENT_NONPACK_OK=n OF=398 BAD=k MISSING=[...]. Robolectric, JVM only, not a device.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [33, 34])
class AllContentReachableTest {
    private fun sha(b: ByteArray): String = MessageDigest.getInstance("SHA-256").digest(b).joinToString("") { "%02x".format(it) }

    @Test fun everyContentFileOutsideTheMainPackIsReadableFromTheApp() {
        val tree = File(TestPaths.ref("app_patched").path); val csv = File(TestPaths.ref("m1_file_decisions_20261204.csv").path)
        org.junit.Assert.assertTrue("input missing: ${tree.path}", tree.isDirectory); org.junit.Assert.assertTrue("input missing: ${csv.path}", csv.isFile)
        val use = csv.readLines().drop(1).map { it.substringBefore(',') to it.split(',')[1] }.filter { it.second.startsWith("يُستغل") }.map { it.first }
        val ctx = RuntimeEnvironment.getApplication()
        // The packs that actually ship inside the APK. gap252.pack and zadlib_vol2.pack are gone: their books are
        // served from the OpenITI library, so an absent pack is reported, not turned into a failed proof.
        val shippedPacks = listOf("fatawa_plain.pack", "oi_new6.pack")
        val packNames = HashSet<String>()
        val gaps = ArrayList<zpk.ZpkReader>()
        val absentPacks = ArrayList<String>()
        for (name in shippedPacks) {
            val f = TestPaths.asset(name)
            if (!f.isFile) { absentPacks.add(name); continue }
            val r = TestPacks.open(f, name.removeSuffix(".pack"))
            val m = File(f.path.replace(".pack", ".manifest"))
            if (m.isFile) r.setManifest(zpk.ZpkReader.parseManifest(m.readText(Charsets.US_ASCII)))
            r.paths.forEach { packNames.add(it) }
            gaps.add(r)
        }
        // asset() throws when a file is absent, so the old guard could never be false: it either ran or the class died.
        // The corpus pack lives under the reference root, not in assets, so ask the resolver that allows absence.
        if (TestPaths.refOrNull("zad_corpus.pack") != null) {
            CorpusPath.manifest().readLines().forEach { l -> val p = l.split(' '); if (p.size == 2) packNames.add(p[1]) }
        }
        val nonPack = use.filter { it !in packNames }
        var ok = 0; val bad = ArrayList<String>(); val missing = ArrayList<String>()
        for (p in nonPack) {
            val ref = File(tree, p); if (!ref.isFile) { missing.add(p); continue }
            val want = sha(ref.readBytes())
            val candidates = ArrayList<ByteArray?>()
            candidates.add(Guard.safe("a1", null as ByteArray?) { ctx.assets.open(p).use { it.readBytes() } })
            candidates.add(Guard.safe("a2", null as ByteArray?) { ctx.assets.open("vol/$p").use { it.readBytes() } })
            if (p.startsWith("data/")) candidates.add(Guard.safe("a3", null as ByteArray?) { ctx.assets.open(p.substring(5)).use { it.readBytes() } })
            for (r in gaps) candidates.add(Guard.safe("pk", null as ByteArray?) { r.readAll(p) })
            val hit = candidates.firstOrNull { it != null && sha(it) == want }
            if (hit != null) ok++ else if (candidates.all { it == null }) missing.add(p) else bad.add(p)
        }
        println("CONTENT_NONPACK_OK=$ok OF=${nonPack.size} BAD=${bad.size} MISSING=${missing.size} ABSENT_PACKS=${absentPacks} NONPACK_BYTES=${nonPack.sumOf { File(tree, it).length() }}")
        if (bad.isNotEmpty()) println("BAD_SAMPLE=${bad.take(10)}")
        if (missing.isNotEmpty()) println("MISSING_SAMPLE=${missing.take(10)}")
        assertEquals(emptyList<String>(), bad); assertEquals(emptyList<String>(), missing)
    }
}
