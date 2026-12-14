/* © زاد المسلم · 2026 */
package com.zadmuslim.app2

import org.junit.Assert.assertEquals
import org.junit.Test

/**
 * «المناسبات» — الصف اللي تاريخه مش مفهوم (2026-12-14).
 *
 * العيب: `mapNotNull` كان بيرمي الصف بلا أثر، فالمستخدم يشوف المناسبة مختفية من القايمة ومايعرفش ليه.
 * الدالة النقيّة دي هي اللي بتعدّهم، والشاشة بتعرض العدد (`countdown_bad_dates`).
 */
class CountdownBadDatesTest {

    private fun row(text: String) = UDRow("مناسبة", text, 0L)

    @Test fun aBadDateIsCountedNotDropped() {
        val rows = listOf(row("2027-03-15"), row("مش تاريخ"), row("15/03/2027"))
        assertEquals("صفين مش مفهومين لازم يتعدّوا", 2, countdownBadDateCount(rows))
    }

    @Test fun goodDatesAreNotCounted() {
        assertEquals(0, countdownBadDateCount(listOf(row("2027-03-15"), row(" 2026-12-31 "))))
    }

    @Test fun anEmptyListHasNothingToReport() {
        assertEquals(0, countdownBadDateCount(emptyList()))
    }
}
