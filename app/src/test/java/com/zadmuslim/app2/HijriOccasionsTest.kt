/* © زاد المسلم · 2026 */
package com.zadmuslim.app2

import java.time.LocalDate
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import zadcore.Hijri

/**
 * المناسبات الهجرية محسوبة من الجدول، مش تواريخ مكتوبة:
 * الجدول هنا مصطنع (٢٤ شهر × ٣٠ يوم من ١٤٤٧/١/١) فالناتج معروف بالحساب، والتست ما بيقيسش ملفات.
 */
class HijriOccasionsTest {

    private fun table(): Hijri.Table {
        val anchor = LocalDate.of(2025, 1, 1).toEpochDay() * 86400000L
        return Hijri.Table(anchor, 1447, IntArray(24) { 30 })
    }

    @Test fun occasionsComeOutSortedAndInTheFuture() {
        val t = table()
        val today = LocalDate.of(2025, 1, 1)
        val next = HijriOccasions.next(t, today, 6)
        assertEquals("عدد المناسبات", 6, next.size)
        assertTrue("مش مرتبة", next.zipWithNext().all { (a, b) -> !b.second.isBefore(a.second) })
        assertTrue("فيها تاريخ فات", next.all { !it.second.isBefore(today) })
        assertEquals("أول مناسبة", "رأس السنة الهجرية", next[0].first)
        assertEquals("رأس السنة", today, next[0].second)
        assertEquals("عاشوراء", today.plusDays(9), next[1].second)
    }

    @Test fun theWholeListIsCoveredAndNoNightOfPowerDay() {
        assertEquals(8, HijriOccasions.LIST.size)
        assertTrue(HijriOccasions.LIST.none { it.name.contains("القدر") })
        assertTrue(HijriOccasions.LIST.any { it.name == "العشر الأواخر من رمضان" && it.month == 9 && it.day == 21 })
        assertTrue(HijriOccasions.LIST.any { it.name == "عرفة" && it.month == 12 && it.day == 9 })
    }
}
