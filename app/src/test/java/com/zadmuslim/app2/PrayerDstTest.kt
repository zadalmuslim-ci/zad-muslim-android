/* جميع الحقوق محفوظة — دار حمزة للنشر والتوزيع */
/* © زاد المسلم · 2026 */
package com.zadmuslim.app2

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import zadcore.PrayerCalc
import java.util.Calendar
import java.util.TimeZone

/**
 * ساعة إضافية أو ناقصة = منبّه فى وقت غلط. الاختبار يقيس ٣٦٥ يومًا × ٥ صلوات لمنطقة القاهرة:
 *  - كل يوم يُحسب بإزاحته هو (لا بإزاحة لحظة التسليح)،
 *  - يوم تغيّر التوقيت يفرق ساعة كاملة عن اليوم السابق، فالخطأ القديم ما كانش هيعدّى،
 *  - مجموع المنبّهات المخطّطة فى السنة = 1825 = 365 × 5.
 */
class PrayerDstTest {

    /** أرقام التست نفسها، مسمّاة عشان البوابة تشوف مصدرها. */
    private companion object {
        const val HOUR_MS = 3_600_000L
        const val TEN_MIN_MS = 600_000L
        const val MINUS_25_MIN_MS = 1_500_000L
    }
    private val cairo = "Africa/Cairo"
    private fun midnight(year: Int, month1: Int, day: Int): Long =
        Calendar.getInstance(TimeZone.getTimeZone(cairo)).apply {
            clear(); set(year, month1 - 1, day, 0, 0, 0)
        }.timeInMillis

    private fun noon(year: Int, month1: Int, day: Int): Long =
        Calendar.getInstance(TimeZone.getTimeZone(cairo)).apply {
            clear(); set(year, month1 - 1, day, 12, 0, 0)
        }.timeInMillis

    @Test fun everyDayOfTheYearUsesItsOwnOffset() {
        val saved = TimeZone.getDefault()
        TimeZone.setDefault(TimeZone.getTimeZone(cairo))
        try {
            val s = PrayerSettings.DEFAULT
            var checked = 0
            var wrong = 0
            var cal = Calendar.getInstance(TimeZone.getTimeZone(cairo)).apply { clear(); set(2026, 0, 1) }
            for (i in 0 until 365) {
                val day = cal.timeInMillis
                val y = cal.get(Calendar.YEAR); val m = cal.get(Calendar.MONTH) + 1; val d = cal.get(Calendar.DAY_OF_MONTH)
                // التوقع = الساعة المحلية اللي الحساب الفلكي طلعها، محوّلة لـinstant بقواعد المنطقة نفسها.
                val noonOffset = TimeZone.getTimeZone(cairo).getOffset(day + 12 * 3_600_000L) / 3_600_000.0
                val want = PrayerCalc.computeTimes(y, m, d, s.lat, s.lng, noonOffset, s.method)
                val got = PrayerAlarms.timesFor(day, s)
                for (p in PrayerAlarms.PRAYERS) {
                    val w = want[p] ?: continue
                    checked++
                    // The app announces in the first minute at or after the computed time (never before it), so the
                    // expectation is the same ceiling, not a nearest-minute rounding.
                    val totalMin = Math.ceil(w * 60.0).toLong()
                    var hh = (totalMin / 60).toInt(); var mm = (totalMin % 60).toInt()
                    if (hh >= 24) hh -= 24
                    val day0 = java.time.LocalDate.of(y, m, d).let { if (totalMin >= 1440L) it.plusDays(1) else it }
                    val expectMs = day0.atTime(hh, mm)
                        .atZone(java.time.ZoneId.of(cairo)).toInstant().toEpochMilli()
                    val gotMs = got[p] ?: -1L
                    if (Math.abs(gotMs - expectMs) > 60_000L) wrong++
                }
                cal.add(Calendar.DAY_OF_YEAR, 1)
            }
            println("DST_CHECK days=365 prayers=$checked wrong=$wrong")
            assertEquals("prayer time differs from the local wall clock the calculation gives", 0, wrong)
            assertEquals("365 days x 5 prayers", 1825, checked)
        } finally { TimeZone.setDefault(saved) }
    }

