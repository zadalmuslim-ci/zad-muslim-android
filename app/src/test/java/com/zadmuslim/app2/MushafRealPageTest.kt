/* جميع الحقوق محفوظة — دار حمزة للنشر والتوزيع */
/* © زاد المسلم · 2026 */
package com.zadmuslim.app2

import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import zpk.ZpkReader

/**
 * 2026-12-11: أول قياس حقيقي لصفحة من `mushaf_pages.pack`.
 *
 * قبل كده مفيش تست واحد فك صفحة من الحزمة: التست الوحيد اللي بيعرّف `pageBytes` كان بيرجّع `null`
 * (`MushafSourceCloseTest`)، وتستات التثبيت بتشتغل بملفات وهمية ٢ بايت. يعني مسار «صورة الصفحة على
 * الشاشة» كان مقيس صفر مرة.
 *
 * التست بيقرا البايتات من الباك نفسه (مش BitmapFactory، لأن الـJVM مابيفكّش webp حقيقي) وبيقرا
 * أبعاد الصورة من ترويسة webp — قياس بالبكسل من الملف، مش وصف.
 *
 * الحزمة ٥٧ ميجا ومش في الشجرة، فالتست بيتسجّل UNMEASURED لو مش موجودة (زي باقي تستات المدخلات).
 */
class MushafRealPageTest {

    /** أول مسار موجود للحزمة — الأصول، أو مخرَج البناء، أو خاصية تشغيل. */
    private fun packFile(): File? {
        System.getProperty("zad.mushafPack")?.let { val f = File(it); if (f.isFile) return f }
        listOf(
            "mushaf_pages.pack",
            "build/outputs/content/mushaf_pages.pack",
            "../build/outputs/content/mushaf_pages.pack",
        ).forEach { rel -> TestPaths.refOrNull(rel)?.let { if (it.isFile) return it } }
        TestPaths.refOrNull("app/src/main/assets/mushaf_pages.pack")?.let { if (it.isFile) return it }
        return null
    }

    /** أبعاد الصورة من ترويسة webp: VP8 (lossy) · VP8L (lossless) · VP8X (extended). */
    private fun webpSize(b: ByteArray): Pair<Int, Int>? {
        if (b.size < 30) return null
        fun u(i: Int) = b[i].toInt() and 0xFF
        if (String(b, 0, 4, Charsets.US_ASCII) != "RIFF") return null
        if (String(b, 8, 4, Charsets.US_ASCII) != "WEBP") return null
        return when (String(b, 12, 4, Charsets.US_ASCII)) {
            "VP8 " -> Pair((u(26) or (u(27) shl 8)) and 0x3FFF, (u(28) or (u(29) shl 8)) and 0x3FFF)
            "VP8L" -> {
                val b0 = u(21); val b1 = u(22); val b2 = u(23); val b3 = u(24)
                val w = 1 + (((b1 and 0x3F) shl 8) or b0)
                val h = 1 + (((b3 and 0x0F) shl 10) or (b2 shl 2) or ((b1 and 0xC0) shr 6))
                Pair(w, h)
            }
            "VP8X" -> Pair(1 + (u(24) or (u(25) shl 8) or (u(26) shl 16)), 1 + (u(27) or (u(28) shl 8) or (u(29) shl 16)))
            else -> null
        }
    }

    private fun withSource(block: (PackPageSource) -> Unit) {
        val f = packFile() ?: return
        ZpkReader.open(f, 8L shl 20).use { r -> block(PackPageSource(r)) }
    }

    @Test fun pageOneDecodesAndItsPixelSizeIsReadFromTheFile() {
        val f = packFile()
        if (!Unmeasured.gate("MushafRealPageTest.pageOne", f ?: File("mushaf_pages.pack"), "mushaf_pages.pack مش موجود")) return
        withSource { src ->
            val bytes = src.pageBytes(1)
            assertNotNull("الصفحة ١ لازم تتقرا من الحزمة", bytes)
            val (w, h) = webpSize(bytes!!) ?: throw AssertionError("ترويسة الصفحة ١ مش webp معروف")
            println("MUSHAF page=1 bytes=${bytes.size} w=$w h=$h")
            assertTrue("عرض الصفحة لازم يكون موجب، وطلع $w", w > 0)
            assertTrue("طول الصفحة لازم يكون موجب، وطلع $h", h > 0)
            assertTrue("الصفحة لازم تكون طولية (طول > عرض)، وطلع ${w}×$h", h > w)
        }
    }

    @Test fun page604OpensAndTheSourceCountsAllSixHundredFour() {
        val f = packFile()
        if (!Unmeasured.gate("MushafRealPageTest.page604", f ?: File("mushaf_pages.pack"), "mushaf_pages.pack مش موجود")) return
        withSource { src ->
            assertEquals("عدد الصفحات المعلن", 604, src.pageCount)
            val last = src.pageBytes(604)
            assertNotNull("الصفحة ٦٠٤ لازم تتقرا — التنقّل بيوصلها", last)
            assertTrue("الصفحة ٦٠٤ فاضية", last!!.isNotEmpty())
            val mid = src.pageBytes(302)
            assertNotNull("صفحة في النص لازم تتقرا", mid)
            println("MUSHAF pages_ok=604 mid=${mid!!.size} last=${last.size}")
        }
    }
}
