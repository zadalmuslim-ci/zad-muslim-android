/* © زاد المسلم · 2026 */
package com.zadmuslim.app2

import androidx.test.platform.app.InstrumentationRegistry
import java.security.MessageDigest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * تحقق على جهاز: الأصل المشحون **مضغوط xz جوّه الـAPK المبني**، والكود بيفكّه ويرجّع نفس البايتات بالحرف.
 *
 * ليه ده مش تست وحدة: الفك بيحصل بـ`org.tukaani:xz` على ART، والملف بيتقرا من الـAPK المثبّت،
 * مش من مجلد على الماكينة. أي اختلاف في المكتبة أو في التغليف بيظهر هنا ومش بيظهر في Python.
 *
 * البصمة المتوقعة هي نفس البصمة المثبّتة في `Integrity.kt` لـ`quran.js` — يعني لو الفك غيّر بايتًا
 * واحدًا، التست بيفشل، ونزاهة المحتوى في التطبيق بترفض الملف.
 */
class XzAssetReadTest {

    private fun ctx() = InstrumentationRegistry.getInstrumentation().targetContext

    private fun sha256(b: ByteArray): String {
        val d = MessageDigest.getInstance("SHA-256").digest(b)
        val sb = StringBuilder(d.size * 2)
        for (x in d) sb.append(String.format("%02x", x))
        return sb.toString()
    }

    /** quran.js: الحجم والبصمة من Integrity.kt — بايتًا بايتًا. */
    @Test
    fun quranJsReadsBackByteIdentical() {
        val bytes = AssetIo.open(ctx(), "quran.js").use { it.readBytes() }
        assertEquals("حجم quran.js بعد الفك", 1368557, bytes.size)
        assertEquals(
            "بصمة quran.js بعد الفك",
            "6bf164744a6d1c0863e873d53d1d103fc8f9cfc5284d37f63e79f2f6fcca60a1",
            sha256(bytes)
        )
    }

    /** الملف مضغوط فعلًا في الـAPK: الـ.xz موجود. لو رجع للملف الخام يبقى الضغط مش مطبَّق. */
    @Test
    fun textAssetsShipCompressed() {
        val am = ctx().assets
        val hit = try { am.open("quran.js.xz").use { true } } catch (e: Exception) { false }
        assertTrue("quran.js.xz مش في الـAPK — الضغط مش مطبَّق", hit)
    }

    /** فهرس البحث: بيفك مرة واحدة ويكتب الملف، وبعدها بيفتح مرة واحدة ويفضل مفتوح. */
    @Test
    fun searchIndexOpensOnceFromShippedXz() {
        val first = ZsiIndex.open()
        assertNotNull("الفهرس المشحون مش بيفتح", first)
        first!!
        assertTrue("حجم الفهرس المفكوك صغير", first.bytes > 10_000_000L)
        assertEquals("عدد الفتحات بعد أول فتح", 1, ZsiIndex.opens)

        val second = ZsiIndex.open()
        assertNotNull(second)
        assertEquals("فتح تاني من غير فك — opens لازم يفضل ١", 1, ZsiIndex.opens)
        assertEquals("الملف المفكوك اتغيّر", first.bytes, second!!.bytes)
    }

    /**
     * زمن أول فتح على الجهاز — السقوف **مشتقة من قياس محفوظ**، مش أرقام مكتوبة بالإيد.
     *
     * الميزانية بتتقرا من assets/xz_timing_budget.manifest (سطران: index_open_ms · boot_set_ms).
     * لو الملف مش موجود: التست بيقيس ويطبع ويعدّي (أول رن = تحذير، مفيش سقف مخترع).
     * بعد أول رن ناجح، الـCI بيكتب الملف = القياس × ٢، والتست بيبقى بوابة حقيقية.
     */
    @Test
    fun firstOpenTimingOnDevice() {
        val ctx = ctx()
        ZsiIndex.path()?.delete()
        val t0 = System.nanoTime()
        val open = ZsiIndex.open()
        val idxMs = (System.nanoTime() - t0) / 1_000_000.0
        assertNotNull("الفهرس مش بيفتح", open)

        val boot = listOf("quran.js", "azkar.js", "asma.js", "dua_jami107.js", "hijri.js",
                          "cities.js", "pages.js", "wisdom.js", "events.js", "guide.js")
        var bytes = 0L
        val t1 = System.nanoTime()
        for (b in boot) bytes += AssetIo.open(ctx, b).use { it.readBytes().size.toLong() }
        val bootMs = (System.nanoTime() - t1) / 1_000_000.0
        println("XZ-TIMING: index_open=" + String.format("%.1f", idxMs) + "ms boot_set=" +
                String.format("%.1f", bootMs) + "ms boot_bytes=" + bytes)

        val budget = try {
            AssetIo.open(ctx, "xz_timing_budget.manifest").use { it.readBytes().toString(Charsets.UTF_8) }
        } catch (e: Exception) { null }
        if (budget == null) {
            println("XZ-TIMING-BUDGET-MISSING: مفيش ميزانية محفوظة — القياس أعلاه هو الأساس. " +
                    "اكتب assets/xz_timing_budget.manifest بـ index_open_ms و boot_set_ms = القياس × 2.")
            return
        }
        fun v(key: String): Double = budget.lineSequence()
            .map { it.trim() }.filter { it.startsWith(key + "=") }
            .map { it.substringAfter('=').toDouble() }.firstOrNull() ?: Double.MAX_VALUE
        assertTrue("فك الفهرس " + idxMs + " ms فوق الميزانية " + v("index_open_ms"), idxMs <= v("index_open_ms"))
        assertTrue("فك ملفات أول فتح " + bootMs + " ms فوق الميزانية " + v("boot_set_ms"), bootMs <= v("boot_set_ms"))
    }
}
