/* © زاد المسلم · 2026 */
package com.zadmuslim.app2

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.util.zip.CRC32

/**
 * `MushafPack.headerOk` — فحص الرأس (٤٠ بايت، بلا هاش) هو أول قرار «الباك سليم ولا لأ».
 * قبل 2026-12-14 كان `runCatching { … }.getOrDefault(false)`: أي خطأ قراءة كان يختفي
 * ويظهر للمستخدم كـ«الحزمة مش سليم» بلا سبب مسجّل.
 *
 * تست JVM خالص: ملفات مؤقتة، صفر أصول، صفر Android.
 */
class MushafHeaderTest {

    @get:Rule val tmp = TemporaryFolder()

    private val headerBytes = MushafPack.HEADER_BYTES

    /** رأس صحيح بكل القيود: التوقيع، الإصدار ٢، مقاس شانك ٤٠٩٦، العدّادات متسقة، CRC سليم. */
    private fun goodHeader(chunk: Int = 4096, pages: Int = MushafPack.PAGES, version: Int = 2): ByteArray {
        val total = chunk.toLong() * pages
        val cc = ((total + chunk - 1) / chunk).toInt()
        val hb = ByteArray(headerBytes)
        val h = ByteBuffer.wrap(hb).order(ByteOrder.LITTLE_ENDIAN)
        h.putInt(0, 0x314B505A)   // "ZPK1"
        h.putInt(4, version)
        h.putInt(8, chunk)
        h.putInt(12, cc)
        h.putInt(16, pages)
        h.putLong(28, total)
        val crc = CRC32().apply { update(hb, 0, headerBytes - 4) }.value.toInt()
        h.putInt(headerBytes - 4, crc)
        return hb
    }

    private fun write(bytes: ByteArray): File = tmp.newFile().apply { writeBytes(bytes) }

    @Test
    fun goodHeader_isAccepted() {
        assertTrue(MushafPack.headerOk(write(goodHeader())))
    }

    @Test
    fun badMagic_isRejected() {
        val hb = goodHeader(); hb[0] = 0
        // إعادة حساب CRC عشان الرفض يكون بسبب التوقيع مش الـCRC
        val h = ByteBuffer.wrap(hb).order(ByteOrder.LITTLE_ENDIAN)
        h.putInt(headerBytes - 4, CRC32().apply { update(hb, 0, headerBytes - 4) }.value.toInt())
        assertFalse(MushafPack.headerOk(write(hb)))
    }

    @Test
    fun unknownVersion_isRejected() {
        assertFalse(MushafPack.headerOk(write(goodHeader(version = 9))))
    }

    @Test
    fun tooFewPages_isRejected() {
        // fc أقل من ٦٠٤ صفحة ⇒ باك مقطوع، مش مصحف
        assertFalse(MushafPack.headerOk(write(goodHeader(pages = MushafPack.PAGES - 1))))
    }

    @Test
    fun truncatedFile_isRejected() {
        assertFalse(MushafPack.headerOk(write(goodHeader().copyOf(20))))
    }

    @Test
    fun corruptedCrc_isRejected() {
        val hb = goodHeader(); hb[headerBytes - 1] = (hb[headerBytes - 1] + 1).toByte()
        assertFalse(MushafPack.headerOk(write(hb)))
    }

    @Test
    fun missingFile_isRejectedNotThrown() {
        // الملف مش موجود = خطأ قراءة محتمل؛ لازم false بلا استثناء (وده اللي الحراسة بتضمنه)
        assertFalse(MushafPack.headerOk(File(tmp.root, "مفيش.زاد")))
    }
}
