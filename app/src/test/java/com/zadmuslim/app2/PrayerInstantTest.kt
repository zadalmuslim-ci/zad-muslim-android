package com.zadmuslim.app2

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate
import java.time.ZoneId

class PrayerInstantTest {
    private val day = LocalDate.of(2026, 7, 1)
    private val zone = ZoneId.of("Africa/Cairo")
    private fun at(h: Double, manualMin: Int = 0): Long? = PrayerAlarms.instantFor(day, h, zone, manualMin)
    private fun ms(d: LocalDate, hh: Int, mm: Int): Long = d.atTime(hh, mm).atZone(zone).toInstant().toEpochMilli()

    @Test fun refused_hours_return_null() {
        assertNull("NaN", at(Double.NaN))
        assertNull("+inf", at(Double.POSITIVE_INFINITY))
        assertNull("negative", at(-0.1))
        assertNull("48.0", at(48.0))
        assertNull("60.0", at(60.0))
    }

    @Test fun same_day_hour_rounds_up_to_the_minute() {
        assertEquals(ms(day, 5, 0), at(5.0))
        assertEquals(ms(day, 13, 0), at(12.9999))
        // 23:59:29.76 ← أول دقيقة عند الوقت أو بعده هي 00:00 من اليوم التالي، مش 23:59.
        assertEquals(ms(day.plusDays(1), 0, 0), at(23.9916))
    }

    /** القاعدة (LIMITS.md §10): الإعلان في أول دقيقة عند الوقت المحسوب أو بعده — أبدًا قبله. */
    @Test fun never_before_the_computed_instant() {
        for (h in listOf(5.0, 5.0703808, 5.0830555, 12.9999, 13.0001, 18.4416, 23.9916, 23.9995, 24.2)) {
            val exact = day.atStartOfDay(zone).toInstant().toEpochMilli() + Math.round(h * 3_600_000.0)
            val got = at(h)!!
            assertTrue("h=" + h + ": الإعلان " + got + " قبل الوقت " + exact, got >= exact)
        }
    }

    /** حالة حدّية: ثانية واحدة قبل الدقيقة، والفرق اللي كان بيطلع مع Math.round. */
    @Test fun one_second_before_the_minute_lands_on_the_next_minute() {
        // 05:04:59 ← 05:05
        assertEquals(ms(day, 5, 5), at(5 + 4.0 / 60 + 59.0 / 3600))
        // 05:04:13 ← 05:05 (كانت 05:04 مع Math.round، أي ١٣ ثانية قبل دخول الوقت)
        assertEquals(ms(day, 5, 5), at(5 + 4.0 / 60 + 13.0 / 3600))
    }

    @Test fun after_midnight_hour_rolls_forward_not_backwards() {
        assertEquals(ms(day.plusDays(1), 0, 0), at(23.9995))
        assertEquals(ms(day.plusDays(1), 0, 12), at(24.2))
        assertEquals(ms(day.plusDays(1), 0, 0), at(24.0))
    }

    @Test fun range_top_rounding_lands_on_day_two() {
        assertEquals(ms(day.plusDays(2), 0, 0), at(47.9999))
    }

    @Test fun manual_offset_shifts_the_instant_only() {
        val base = at(5.0)!!
        assertEquals(base + 30 * 60_000L, at(5.0, 30)!!)
        assertEquals(base - 30 * 60_000L, at(5.0, -30)!!)
    }
}
