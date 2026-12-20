/* © زاد المسلم · 2026 */
package zadcore

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * منطق «مصحف يتكيّف مع حفظك»: قراءة وكتابة التعليم، والقناع اللي بيحدد إيه يتخفي.
 * منطق نقي — بيشتغل على الـJVM من غير أندرويد.
 */
class HifzHideTest {

    @Test fun parseUnderstandsRangesAndSingleNumbers() {
        assertEquals(setOf(1, 2, 3, 7, 9), HifzHide.parse("1-3,7,9"))
        assertEquals(setOf(5), HifzHide.parse(" 5 "))
        assertEquals(emptySet<Int>(), HifzHide.parse(""))
    }

    @Test fun parseDropsGarbageInsteadOfThrowing() {
        assertEquals(setOf(4), HifzHide.parse("4,خربان,,"))
        assertEquals(setOf(2, 3), HifzHide.parse("3-2,2,3"))
        assertEquals(emptySet<Int>(), HifzHide.parse("0,-1"))
    }

    @Test fun formatIsStableSoTheFileOnDiskDoesNotChurn() {
        assertEquals("1-3,7", HifzHide.format(setOf(3, 1, 2, 7)))
        assertEquals("", HifzHide.format(emptySet()))
        // نفس المجموعة بترتيب إدخال مختلف لازم تطلع نفس السطر — وإلا الملف بيتكتب كل مرة.
        assertEquals(HifzHide.format(setOf(9, 2)), HifzHide.format(setOf(2, 9)))
    }

    @Test fun formatAndParseRoundTrip() {
        val s = setOf(1, 2, 3, 10, 11, 20)
        assertEquals(s, HifzHide.parse(HifzHide.format(s)))
    }

    @Test fun toggleAddsAndRemovesTheSameAyah() {
        val a = HifzHide.toggle(emptySet(), 4)
        assertEquals(setOf(4), a)
        assertEquals(emptySet<Int>(), HifzHide.toggle(a, 4))
        assertEquals(emptySet<Int>(), HifzHide.toggle(emptySet(), 0))
    }

    @Test fun nothingIsHiddenWhenNothingIsMarked() {
        // قاعدة الأمان: مصحف كله صناديق فاضية مش «بيتكيّف»، ده مصحف اتقفل.
        assertEquals(listOf(false, false, false), HifzHide.hideMask(3, emptySet()))
    }

    @Test fun unmarkedAyahsAreHiddenAndMarkedOnesAreNot() {
        assertEquals(listOf(false, true, false, true), HifzHide.hideMask(4, setOf(1, 3)))
    }

    @Test fun anAyahBeyondTheSurahIsIgnoredByTheMask() {
        // تعليم آية ٩ في سورة من ٣: القناع بيتحدد بعدد الآيات، مش بالتعليم.
        val m = HifzHide.hideMask(3, setOf(9))
        assertEquals(3, m.size)
        assertTrue(m.all { it })
    }

    @Test fun summaryCountsOnlyAyahsInsideTheSurah() {
        assertEquals("محفوظ 2 من 4", HifzHide.summary(4, setOf(1, 2, 9)))
        assertEquals("محفوظ 0 من 0", HifzHide.summary(0, setOf(1)))
    }

    @Test fun emptySurahProducesNoRows() {
        assertTrue(HifzHide.hideMask(0, setOf(1)).isEmpty())
        assertFalse(HifzHide.hideMask(1, emptySet()).firstOrNull() ?: false)
    }
}
