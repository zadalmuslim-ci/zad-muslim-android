/* © زاد المسلم · 2026 */
package com.zadmuslim.app2.deeds

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

/**
 * اللوحة الشرفية: الترتيب والمراكز — منطق نقي، مفيش أندرويد.
 */
class DeedsHonorsTest {

    // ٢٠٢٦-١٢-١١ (من DeedsTest: 20798)، والشهر ١٢/٢٠٢٦.
    private val today = DeedCalendar.epochDayOf(2026, 12, 11)

    private fun day(y: Int, m: Int, d: Int) = DeedCalendar.epochDayOf(y, m, d)

    @Test fun emptyLogHasNoLeader() {
        val rows = HonorBoard.rows(DeedLog(), today, 2026, 12)
        assertEquals(4, rows.size)
        assertNull(HonorBoard.leader(rows))
    }

    @Test fun streakBeatsHistoryInTheOrder() {
        // HIFZ: ٣ أيام متتالية تنتهي بالنهارده · WIRD: ٢ أيام · SADAQA: يوم واحد قديم بس
        val log = DeedLog()
            .set(today, Deed.HIFZ, true)
            .set(today - 1, Deed.HIFZ, true)
            .set(today - 2, Deed.HIFZ, true)
            .set(today, Deed.WIRD, true)
            .set(today - 1, Deed.WIRD, true)
            .set(day(2026, 12, 1), Deed.SADAQA, true)
        val rows = HonorBoard.rows(log, today, 2026, 12)
        assertEquals(Deed.HIFZ, rows[0].deed)
        assertEquals(3, rows[0].current)
        assertEquals(Deed.WIRD, rows[1].deed)
        assertEquals(2, rows[1].current)
        assertEquals("الصيام مالوش أي يوم", 0, rows.first { it.deed == Deed.SAWM }.current)
    }

    @Test fun rankIsOneBasedAndMatchesTheOrder() {
        val log = DeedLog().set(today, Deed.SADAQA, true)
        val rows = HonorBoard.rows(log, today, 2026, 12)
        assertEquals(1, HonorBoard.rankOf(rows, Deed.SADAQA))
        assertEquals(4, HonorBoard.rankOf(rows, Deed.SAWM))
    }

    @Test fun tiesBreakOnBestThenTotalThenFixedOrder() {
        // WIRD و HIFZ الاتنين سلسلة ١، لكن HIFZ عنده تاريخ أطول (أيام قديمة أكتر)
        var log = DeedLog().set(today, Deed.WIRD, true).set(today, Deed.HIFZ, true)
        for (k in 3..9) log = log.set(today - k, Deed.HIFZ, true)
        val rows = HonorBoard.rows(log, today, 2026, 12)
        assertEquals("HIFZ أطول سلسلة تاريخية", Deed.HIFZ, rows[0].deed)
        assertEquals(Deed.WIRD, rows[1].deed)
    }

    @Test fun totalsAndMonthCountAreReal() {
        val log = DeedLog()
            .set(day(2026, 12, 1), Deed.SAWM, true)
            .set(day(2026, 12, 2), Deed.SAWM, true)
            .set(day(2026, 11, 30), Deed.SAWM, true)
        val rows = HonorBoard.rows(log, today, 2026, 12)
        val sawm = rows.first { it.deed == Deed.SAWM }
        assertEquals("٣ أيام في السجل كله", 3, sawm.totalDays)
        assertEquals("٢ منهم في ديسمبر", 2, sawm.thisMonth)
    }

    @Test fun lineShowsTheFourNumbers() {
        val row = HonorRow(Deed.HIFZ, current = 5, best = 9, totalDays = 32, thisMonth = 12)
        assertEquals("سلسلة 5 · أطول 9 · 32 يومًا · الشهر 12", HonorBoard.line(row))
    }
}
