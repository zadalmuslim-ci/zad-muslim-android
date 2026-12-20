/* جميع الحقوق محفوظة — دار حمزة للنشر والتوزيع */
/* © زاد المسلم · 2026 */
package com.zadmuslim.app2

import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** V8: a small compressed file whose decoded output is 64 MiB must be refused as one Bad, not take the process down.
 *  JVM (Robolectric), not a device. The cap is on the OUTPUT: capping the compressed input would not bound it. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [33, 34])
class LzmaBombTest {

    /** أرقام التست نفسها، مسمّاة عشان البوابة تشوف مصدرها. */
    private companion object {
        const val REFUSAL_BUDGET_MS = 20_000L
    }
    @Test fun aSmallFileThatDecodesTo64MiBIsRefused() {
        val sixtyFourMiB = 64L * 1024 * 1024
        val bos = java.io.ByteArrayOutputStream()
        org.tukaani.xz.LZMAOutputStream(bos, org.tukaani.xz.LZMA2Options(1), sixtyFourMiB).use { o ->
            val chunk = ByteArray(1 shl 20)
            for (i in 0 until 64) o.write(chunk)
        }
        val compressed = bos.toByteArray()
        println("LZMA_BOMB compressed=${compressed.size} bytes decodesTo=$sixtyFourMiB cap=${LazyData.MAX_DECODED}")

        val t0 = System.currentTimeMillis()
        val r = LazyData.decode(compressed)
        val ms = System.currentTimeMillis() - t0
        val reason = if (r is LazyData.Result.Bad) r.reason else "none"
        println("LZMA_BOMB result=${r.javaClass.simpleName} reason=$reason ms=$ms")

        assertTrue("a 64 MiB decode must be refused, got ${r.javaClass.simpleName}", r is LazyData.Result.Bad)
        assertTrue("the refusal must name the bomb, got '$reason'", reason == "lzma_bomb")
        assertTrue("the refusal must be immediate, took $ms ms", ms < REFUSAL_BUDGET_MS)
    }

    /** The cap must not lock out a real book: a file under the cap still decodes. */
    @Test fun aRealSizedFileStillDecodes() {
        val text = "بسم الله الرحمن الرحيم ".repeat(2000)
        val raw = text.toByteArray(Charsets.UTF_8)
        val bos = java.io.ByteArrayOutputStream()
        org.tukaani.xz.LZMAOutputStream(bos, org.tukaani.xz.LZMA2Options(1), raw.size.toLong()).use { it.write(raw) }
        val r = LazyData.decode(bos.toByteArray())
        println("LZMA_REAL bytes=${raw.size} result=${r.javaClass.simpleName}")
        assertTrue("a real-sized payload must decode", r is LazyData.Result.Ok)
        assertTrue("round trip must match", (r as LazyData.Result.Ok).bytes.contentEquals(raw))
    }
}