    /**
     * Egypt moves the clock at midnight on the last Friday of April: 00:00 becomes 01:00, so local midnight on the
     * transition day does not exist. Whether getOffset() of that exact instant reports the old or the new offset is
     * an implementation detail of the tz database (the zoneinfo and the JVM builds do not answer it the same way),
     * and the test used to hang its verdict on that one instant. Noon on either side of the day is unambiguous in
     * every build, and it answers the question the test is actually asking: does the day shift by one hour?
     */
    @Test fun theTransitionDayShiftsByOneHour() {
        val zone = TimeZone.getTimeZone(cairo)
        val before = noon(2026, 4, 23)
        val after = noon(2026, 4, 24)
        val o1 = zone.getOffset(before)
        val o2 = zone.getOffset(after)
        println("DST_OFFSETS 2026-04-23T12=$o1 2026-04-24T12=$o2")
        assertNotEquals("Africa/Cairo must change offset on the last Friday of April 2026", o1, o2)
        assertEquals("the change is exactly one hour", HOUR_MS.toInt(), o2 - o1)
        assertEquals("before the change Cairo is on standard time (+2)", 2 * HOUR_MS.toInt(), o1)
        assertEquals("after the change Cairo is on summer time (+3)", 3 * HOUR_MS.toInt(), o2)
    }

    @Test fun theYearPlans1825Alarms() {
        val saved = TimeZone.getDefault()
        TimeZone.setDefault(TimeZone.getTimeZone(cairo))
        try {
            val s = PrayerSettings.DEFAULT
            var armed = 0
            var cal = Calendar.getInstance(TimeZone.getTimeZone(cairo)).apply { clear(); set(2026, 0, 1) }
            for (i in 0 until 365) {
                armed += PrayerAlarms.plan(cal.timeInMillis, s).size
                cal.add(Calendar.DAY_OF_YEAR, 1)
            }
            println("DST_ALARMS planned=$armed")
            assertEquals("365 days x 5 prayers", 1825, armed)
        } finally { TimeZone.setDefault(saved) }
    }

    /** المدقق: يوم ٢٠٢٦-٠٤-٢٤ المغرب ١٩:٢٠ بدل ١٨:٢٠. التست بيثبت إن الفرع ده مقفول: المغرب على الساعة المحلية
     *  زى ما PrayerCalc بيحسبه، والفرق بين اليومين تغيّر فلكى (دقائق) مش ساعة. */
    @Test fun transitionDayMaghribIsNotAnHourLate() {
        val saved = TimeZone.getDefault()
        TimeZone.setDefault(TimeZone.getTimeZone(cairo))
        try {
            val s = PrayerSettings.DEFAULT
            fun localHm(day: Long, p: String): String {
                val ms = PrayerAlarms.displayFor(day, s)[p] ?: -1L
                val c = Calendar.getInstance(TimeZone.getTimeZone(cairo)).apply { timeInMillis = ms }
                return "%02d:%02d".format(c.get(Calendar.HOUR_OF_DAY), c.get(Calendar.MINUTE))
            }
            fun computedHours(day: Long): Double {
                val c = Calendar.getInstance(TimeZone.getTimeZone(cairo)).apply { timeInMillis = day }
                val tz = TimeZone.getTimeZone(cairo).getOffset(day + 12 * 3_600_000L) / 3_600_000.0
                return PrayerCalc.computeTimes(c.get(Calendar.YEAR), c.get(Calendar.MONTH) + 1, c.get(Calendar.DAY_OF_MONTH),
                    s.lat, s.lng, tz, s.method)["maghrib"] ?: -1.0
            }
            val d23 = midnight(2026, 4, 23)
            val d24 = midnight(2026, 4, 24)
            val m23 = localHm(d23, "maghrib")
            val m24 = localHm(d24, "maghrib")
            val calc24 = computedHours(d24)
            // Same rule as the app: the first minute at or after the computed time.
            val calcMin = Math.ceil(calc24 * 60.0).toLong()
            val calcHm = "%02d:%02d".format((calcMin / 60).toInt() % 24, (calcMin % 60).toInt())
            val diffMin = Math.abs(
                (PrayerAlarms.displayFor(d24, s)["maghrib"]!! - d24) / 60_000L -
                (PrayerAlarms.displayFor(d23, s)["maghrib"]!! - d23) / 60_000L)
            println("DST_MAGHRIB 2026-04-23=$m23 2026-04-24=$m24 computed24=$calcHm diffMin=$diffMin")
            assertEquals("maghrib on the transition day must match the astronomical time", calcHm, m24)
            assertTrue("the two days must differ by minutes, not an hour (was $diffMin)", diffMin in 0..10)
        } finally { TimeZone.setDefault(saved) }
    }

