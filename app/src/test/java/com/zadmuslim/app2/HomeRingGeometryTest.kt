/* جميع الحقوق محفوظة — دار حمزة للنشر والتوزيع */
/* © زاد المسلم · 2026 */
package com.zadmuslim.app2

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.abs

/**
 * هندسة «الدائرة المركزية» مقيسة بالحساب، مش بالصورة.
 *
 * الشرط الحقيقي لعدم تراكب بلاطتين مربعتين: `|dx| < tile && |dy| < tile` **معًا**. الوتر بين المركزين
 * مش حكم: عند ٨ بلاطات الوتر ١٫١٤٨×tile (أقل من قُطر المربع ١٫٤١٤) والمربعات لسه سليمة، لأن على الأقل
 * محور واحد بينهم مسافته أكبر من tile.
 *
 * الأرقام دي مقيسة على [HomeRing.offsets] — نفس الدالة اللي [HomeScreen] بترسم بيها، مش نسخة تانية منها.
 */
class HomeRingGeometryTest {

    /** كل زوج بلاطات متراكب، بوحدات tile. لازم تفضل فاضية للعدد اللي الشاشة بترسمه. */
    private fun overlaps(n: Int): List<String> {
        val pts = HomeRing.offsets(n)
        val bad = ArrayList<String>()
        for (i in 0 until n) for (j in i + 1 until n) {
            val dx = abs(pts[i].first - pts[j].first)
            val dy = abs(pts[i].second - pts[j].second)
            if (dx < 1f && dy < 1f) bad.add(i.toString() + "-" + j + " dx=" + dx + " dy=" + dy)
        }
        return bad
    }

    /** السقف الآمن المقيس: من ٢ لـ٨ بلاطات على المحيط مفيش زوج متراكب. */
    @Test fun ringIsCleanFromTwoUpToEight() {
        for (n in 2..8) {
            val bad = overlaps(n)
            assertEquals("n=" + n + " فيه تراكب: " + bad, 0, bad.size)
        }
    }

    /** الحد اللي بيتكسر: ٩ بلاطات = ٦ أزواج متراكبة (مقيس، مش تقدير). */
    @Test fun theNinthTileBreaksTheRing() {
        val bad = overlaps(9)
        assertEquals("٩ بلاطات لازم تبان متراكبة — لو التست ده فشل يبقى الهندسة اتغيّرت", 6, bad.size)
        assertTrue("أول زوج متراكب لازم يكون ٠-١: " + bad, bad[0].startsWith("0-1"))
    }

    /** الشاشة بترسم صفحة كاملة حول المركز: pageSize-1 على المحيط. لازم تفضل جوّه السقف الآمن. */
    @Test fun theRadialPageStaysUnderTheMeasuredLimit() {
        assertEquals("RADIAL pageSize اتغيّر — راجع الهندسة قبل ما تزوّده", 8, HomeLayout.RADIAL.pageSize)
        val around = HomeLayout.RADIAL.pageSize - 1
        assertTrue("RADIAL بيرسم " + around + " حول المركز والسقف الآمن ٨", around <= 8)
        assertEquals("الـRADIAL نفسه لازم يعدّي من غير تراكب", 0, overlaps(around).size)
    }

    /** الشريحة لازم تشيل الحلقة رأسيًا: band = ٢×نصف القطر + بلاطة المركز، والحلقة محتاجة ٢×(نصف القطر + نصف ضلع). */
    @Test fun theBandCoversTheRingVertically() {
        val need = 2f * (HomeRing.RADIUS_UNITS + 0.5f)
        val band = HomeRing.BAND_UNITS
        assertTrue("band=" + band + "t أقل من احتياج الحلقة " + need + "t", band >= need)
        // الرقم المقيس: 4.15 مقابل 4.0 — الهامش 0.15×tile، ومفيش قص.
        assertEquals(4.15f, band, 0.001f)
        assertEquals(4.0f, need, 0.001f)
    }
}
