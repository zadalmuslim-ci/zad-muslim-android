/* جميع الحقوق محفوظة — دار حمزة للنشر والتوزيع */
/* © زاد المسلم · 2026 */
package com.zadmuslim.app2

import java.io.File
import org.junit.Assert.*
import org.junit.Test

/**
 * Decodes every reference lzma container with the Kotlin reader and compares the plain bytes against the python
 * reference (size and sha256 per file).
 *
 * The inputs used to live only in the old tree (`refs/app_patched/data`), so on any machine without that tree the
 * class failed on a missing input and measured nothing. The same 30 containers and the same expectation file ship
 * as test resources under `lzma_samples/`, so the class now runs wherever the tests run: it prefers the old tree when
 * it is present (that is the stronger check, against the bytes the old app actually carried) and falls back to the
 * resources otherwise. Measured 2026-12-10: all 30 decode to the referenced plain size and sha256 with an independent
 * decoder, so the expectation file itself is sound.
 */
class LazyDataFullTest {
    private fun stream(name: String): ByteArray? =
        javaClass.classLoader.getResourceAsStream("lzma_samples/" + name)?.use { it.readBytes() }

    private fun input(name: String): ByteArray? {
        val dir = TestPaths.refOrNull("app_patched/data")
        if (dir != null && File(dir, name).isFile) return File(dir, name).readBytes()
        return stream(name)
    }

    private fun expectation(): File? {
        val f = TestPaths.refOrNull("lzma_full_20261204/expected.csv")
        if (f != null && f.isFile) return f
        // Fall back to the copy that travels with the samples, so the class is measurable with no external root.
        val tmp = File.createTempFile("lzma_expected", ".csv")
        val bytes = stream("expected.csv") ?: return null
        tmp.writeBytes(bytes); tmp.deleteOnExit(); return tmp
    }

    @Test fun allLzmaFilesMatchReference() {
        val exp = expectation()
        assertNotNull("no expectation file: neither refs/lzma_full_20261204/expected.csv nor lzma_samples/expected.csv", exp)
        val rows = exp!!.readLines().filter { it.isNotBlank() }.map { it.split(",") }
        assertTrue("the reference must cover the whole set, not a sample", rows.size >= 30)
        var ok = 0; val bad = ArrayList<String>(); val missing = ArrayList<String>(); var out = 0L
        val t0 = System.nanoTime()
        for (r in rows) {
            val c = input(r[0])
            if (c == null) { missing.add(r[0]); continue }
            val res = LazyData.decode(c)
            if (res is LazyData.Result.Ok && LazyData.sha256Hex(res.bytes) == r[3] && res.bytes.size == r[2].toInt()) {
                ok++; out += res.bytes.size
            } else bad.add(r[0])
        }
        println("LZMA_FULL files=${rows.size} match=$ok rejected=${bad.size} missing=${missing.size} decodedBytes=$out ms=${(System.nanoTime() - t0) / 1_000_000} badSample=${bad.take(5)}")
        assertEquals("every reference container must be present", emptyList<String>(), missing)
        assertEquals("every reference container must decode to the referenced bytes", emptyList<String>(), bad)
        assertEquals(rows.size, ok)
    }
}
