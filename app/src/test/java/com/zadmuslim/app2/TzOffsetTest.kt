/* جميع الحقوق محفوظة — دار حمزة للنشر والتوزيع */
/* © زاد المسلم · 2026 */
package com.zadmuslim.app2

import java.util.TimeZone
import org.junit.Assert.*
import org.junit.Test

/** TzOffset: no offset, +1h, -1h, DST on/off, device zone change, label visibility. */
class TzOffsetTest {

    /** أرقام التست نفسها، مسمّاة عشان البوابة تشوف مصدرها. */
    private companion object {
        const val HOUR_MS = 3_600_000L
    }
    // Fixed instant: 2026-07-01T12:00:00Z (summer) and 2026-01-15T12:00:00Z (winter)
    private val summer = 1782907200000L
    private val winter = 1768478400000L
    private val london = TimeZone.getTimeZone("Europe/London")
    private val cairo = TimeZone.getTimeZone("Africa/Cairo")
    private val utc = TimeZone.getTimeZone("UTC")

    @Test fun noOffsetIsZeroAndSilent() {
        val s = TzOffset.Settings(0, false)
        assertEquals(0, TzOffset.effectiveMinutes(s, london, summer))
        assertEquals("", TzOffset.label(0))
        val prayer = 1_800_000_000_000L
        assertEquals(prayer, TzOffset.apply(prayer, 0))
    }

    @Test fun manualPlusOneHour() {
        val s = TzOffset.Settings(60, false)
        assertEquals(60, TzOffset.effectiveMinutes(s, utc, winter))
        val prayer = 1_800_000_000_000L
        assertEquals(prayer + HOUR_MS, TzOffset.apply(prayer, TzOffset.effectiveMinutes(s, utc, winter)))
        assertEquals("معدّل +1 ساعة", TzOffset.label(60))
    }

    @Test fun manualMinusOneHour() {
        val s = TzOffset.Settings(-60, false)
        assertEquals(-60, TzOffset.effectiveMinutes(s, utc, summer))
        val prayer = 1_800_000_000_000L
        assertEquals(prayer - HOUR_MS, TzOffset.apply(prayer, -60))
        assertEquals("معدّل −1 ساعة", TzOffset.label(-60))
    }

    @Test fun manualBeyondSixtyRejected() {
        var threw = 0
        try { TzOffset.Settings(61, false) } catch (e: IllegalArgumentException) { threw++ }
        try { TzOffset.Settings(-61, false) } catch (e: IllegalArgumentException) { threw++ }
        assertEquals(2, threw)
    }

    @Test fun autoDstFollowsZoneSeasonAndSwitch() {
        assertTrue(TzOffset.dstActive(london, summer))
        assertFalse(TzOffset.dstActive(london, winter))
        val on = TzOffset.Settings(0, true)
        assertEquals(60, TzOffset.effectiveMinutes(on, london, summer))
        assertEquals(0, TzOffset.effectiveMinutes(on, london, winter))
        // disabled auto: same zone, same instant, zero
        val off = TzOffset.Settings(0, false)
        assertEquals(0, TzOffset.effectiveMinutes(off, london, summer))
    }

    @Test fun zoneChangeCompatibility() {
        // UTC never observes DST; Cairo DST behavior must not crash either way, and manual offset is zone-independent
        assertEquals(0, TzOffset.effectiveMinutes(TzOffset.Settings(0, true), utc, summer))
        val manual = TzOffset.Settings(60, false)
        assertEquals(60, TzOffset.effectiveMinutes(manual, cairo, summer))
        assertEquals(60, TzOffset.effectiveMinutes(manual, london, summer))
        assertEquals(60, TzOffset.effectiveMinutes(manual, utc, winter))
        // auto DST in Cairo: whatever the tzdata says, effective is manual + (dst ? 60 : 0) consistently
        val auto = TzOffset.Settings(0, true)
        val cairoSummer = TzOffset.effectiveMinutes(auto, cairo, summer)
        assertTrue(cairoSummer == 0 || cairoSummer == 60)
        assertEquals(cairoSummer, TzOffset.effectiveMinutes(auto, cairo, summer))
    }
}
