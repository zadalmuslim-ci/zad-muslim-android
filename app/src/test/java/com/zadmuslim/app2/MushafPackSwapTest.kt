package com.zadmuslim.app2

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.File
import java.util.concurrent.CountDownLatch
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicInteger

/**
 * حاجز النسخ في `MushafPack` (red team #9).
 *
 * ١) سقف على البايتات وقت النسخ نفسه: ملف أكبر من [MushafPack.MAX_COPY_BYTES] بيتوقف نسخه،
 *    مش بينسخ ١٠ جيجا على القرص وبعدين يرفضه بالحجم.
 * ٢) التبديل ذرّي: قارئ بيدخل [MushafPack.readBarrier] **عمره ما بيشوف** لحظة الملف فيها غايب أو نص-مكتوب،
 *    حتى لو الكاتب بيعمل swap في نفس اللحظة.
 */
class MushafPackSwapTest {

    @get:Rule
    val tmpDir = TemporaryFolder()

    private val packSize = 4096L

    @Test
    fun copyStopsAtTheCapAndNeverWritesPastIt() {
        val payload = ByteArray((MushafPack.MAX_COPY_BYTES + 4096).toInt()) { (it % 251).toByte() }
        val out = ByteArrayOutputStream()
        val copied = MushafPack.copyCapped(ByteArrayInputStream(payload), out, MushafPack.MAX_COPY_BYTES)
        assertTrue("النسخ لازم يقول إنه عدّى السقف", copied > MushafPack.MAX_COPY_BYTES)
        assertTrue("مكتوبش أكتر من السقف", out.size().toLong() <= MushafPack.MAX_COPY_BYTES)
    }

    @Test
    fun copyOfAnExactlySizedStreamWritesEveryByte() {
        val payload = ByteArray(1000) { 7 }
        val out = ByteArrayOutputStream()
        assertEquals(1000L, MushafPack.copyCapped(ByteArrayInputStream(payload), out, 1000))
        assertEquals(1000, out.size())
    }

    @Test
    fun installRejectsAWrongSizedFileAndLeavesTheOldPackAlone() {
        val dest = File(tmpDir.root, "pack.bin")
        dest.writeBytes(ByteArray(packSize.toInt()) { 1 })
        val bad = File(tmpDir.root, "bad.incoming")
        bad.writeBytes(ByteArray(packSize.toInt() - 1) { 2 })
        assertFalse("ملف بحجم غلط لازم يترفض", MushafPack.installFile(bad, dest, packSize))
        assertEquals("الملف القديم ما اتلمسش", 1.toByte(), dest.readBytes()[0])
        assertEquals("الباك القديم لسه بالحجم الصح", packSize, dest.length())
    }

    /**
     * التست اللي بيقيس السؤال نفسه: قارئ أثناء التبديل — بيشوف حالة نص-مكتوبة؟
     * الكاتب بيعمل ٣٠٠ تبديل بين محتويين مختلفين، ٤ قرّاء بيفحصوا (موجود؟ وبالحجم الكامل؟) من جوه الحاجز.
     */
    @Test
    fun concurrentReadDuringSwapNeverSeesAHalfWrittenState() {
        val dest = File(tmpDir.root, "pack.bin")
        dest.writeBytes(ByteArray(packSize.toInt()) { 0 })

        val stop = AtomicBoolean(false)
        val badReads = AtomicInteger(0)
        val reads = AtomicInteger(0)
        val start = CountDownLatch(1)
        val readers = (1..4).map {
            Thread {
                start.await()
                while (!stop.get()) {
                    MushafPack.readBarrier {
                        reads.incrementAndGet()
                        if (!dest.isFile || dest.length() != packSize) badReads.incrementAndGet()
                    }
                }
            }.apply { isDaemon = true; start() }
        }

        start.countDown()
        repeat(300) { round ->
            val tmp = File(tmpDir.root, "incoming.$round")
            tmp.writeBytes(ByteArray(packSize.toInt()) { (round % 251).toByte() })
            assertTrue("التبديل رقم $round فشل", MushafPack.installFile(tmp, dest, packSize))
            assertEquals("بعد التبديل الملف لازم يكون بالحجم الكامل", packSize, dest.length())
        }
        stop.set(true)
        readers.forEach { it.join(5000) }

        assertTrue("القرّاء ما اشتغلوش خالص", reads.get() > 0)
        assertEquals("قراءات شافت الملف غايب أو ناقص", 0, badReads.get())
    }
}
