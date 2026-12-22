/* © زاد المسلم · 2026 */
package com.zadmuslim.app2

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import java.security.MessageDigest

/**
 * The boot check compares every shipped pack with the pins in [Integrity]. A pin that does not match the file on disk
 * is not a documentation problem: the app either drops into its repair path or stops. This test measures the files.
 */
class PackPinsTest {

    private fun sha256(f: File): String {
        val md = MessageDigest.getInstance("SHA-256")
        f.inputStream().use { ins ->
            val buf = ByteArray(1 shl 20)
            while (true) {
                val n = ins.read(buf)
                if (n < 0) break
                md.update(buf, 0, n)
            }
        }
        return md.digest().joinToString("") { "%02x".format(it) }
    }

    /** Same check the boot path does, on any file: returns the mismatch reason or null when the file is pinned. */
    private fun mismatch(name: String, f: File, wantSha: String, wantBytes: Long): String? {
        if (!f.isFile) return "$name missing at ${f.path}"
        if (f.length() != wantBytes) return "$name bytes ${f.length()} != pin $wantBytes"
        val got = sha256(f)
        if (got != wantSha) return "$name sha256 $got != pin $wantSha"
        return null
    }

    @Test
    fun everyShippedPackMatchesItsPin() {
        assertEquals("the two shipped packs are listed in CORPUS_PACKS", 2, Integrity.CORPUS_PACKS.size)
        for ((name, pin) in Integrity.FILES) {
            val f = File("src/main/assets/$name")
            // 2026-12-22 (مقاس على 218c666): `NOT_IN_APK` أسماء مبصومة بس **مش جوّه الـAPK**.
            // `oi_search.idx.gz` مولَّد في البناء ومش في الشجرة، فالحلقة كانت بتفشل عليه كل مرة
            // وتقول «PACK PIN FAIL: oi_search.idx.gz missing». الاسم اللى أصله موجود على القرص
            // (`oi_index.js`) لسه بيتفحص — التخطى للمولَّد الغايب بس، مش لكل NOT_IN_APK.
            if (name in Integrity.NOT_IN_APK && !f.isFile) continue
            val bad = mismatch(name, f, pin.first, pin.second)
            assertTrue("PACK PIN FAIL: $bad", bad == null)
        }
        println("PACK_PINS checked=${Integrity.FILES.size} corpus_packs=${Integrity.CORPUS_PACKS.size} all_match=true")
    }

    @Test
    fun corpusBytesIsTheSumOfTheShippedPacks() {
        val sum = Integrity.CORPUS_PACKS.sumOf { Integrity.FILES.getValue(it).second }
        assertEquals("CORPUS_BYTES must equal the shipped pack sizes", sum, Integrity.CORPUS_BYTES)
        println("PACK_PINS sum=$sum pinned=${Integrity.CORPUS_BYTES}")
    }

    /** The fingerprint is derived here from the files, so sealing the packs without updating it fails this test. */
    @Test
    fun corpusShaIsTheShippedPacksFingerprint() {
        val md = MessageDigest.getInstance("SHA-256")
        for (name in Integrity.CORPUS_PACKS.sorted()) {
            md.update(name.toByteArray(Charsets.US_ASCII))
            md.update(byteArrayOf(0))
            md.update(Integrity.FILES.getValue(name).first.toByteArray(Charsets.US_ASCII))
        }
        val got = md.digest().joinToString("") { "%02x".format(it) }
        assertEquals("CORPUS_SHA must be the fingerprint of the shipped packs", got, Integrity.CORPUS_SHA)
        println("PACK_PINS fingerprint=$got")
    }

    @Test
    fun oneChangedByteFailsTheSameCheck() {
        val name = "oi_new6.pack"
        val pin = Integrity.FILES.getValue(name)
        val src = File("src/main/assets/$name")
        assertTrue("fixture missing", src.isFile)
        val tmp = File.createTempFile("packpin", ".pack")
        try {
            tmp.writeBytes(src.readBytes())
            assertTrue("clean copy must pass", mismatch(name, tmp, pin.first, pin.second) == null)
            val bytes = tmp.readBytes()
            bytes[bytes.size / 2] = (bytes[bytes.size / 2] + 1).toByte()
            tmp.writeBytes(bytes)
            val bad = mismatch(name, tmp, pin.first, pin.second)
            assertFalse("a changed byte must fail the pin check", bad == null)
            println("PACK_PINS canary: $bad")
        } finally {
            tmp.delete()
        }
    }
}