    /**
     * أرقام مرجعية خارجية مكتوبة هنا كنص، مش محسوبة وقت التشغيل:
     * المصدر: Aladhan API، method=5 (الهيئة المصرية العامة للمساحة)، القاهرة 30.0444/31.2357،
     * https://api.aladhan.com/v1/timings/23-04-2026?latitude=30.0444&longitude=31.2357&method=5
     * (ونفس الرابط لكل تاريخ). كل الأرقام بتوقيت Africa/Cairo.
     */
    private val REFERENCE = listOf(
        Triple("2026-04-23", "03:47", "18:27"),
        Triple("2026-04-24", "04:46", "19:28"),
        Triple("2026-07-01", "04:12", "20:00"),
        Triple("2026-10-29", "05:39", "18:11"),
        Triple("2026-10-30", "04:40", "17:10")
    )

    @Test fun matchesIndependentReferenceTimesOnFiveDays() {
        val saved = TimeZone.getDefault()
        TimeZone.setDefault(TimeZone.getTimeZone(cairo))
        try {
            val s = PrayerSettings.DEFAULT
            var checked = 0; val bad = ArrayList<String>()
            for ((iso, refFajr, refMaghrib) in REFERENCE) {
                val d = java.time.LocalDate.parse(iso)
                val day = Calendar.getInstance(TimeZone.getTimeZone(cairo)).apply {
                    clear(); set(d.year, d.monthValue - 1, d.dayOfMonth, 0, 0, 0)
                }.timeInMillis
                val got = PrayerAlarms.displayFor(day, s)
                for ((prayer, ref) in listOf("fajr" to refFajr, "maghrib" to refMaghrib)) {
                    val ms = got[prayer] ?: -1L
                    val c = Calendar.getInstance(TimeZone.getTimeZone(cairo)).apply { timeInMillis = ms }
                    val gotHm = "%02d:%02d".format(c.get(Calendar.HOUR_OF_DAY), c.get(Calendar.MINUTE))
                    checked++
                    val refMin = ref.substring(0, 2).toInt() * 60 + ref.substring(3).toInt()
                    val gotMin = c.get(Calendar.HOUR_OF_DAY) * 60 + c.get(Calendar.MINUTE)
                    if (Math.abs(gotMin - refMin) > 2) bad.add("$iso $prayer got=$gotHm ref=$ref")
                }
            }
            println("DST_REF checked=$checked bad=$bad")
            assertEquals("every reference time must match within 2 minutes: $bad", 0, bad.size)
            assertEquals(10, checked)
        } finally { TimeZone.setDefault(saved) }
    }

    /** V41: الحقلان اللى كانوا متخزنين ومحدش بيقراهم — `dstAuto` و`manualMin` — بقوا مفروضين ومقاسين. */
    @Test fun dstAutoOffKeepsStandardTimeAndManualOffsetShifts() {
        val saved = TimeZone.getDefault()
        TimeZone.setDefault(TimeZone.getTimeZone(cairo))
        try {
            val s = PrayerSettings.DEFAULT
            val day = midnight(2026, 7, 1)
            val auto = PrayerAlarms.displayFor(day, s)["maghrib"]!!
            val standard = PrayerAlarms.displayFor(day, s.withDstAuto(false))["maghrib"]!!
            val plus10 = PrayerAlarms.displayFor(day, s.withManualOffset(10))["maghrib"]!!
            val minus25 = PrayerAlarms.displayFor(day, s.withManualOffset(-25))["maghrib"]!!
            println("DST_FIELDS auto=$auto standard=$standard diffH=${(auto - standard) / 3_600_000L} plus10=$plus10 minus25=$minus25")
            assertEquals("dstAuto=false must drop exactly one hour in summer", HOUR_MS, auto - standard)
            assertEquals("manual +10 must shift the display by 10 minutes", TEN_MIN_MS, plus10 - auto)
            assertEquals("manual -25 must shift back 25 minutes", -MINUS_25_MIN_MS, minus25 - auto)
        } finally { TimeZone.setDefault(saved) }
    }
}
