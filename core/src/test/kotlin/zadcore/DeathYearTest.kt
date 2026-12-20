/* © زاد المسلم · 2026 */
package zadcore

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** سنة الوفاة من نصّ تقريب التهذيب — الحالات اللي المصدر بيكتبها فعلًا. */
class DeathYearTest {

    @Test fun aPlainYearInUnitsAndTens() {
        val d = DeathYears.of("أحمد بن إبراهيم الموصلي صدوق من العاشرة", "مات سنة ست وثلاثين د فق")
        assertEquals(36, d.year)
        assertEquals(DeathYears.EXACT, d.status)
        assertTrue("العبارة مش من المصدر: " + d.phrase, d.phrase!!.contains("مات سنة ست وثلاثين"))
    }

    @Test fun hundredsAreReadNotIgnored() {
        assertEquals(205, DeathYears.of("x", "مات سنة خمس ومائتين").year)
        assertEquals(211, DeathYears.of("x", "مات سنة إحدى عشرة ومائتين").year)
        assertEquals(264, DeathYears.of("x", "مات سنة أربع وستين ومائتين").year)
        assertEquals(303, DeathYears.of("x", "مات سنة ثلاث وثلاثمائة").year)
    }

    @Test fun aHedgedYearStaysHedged() {
        // «بضع وسبعين» = بين ٧٣ و٧٧. مفيش رقم في المصدر، فمفيش رقم على الشاشة.
        val d = DeathYears.of("x", "مات سنة بضع وسبعين")
        assertEquals(DeathYears.APPROX, d.status)
        assertTrue(d.approximate)
        assertNull(d.year)
        assertTrue(d.phrase!!.contains("بضع وسبعين"))
    }

    @Test fun anotherDeathVerbCounts() {
        assertEquals(40, DeathYears.of("x", "قتل سنة أربعين").year)
        assertEquals(50, DeathYears.of("x", "استشهد سنة خمسين").year)
    }

    @Test fun noYearInTheSourceMeansNoYear() {
        val d = DeathYears.of("أحمد بن إبراهيم صدوق من العاشرة", "ذكره بن حبان في الثقات")
        assertEquals(DeathYears.ABSENT, d.status)
        assertNull(d.year)
        assertNull(d.phrase)
    }

    @Test fun aYearThatCannotBeReadIsSaidNotGuessed() {
        val d = DeathYears.of("x", "مات سنة كذا وكذا")
        assertEquals(DeathYears.UNPARSED, d.status)
        assertNull(d.year)
        assertTrue("العبارة لازم تفضل معروضة", d.phrase!!.contains("مات سنة"))
    }

    @Test fun anImpossibleNumberIsRefused() {
        val d = DeathYears.of("x", "مات سنة تسعمائة وتسعين")
        assertTrue(d.status == DeathYears.UNPARSED || (d.year != null && d.year!! <= DeathYears.MAX_YEAR))
    }
}
