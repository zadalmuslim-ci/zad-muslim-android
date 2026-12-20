/* جميع الحقوق محفوظة — دار حمزة للنشر والتوزيع */
/* © زاد المسلم · 2026 */
package com.zadmuslim.app2

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * الساعة اليدوية: دوال نقية بتتقاس على JVM من غير جهاز ولا Compose.
 * اللي هنا هو المنطق اللي الشاشة والمواقيت والتاريخ بيعتمدوا عليه.
 */
class AppClockTest {
    @Test fun rangeIsThreeHoursAndClamps() {
        assertEquals(-180, AppClock.MIN)
        assertEquals(180, AppClock.MAX)
        assertEquals(0, AppClock.DEFAULT)
        assertEquals("فوق المدى بيتقصّ", 180, AppClock.clamp(999))
        assertEquals("تحت المدى بيتقصّ", -180, AppClock.clamp(-999))
        assertEquals("جوّه المدى زي ما هو", 45, AppClock.clamp(45))
        println("CLOCK_RANGE=" + AppClock.MIN + ".." + AppClock.MAX + " default=" + AppClock.DEFAULT)
    }

    @Test fun shiftMovesTheInstantOnly() {
        val base = 1_800_000_000_000L
        assertEquals(base + 3_600_000L, AppClock.shifted(base, 60))
        assertEquals(base - 1_800_000L, AppClock.shifted(base, -30))
        assertEquals("صفر = نفس اللحظة", base, AppClock.shifted(base, 0))
    }

    @Test fun labelReadsAsArabicText() {
        assertEquals("مفيش تعديل يدوي", AppClock.label(0))
        assertEquals("+١ ساعة", AppClock.label(60))
        assertEquals("−١ ساعة", AppClock.label(-60))
        assertEquals("+٣٠ دقيقة", AppClock.label(30))
        assertEquals("−٤٥ دقيقة", AppClock.label(-45))
        assertEquals("+١ ساعة و١٥ دقيقة", AppClock.label(75))
        assertEquals("مفيش تصحيح", AppClock.dayLabel(0))
        assertEquals("+١ يوم", AppClock.dayLabel(1))
        assertEquals("−٢ يوم", AppClock.dayLabel(-2))
        println("CLOCK_LABELS=" + AppClock.label(75) + " | " + AppClock.dayLabel(-2))
    }

    @Test fun clockLabelIsTwentyFourHour() {
        val zone = java.time.ZoneId.systemDefault()
        val noon = java.time.LocalDate.of(2026, 12, 11).atTime(13, 5).atZone(zone).toInstant().toEpochMilli()
        assertEquals("13:05", AppClock.clockLabel(noon))
        val night = java.time.LocalDate.of(2026, 12, 11).atTime(0, 0).atZone(zone).toInstant().toEpochMilli()
        assertEquals("00:00", AppClock.clockLabel(night))
    }

    @Test fun dayCorrectionRangeIsTwoDaysEitherWay() {
        assertEquals(-2, Calendars.GregorianOffset.MIN)
        assertEquals(2, Calendars.GregorianOffset.MAX)
        assertEquals(0, Calendars.GregorianOffset.DEFAULT)
        assertEquals(2, Calendars.GregorianOffset.clamp(9))
        assertEquals(-2, Calendars.GregorianOffset.clamp(-9))
        assertEquals("الهجري لسه من −٢ لـ+٢", 2, Calendars.HijriOffset.clamp(9))
        assertTrue("المدنين مستقلين", Calendars.GregorianOffset.MAX == Calendars.HijriOffset.MAX)
    }
}
