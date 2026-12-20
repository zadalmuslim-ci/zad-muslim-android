/* جميع الحقوق محفوظة — دار حمزة للنشر والتوزيع */
/* © زاد المسلم · 2026 */
package zadcore

import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * تباين صفحة المصحف المصوّرة (zadcore.MushafTone) — البكسل نفسه، بلا أندرويد.
 *
 * القياس: المستوى صفر لازم يرجّع الصورة كما هي حرفيًا · أي مستوى أعلى لازم يغيّر البكسل ويسيب الأبعاد
 * (طول المصفوفة) زي ما هي · الشفافية ما بتتلمسش · والمستويات بتلفّ وبتتحصر.
 */
class MushafToneTest {

    /** ٤ بكسل بدرجات مختلفة: أسود · رمادي متوسط · فاتح · أبيض. */
    private fun img(): IntArray = intArrayOf(
        0xFF000000.toInt(), 0xFF808080.toInt(), 0xFFC8C8C8.toInt(), 0xFFFFFFFF.toInt(),
    )

    @Test fun levelZeroIsTheOriginalPixelForPixel() {
        assertArrayEquals(img(), MushafTone.apply(img(), 0))
    }

    @Test fun contrastChangesPixelsAndKeepsDimensions() {
        val src = img()
        val out = MushafTone.apply(src, 2)
        assertEquals("الأبعاد (عدد البكسل) ما بتتغيّرش", src.size, out.size)
        assertFalse("التباين لازم يغيّر البكسل", src.contentEquals(out))
    }

    @Test fun everyLevelAboveZeroChangesThePicture() {
        val src = img()
        for (lvl in 1 until MushafTone.LEVELS) {
            assertFalse("المستوى $lvl لازم يغيّر الصورة", src.contentEquals(MushafTone.apply(src, lvl)))
        }
    }

    @Test fun alphaSurvivesEveryLevel() {
        val src = intArrayOf(0x80112233.toInt(), 0x00AABBCC.toInt())
        for (lvl in 0 until MushafTone.LEVELS) {
            val out = MushafTone.apply(src, lvl)
            for (i in src.indices) {
                assertEquals("شفافية البكسل $i في المستوى $lvl", src[i] ushr 24, out[i] ushr 24)
            }
        }
    }

    @Test fun higherLevelsDarkenDarkPixelsMore() {
        val grey = intArrayOf(0xFF606060.toInt())
        val l1 = MushafTone.apply(grey, 1)[0] and 0xFF
        val l3 = MushafTone.apply(grey, 3)[0] and 0xFF
        assertTrue("المستوى ٣ لازم يغمّق أكتر من ١ ($l1 → $l3)", l3 < l1)
    }

    @Test fun levelsCycleAndClamp() {
        assertEquals(0, MushafTone.next(3))
        assertEquals(1, MushafTone.next(0))
        assertEquals(3, MushafTone.clamp(9))
        assertEquals(0, MushafTone.clamp(-4))
        assertEquals(1f, MushafTone.gain(0), 0f)
        assertTrue(MushafTone.gain(3) > MushafTone.gain(2))
    }

    @Test fun marginStepsWalkAndStopAtTheEnds() {
        assertEquals("+ من صفر", 0.03f, MushafTone.nextMargin(0f), 0f)
        assertEquals("+ من 0.06", 0.10f, MushafTone.nextMargin(0.06f), 0f)
        assertEquals("+ عند الآخر بيفضل مكانه", 0.10f, MushafTone.nextMargin(0.10f), 0f)
        assertEquals("− من 0.06", 0.03f, MushafTone.prevMargin(0.06f), 0f)
        assertEquals("− عند الأول بيفضل مكانه", 0f, MushafTone.prevMargin(0f), 0f)
        assertEquals(0f, MushafTone.marginAt(-1), 0f)
        assertEquals(0.10f, MushafTone.marginAt(9), 0f)
        assertEquals(60, MushafTone.marginPx(1000, 0.06f))
        assertEquals(0, MushafTone.marginPx(0, 0.06f))
    }

    // ───── تباين الصفحة: الفحص اللي بيقول «مقروءة» مش «فيها تغيير» ─────

    /** صفحة مصنوعة: ١٠٪ حبر غامق على ورق فاتح (نفس ألوان صفحة الاختبار). */
    private fun page(ink: Int, paper: Int): IntArray = IntArray(100) { if (it < 10) ink else paper }

    @Test fun aNormalPageClearsTheSevenToOneFloor() {
        val r = MushafTone.pageContrast(page(0xFF2A2620.toInt(), 0xFFF4F1EA.toInt()))
        println("CONTRAST ink/paper = " + r)
        assertTrue("صفحة عادية لازم تعدي ٧:١ — طلعت " + r, r >= 7f)
    }

    @Test fun aWashedOutPageFailsTheSameFloor() {
        val r = MushafTone.pageContrast(page(0xFF8A8A8A.toInt(), 0xFFB0B0B0.toInt()))
        println("CONTRAST washed = " + r)
        assertTrue("صفحة باهتة لازم تفشل الفحص — طلعت " + r, r < 7f)
    }

    @Test fun contrastNeverDropsAsTheToneGoesUp() {
        val src = page(0xFF6A6258.toInt(), 0xFFEFE9DE.toInt())
        var prev = MushafTone.pageContrast(src)
        println("CONTRAST tone0 = " + prev)
        for (lvl in 1 until MushafTone.LEVELS) {
            val r = MushafTone.pageContrast(MushafTone.apply(src, lvl))
            println("CONTRAST tone" + lvl + " = " + r)
            assertTrue("المستوى " + lvl + " نزّل التباين (" + prev + " → " + r + ")", r >= prev - 0.01f)
            prev = r
        }
    }

    @Test fun luminanceAndRatioMatchTheWcagReferencePoints() {
        assertEquals(0f, MushafTone.luminance(0xFF000000.toInt()), 0.001f)
        assertEquals(1f, MushafTone.luminance(0xFFFFFFFF.toInt()), 0.001f)
        assertEquals(21f, MushafTone.contrastRatio(1f, 0f), 0.01f)
        assertEquals(1f, MushafTone.contrastRatio(0.5f, 0.5f), 0.001f)
    }
}
