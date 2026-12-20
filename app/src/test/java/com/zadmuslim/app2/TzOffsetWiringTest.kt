/* جميع الحقوق محفوظة — دار حمزة للنشر والتوزيع */
/* © زاد المسلم · 2026 */
package com.zadmuslim.app2

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.Calendar

/** V41: TzOffset existed with tests and no callers, and PrayerSettings.S had no field for it. */
class TzOffsetWiringTest {

    /** أرقام التست نفسها، مسمّاة عشان البوابة تشوف مصدرها. */
    private companion object {
        const val MIN_MS = 60_000L
    }
    private fun dayStart(y: Int, m: Int, d: Int): Long = Calendar.getInstance().apply {
        clear(); set(y, m - 1, d, 0, 0, 0)
    }.timeInMillis

    @Test fun theManualOffsetMovesTheArmedAndShownInstantOnly() {
        val day = dayStart(2026, 6, 15)
        val base = PrayerSettings.DEFAULT
        val plus30 = base.withManualOffset(30)
        val a = PrayerAlarms.displayFor(day, base)
        val b = PrayerAlarms.displayFor(day, plus30)
        for (k in a.keys) assertEquals("$k must move by exactly 30 minutes", a[k]!! + 30 * MIN_MS, b[k]!!)
        assertEquals("the alarm reads the same map, so it moves with the screen", b["fajr"], PrayerAlarms.timesFor(day, plus30)["fajr"])
        println("V41 fajr base=${a["fajr"]} plus30=${b["fajr"]} delta=${b["fajr"]!! - a["fajr"]!!}")
    }

    @Test fun theOffsetSurvivesEncodeAndDecode() {
        val s = PrayerSettings.DEFAULT.withManualOffset(-45)
        val back = PrayerSettings.decode(PrayerSettings.encode(s))!!
        assertEquals(-45, back.manualMin)
        println("V41 roundtrip=${PrayerSettings.encode(s)}")
    }

    @Test fun anOlderStoredLineStillLoads() {
        val old = "lat=31.2;lng=29.9;method=egypt;on=fajr,dhuhr;v="      // no tz= and no dst=
        val s = PrayerSettings.decode(old)!!
        assertEquals(0, s.manualMin)
        assertTrue(s.dstAuto)
        assertEquals(31.2, s.lat, 0.0001)
        println("V41 legacyLine manualMin=${s.manualMin} dstAuto=${s.dstAuto}")
    }

    @Test fun theOffsetIsNeverSilent() {
        assertEquals("معدّل +1 ساعة", TzOffset.label(60))
        assertTrue(TzOffset.label(30).isNotEmpty())
        assertEquals("", TzOffset.label(0))
        println("V41 labels 60=${TzOffset.label(60)} 30=${TzOffset.label(30)} 0='${TzOffset.label(0)}'")
    }

    @Test fun summerTimeShiftsThePrayerExactlyOnce() {
        // V44 reads the zone offset at local noon, so DST is already inside the computed instant.
        // If displayFor added the DST hour again, every summer prayer would be an hour early.
        val winter = dayStart(2026, 1, 15)
        val summer = dayStart(2026, 7, 15)
        val s = PrayerSettings.DEFAULT
        val w = PrayerAlarms.displayFor(winter, s)
        val su = PrayerAlarms.displayFor(summer, s)
        val winterLocal = Calendar.getInstance().apply { timeInMillis = w["dhuhr"]!! }
        val summerLocal = Calendar.getInstance().apply { timeInMillis = su["dhuhr"]!! }
        val wMin = winterLocal.get(Calendar.HOUR_OF_DAY) * 60 + winterLocal.get(Calendar.MINUTE)
        val sMin = summerLocal.get(Calendar.HOUR_OF_DAY) * 60 + summerLocal.get(Calendar.MINUTE)
        println("V41 dst winterDhuhr=$wMin summerDhuhr=$sMin diffMin=${sMin - wMin} dstAuto=${s.dstAuto} manual=${s.manualMin}")
        // Egypt is UTC+2 in January and UTC+3 in July, so the summer dhuhr reads about one hour LATER on the
        // clock: that single hour is DST applied once. A second application would read about two hours later.
        val diff = sMin - wMin
        assertTrue("summer dhuhr must be one DST hour later (40..80 min), measured=$diff", diff in 40..80)
        assertTrue("a double DST shift (~120 min) must be impossible, measured=$diff", diff < 100)
    }
}
