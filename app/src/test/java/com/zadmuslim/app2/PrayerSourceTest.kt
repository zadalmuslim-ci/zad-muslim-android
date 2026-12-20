/* جميع الحقوق محفوظة — دار حمزة للنشر والتوزيع */
/* © زاد المسلم · 2026 */
package com.zadmuslim.app2

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.Calendar

/** V58: the prayer screen and the alarm must come from one computation. Before this, the screen called
 *  PrayerCalc.computeTimes with its own timezone offset and the alarm used PrayerAlarms.timesFor at noon,
 *  so on the day Egypt changes its clocks the two named different minutes. */
class PrayerSourceTest {

    private fun dayStart(y: Int, m: Int, d: Int): Long = Calendar.getInstance().apply {
        clear(); set(y, m - 1, d, 0, 0, 0)
    }.timeInMillis

    @Test fun theAlarmListIsExactlyTheDisplayedListFiltered() {
        val day = dayStart(2026, 4, 24)      // Egypt switches to summer time on the last Friday of April
        val s = PrayerSettings.DEFAULT
        val shown = PrayerAlarms.displayFor(day, s)
        val armed = PrayerAlarms.timesFor(day, s)
        assertEquals(PrayerAlarms.PRAYERS.toSet(), armed.keys.toSet())
        for (k in armed.keys) assertEquals("armed and shown must be the same instant for $k", shown[k], armed[k])
        assertTrue("the screen shows sunrise, the alarm never arms it", "shurouq" in shown.keys)
        println("V58 day=2026-04-24 shown=${shown.keys} armed=${armed.keys}")
    }

    @Test fun changingTheCityMovesBothTogether() {
        val day = dayStart(2026, 6, 15)
        val cairo = PrayerSettings.DEFAULT
        val alex = cairo.withCity(31.2001, 29.9187)
        val a = PrayerAlarms.displayFor(day, cairo)
        val b = PrayerAlarms.displayFor(day, alex)
        val armedA = PrayerAlarms.timesFor(day, cairo)
        val armedB = PrayerAlarms.timesFor(day, alex)
        // The property this test owns is agreement, not distance: whatever the city does to the numbers,
        // the screen row and the armed minute must be the same instant. The city delta is printed, not asserted,
        // because a small coordinate change can round to the same minute and that is not a defect.
        for (k in armedA.keys) assertEquals("cairo: screen and alarm must agree on $k", a[k], armedA[k])
        for (k in armedB.keys) assertEquals("alexandria: screen and alarm must agree on $k", b[k], armedB[k])
        println("V58 fajr cairo=${a["fajr"]} alexandria=${b["fajr"]} deltaMs=${(b["fajr"]!! - a["fajr"]!!)}")
    }

    @Test fun aFarCityMovesTheNumbers() {
        val day = dayStart(2026, 6, 15)
        val cairo = PrayerSettings.DEFAULT
        val aswan = cairo.withCity(24.0889, 32.8998)      // ~6.6 degrees of latitude south of Cairo
        val a = PrayerAlarms.displayFor(day, cairo)
        val b = PrayerAlarms.displayFor(day, aswan)
        println("V58 far fajr cairo=${a["fajr"]} aswan=${b["fajr"]} deltaMs=${b["fajr"]!! - a["fajr"]!!} dhuhrDelta=${b["dhuhr"]!! - a["dhuhr"]!!}")
        assertNotEquals("a city 6.6 degrees away must move the numbers", a["fajr"], b["fajr"])
    }
}
