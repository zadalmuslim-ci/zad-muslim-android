/* جميع الحقوق محفوظة — دار حمزة للنشر والتوزيع */
/* © زاد المسلم · 2026 */
package com.zadmuslim.app2

import java.io.File
import java.security.MessageDigest
import org.junit.Assert.*
import org.junit.Test
import zpk.ZpkReader

/**
 * The shipped volume pack (fatawa_plain.pack, the rebuilt bz/bzn/bzd/bzj volumes).
 * Every entry must decode to bytes whose sha256 equals the pinned original (100% content match).
 */
class VolPackTest {
    private fun sha(b: ByteArray) = MessageDigest.getInstance("SHA-256").digest(b).joinToString("") { "%02x".format(it) }

    @Test fun everyVolEntryDecodesToTheOriginalBytes() {
        val pack = File(TestPaths.asset("fatawa_plain.pack").path); val man = File(TestPaths.asset("fatawa_plain.manifest").path)
        org.junit.Assert.assertTrue("input missing: ${pack.path}", pack.isFile); org.junit.Assert.assertTrue("input missing: ${man.path}", man.isFile)
        val m = ZpkReader.parseManifest(man.readText(Charsets.US_ASCII))
        assertEquals(VolIntegrity.FILES.size, m.size)
        val r = TestPacks.open(pack, "fatawa_plain"); r.setManifest(m)
        var ok = 0; val bad = ArrayList<String>()
        try {
            for ((rel, e) in VolIntegrity.FILES) {
                val b = try { r.readAll(rel) } catch (ex: Exception) { bad.add("$rel: ${ex.javaClass.simpleName}"); continue }
                if (sha(b) == e.first) ok++ else bad.add("$rel: sha")
            }
        } finally { r.close() }
        println("VOLPACK_OK=$ok OF=${VolIntegrity.FILES.size} BAD=${bad.size} PACK_BYTES=${pack.length()} RAW_BYTES=${VolIntegrity.FILES.values.sumOf { it.second }}")
        assertEquals(bad.toString(), VolIntegrity.FILES.size, ok)
    }
}
