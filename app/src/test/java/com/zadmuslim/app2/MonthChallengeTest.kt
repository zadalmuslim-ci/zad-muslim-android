/* © زاد المسلم · 2026 */
package com.zadmuslim.app2.deeds

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * تحدّي الشهر: الهدف، الأيام الباقية، والعدّ — منطق نقي، مفيش أندرويد.
 * الأرقام محسوبة من التقويم: ديسمبر ٢٠٢٦ فيه ٣١ يومًا، و٢٠٢٦-١٢-١١ هو 20798.
 */
class MonthChallengeTest {

    private val today = DeedCalendar.epochDayOf(2026, 12, 11)

    private fun day(y: Int, m: Int, d: Int) = DeedCalendar.epochDayOf(y, m, d)

    @Test fun decemberHasThirtyOneDays() {
        assertEquals(31, DeedCalendar.daysInMonth(2026, 12))
        assertEquals("من ١١ ديسمبر باقي ٢١ يومًا شاملة النهارده", 21, MonthChallenge.daysLeft(2026, 12, today))
    }

    @Test fun daysLeftIsZeroAfterTheMonthEnds() {
        assertEquals(0, MonthChallenge.daysLeft(2026, 12, day(2027, 1, 3)))
        assertEquals(1, MonthChallenge.daysLeft(2026, 12, day(2026, 12, 31)))
    }

    @Test fun goalOutsideTheRangeFallsBackToTheDefault() {
        assertEquals(MonthChallenge.DEFAULT_GOAL, MonthChallenge.goalOr(0))
        assertEquals(MonthChallenge.DEFAULT_GOAL, MonthChallenge.goalOr(-5))
        assertEquals(MonthChallenge.DEFAULT_GOAL, MonthChallenge.goalOr(32))
        assertEquals(15, MonthChallenge.goalOr(15))
        assertEquals(31, MonthChallenge.goalOr(31))
    }

    @Test fun onlyFullDaysCount() {
        // يوم كامل (٤ أعمال) + يوم فيه عملين + يوم فيه عمل واحد
        val log = DeedLog()
            .set(day(2026, 12, 1), Deed.WIRD, true).set(day(2026, 12, 1), Deed.HIFZ, true)
            .set(day(2026, 12, 1), Deed.SAWM, true).set(day(2026, 12, 1), Deed.SADAQA, true)
            .set(day(2026, 12, 2), Deed.WIRD, true).set(day(2026, 12, 2), Deed.HIFZ, true)
            .set(day(2026, 12, 3), Deed.SADAQA, true)
        val p = MonthChallenge.progress(log, 2026, 12, 10, today)
        assertEquals("يوم كامل واحد بس", 1, p.done)
        assertEquals("٣ أيام فيها حاجة", 3, p.recordedDays)
        assertEquals(10, p.percent)
        assertFalse(p.met)
    }

    @Test fun metWhenTheGoalIsReached() {
        var log = DeedLog()
        for (d in 1..4) {
            for (deed in Deed.ALL) log = log.set(day(2026, 12, d), deed, true)
        }
        val p = MonthChallenge.progress(log, 2026, 12, 4, today)
        assertEquals(4, p.done)
        assertTrue(p.met)
        assertEquals(100, p.percent)
    }

    @Test fun unreachableGoalIsFlaggedNotHidden() {
        // النهارده ١١ ديسمبر: باقي ٢١ يومًا، والمنجز صفر ⇒ هدف ٢٥ لسه ممكن
        val empty = MonthChallenge.progress(DeedLog(), 2026, 12, 25, today)
        assertTrue(empty.reachable)
        // آخر يوم في الشهر: باقي ١، والمنجز صفر ⇒ هدف ٢٥ مستحيل
        val late = MonthChallenge.progress(DeedLog(), 2026, 12, 25, day(2026, 12, 31))
        assertFalse(late.reachable)
    }

    @Test fun monthNamesAreArabic() {
        assertEquals("ديسمبر", MonthChallenge.monthName(12))
        assertEquals("يناير", MonthChallenge.monthName(1))
        assertEquals("شهر 13", MonthChallenge.monthName(13))
    }
}
