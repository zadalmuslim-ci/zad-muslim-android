/* جميع الحقوق محفوظة — دار حمزة للنشر والتوزيع */
/* © زاد المسلم · 2026 */
package com.zadmuslim.app2

import java.io.File
import org.junit.Assert.*
import org.junit.Test
import zpk.ZpkReader

/**
 * M1 item 2, full pass (local only, -PallTests): every one of the 2205 pack entries is read and its
 * sha256 is checked against the build manifest. One bad entry fails the gate.
 */
class ArchiveFingerprintFullTest {
    @Test fun everyPackEntryMatchesItsFingerprint() {
        val pack = CorpusPath.pack(); val man = CorpusPath.manifest()
        // مرجع ناقص = FAIL مش SKIP: تست البصمة اللي بيتخطى بيقول PASS وهو مش بيقيس.
        assertTrue("the pack under test is missing: ${pack.path}", pack.isFile)
        assertTrue("the manifest under test is missing: ${man.path}", man.isFile)
        val t0 = System.nanoTime()
        val m = ZpkReader.parseManifest(man.readText(Charsets.US_ASCII))
        val r = ZpkReader.open(pack); r.setManifest(m)
        var ok = 0; val bad = ArrayList<String>()
        try {
            for (path in m.keys) {
                try { r.readAll(path); ok++ } catch (e: Exception) { if (bad.size < 5) bad.add("$path: ${e.javaClass.simpleName}") }
            }
        } finally { r.close() }
        val ms = (System.nanoTime() - t0) / 1_000_000
        println("FINGERPRINT_OK=$ok OF=${m.size} BAD=${bad.size} MS=$ms")
        assertEquals(bad.toString(), m.size, ok)
    }
}
