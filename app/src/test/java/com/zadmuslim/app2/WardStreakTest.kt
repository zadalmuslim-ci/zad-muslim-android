/* © زاد المسلم · 2026 */
package com.zadmuslim.app2

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import zadcore.Hijri
import zadcore.WardStreak

/**
 * شعلة الورد — الحساب كله هنا دوال خالصة، فبيتقاس على JVM بلا أندرويد ولا واجهة.
 *
 * **حدود اليوم الهجري:** التطبيق بيحوّل اليوم الميلادي لتاريخ هجري، فاليوم الهجري بيتغيّر عند نص
 * الليل المحلي. التست بيبني جدول أم القرى مصغّر (٣٠/٢٩) وبيتحقق إن **آخر يوم في الشهر وبعده أول يوم
 * في الشهر الجديد** بيكمّلوا الشعلة — يعني الشهر الهجري الجديد مش «يوم مفقود».
 */
class WardStreakTest {

    private fun table(): Hijri.Table {
        val base = java.time.LocalDate.of(2026, 6, 16)
        return Hijri.Table(base.toEpochDay() * 86_400_000L, 1448, IntArray(24) { if (it % 2 == 0) 30 else 29 })
    }

    private fun hijri(t: Hijri.Table, d: java.time.LocalDate): List<Int> =
        Hijri.g2h(t, d.year, d.monthValue, d.dayOfMonth)!!.toList()

    @Test fun theStreakRunsAcrossAHijriMonthBoundary() {
        val t = table()
        val first = java.time.LocalDate.of(2026, 6, 16)
        val lastOfMonth = first.plusDays(29)
        val firstOfNext = first.plusDays(30)
        assertEquals("آخر يوم في محرم", listOf(1448, 1, 30), hijri(t, lastOfMonth))
        assertEquals("أول يوم في صفر", listOf(1448, 2, 1), hijri(t, firstOfNext))
        val days = listOf(lastOfMonth.toEpochDay().toInt(), firstOfNext.toEpochDay().toInt())
        val v = WardStreak.view(days, firstOfNext.toEpochDay().toInt())
        assertEquals("الشهر الجديد ما بيكسرش الشعلة", 2, v.streak)
        assertTrue(v.todayDone)
        assertFalse(v.broken)
    }

    @Test fun aMissedDayResetsTheStreakAndSaysSo() {
        val v = WardStreak.view(listOf(100, 101), 103)
        assertEquals("الشعلة رجعت صفر", 0, v.streak)
        assertTrue("الكسر لازم يبان", v.broken)
        assertEquals("فات يوم واحد", 1, v.missed)
        assertEquals("آخر يوم خلص", 101, v.lastDay)
    }

    @Test fun aPendingTodayDoesNotBreakYesterdaysStreak() {
        val v = WardStreak.view(listOf(100, 101, 102), 103)
        assertEquals("الشعلة لسه شغالة من إمبارح", 3, v.streak)
        assertFalse(v.todayDone)
        assertFalse("لسه ما فاتش يوم", v.broken)
    }

    @Test fun markingTodayAddsOneAndDeduplicates() {
        val next = WardStreak.mark(listOf(100, 101), 101)
        assertEquals(listOf(100, 101), next)
        val v = WardStreak.view(next, 101)
        assertEquals(2, v.streak)
        assertTrue(v.todayDone)
    }

    @Test fun theFileRoundTripsAndSurvivesCorruption() {
        val days = listOf(9, 10, 11)
        assertEquals(days, WardStreak.decode(WardStreak.encode(days)))
        assertEquals("ملف مش بتاعنا ⇒ صفر أيام", emptyList<Int>(), WardStreak.decode("xyz\n1\n2"))
        assertEquals("سطر بايظ بيتشال والباقي بيفضل", listOf(5, 7), WardStreak.decode("ward1\n5\nكلام\n7\n"))
        assertEquals("مفيش ملف ⇒ صفر أيام", emptyList<Int>(), WardStreak.decode(null))
    }

    @Test fun theStreakIsCappedAtTheKeepLimit() {
        val many = (1..(WardStreak.KEEP + 50)).toList()
        val kept = WardStreak.mark(many, WardStreak.KEEP + 51)
        assertEquals(WardStreak.KEEP, kept.size)
        assertEquals(WardStreak.KEEP, WardStreak.view(kept, WardStreak.KEEP + 51).streak)
    }
}
