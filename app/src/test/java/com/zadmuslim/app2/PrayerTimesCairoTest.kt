/* © زاد المسلم · 2026 */
package com.zadmuslim.app2

import org.junit.Test
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale
import java.util.TimeZone

/** The app's own calculation, Cairo, 2026-12-05, printed so the numbers can be compared with a named reference. */
class PrayerTimesCairoTest {
    @Test
    fun cairoDay() {
        val saved = TimeZone.getDefault()
        val cairo = TimeZone.getTimeZone("Africa/Cairo")
        TimeZone.setDefault(cairo)
        try {
            val cal = Calendar.getInstance(cairo).apply {
                clear(); set(2026, Calendar.DECEMBER, 5, 0, 0, 0); set(Calendar.MILLISECOND, 0)
            }
            val s = PrayerSettings.DEFAULT
            val m = PrayerAlarms.displayFor(cal.timeInMillis, s)
            val f = SimpleDateFormat("HH:mm", Locale.US).apply { timeZone = cairo }
            println("CAIRO_DEFAULTS lat=${s.lat} lng=${s.lng} method=${s.method} keys=${m.keys}")
            for (k in m.keys) println("CAIRO_2026-12-05 $k=${f.format(Date(m.getValue(k)))}")
        } finally {
            TimeZone.setDefault(saved)
        }
    }
}
