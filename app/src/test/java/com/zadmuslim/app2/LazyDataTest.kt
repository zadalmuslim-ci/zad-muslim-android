/* جميع الحقوق محفوظة — دار حمزة للنشر والتوزيع */
/* © زاد المسلم · 2026 */
package com.zadmuslim.app2

import org.junit.Assert.*
import org.junit.Test

class LazyDataTest {
    private val rows = LazyDataTest::class.java.getResourceAsStream("/lzma_samples/expected.csv")!!.bufferedReader().readLines().filter { it.isNotBlank() }.map { it.split(",") }
    private fun bytes(n: String) = LazyDataTest::class.java.getResourceAsStream("/lzma_samples/$n")!!.readBytes()

    @Test fun decodedBytesMatchPythonReferenceOnSamples() {
        var ok = 0; var total = 0L; val t0 = System.nanoTime()
        for (r in rows) {
            val res = LazyData.load(r[0], bytes(r[0]), r[3])
            assertTrue("sample ${r[0]}: " + (res as? LazyData.Result.Bad)?.reason, res is LazyData.Result.Ok)
            val b = (res as LazyData.Result.Ok).bytes
            assertEquals(r[2].toInt(), b.size); ok++; total += b.size
        }
        println("LZMA_DIFF samples=${rows.size} ok=$ok decodedBytes=$total ms=${(System.nanoTime() - t0) / 1_000_000}")
        assertEquals(rows.size, ok)
    }
    @Test fun wrongExpectedShaIsRejectedAndNotCached() {
        val r = rows[0]
        assertTrue(LazyData.load("bad:" + r[0], bytes(r[0]), "0".repeat(64)) is LazyData.Result.Bad)
        assertTrue(LazyData.load("bad:" + r[0], bytes(r[0]), r[3]) is LazyData.Result.Ok)
    }
    @Test fun corruptedInputFailsClosed() {
        val b = bytes(rows[0][0]).copyOf(); for (i in 100 until 140) b[i] = (b[i] + 1).toByte()
        val res = LazyData.load("corrupt", b, rows[0][3])
        assertTrue(res is LazyData.Result.Bad)
    }
}
