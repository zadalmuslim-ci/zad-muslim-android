/* جميع الحقوق محفوظة — دار حمزة للنشر والتوزيع */
/* © زاد المسلم · 2026 */
package com.zadmuslim.app2

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import java.time.LocalDate
import zadcore.Coptic
import zadcore.DataJs
import zadcore.Hijri

/**
 * Item 15: no missing and no doubled days. Hijri months must be 29 or 30 days and cover the table's range with no
 * gap and no repeat; Gregorian months 28 to 31; the Coptic year 12 months of 29 or 30 plus a short thirteenth.
 * Plain JVM, reads the shipped Umm al-Qura table.
 */
class CalendarGapsTest {
    private val table by lazy {
        Hijri.table(DataJs.parse(File("src/main/assets/hijri.js").readText(), "umalqura"))
    }

    @Test fun hijriMonthsAreTwentyNineOrThirty() {
        val bad = table.months.withIndex().filter { it.value != 29 && it.value != 30 }
        assertEquals("months that are neither 29 nor 30: $bad", 0, bad.size)
        assertEquals("month count must be a whole number of years", 0, table.months.size % 12)
        println("HIJRI months=${table.months.size} years=${table.months.size / 12} bad=${bad.size} min=${table.months.min()} max=${table.months.max()}")
    }

    @Test fun hijriCoversEveryDayOnce() {
        // Walk every Gregorian day the table can answer and require the Hijri date to advance by exactly one day.
        val start = LocalDate.of(1900, 1, 1)
        val end = LocalDate.of(2077, 11, 16)
        var prev: IntArray? = null
        var days = 0
        var dup = 0
        var gap = 0
        val bad = ArrayList<String>()
        var d = start
        while (!d.isAfter(end)) {
            val h = Hijri.g2h(table, d.year, d.monthValue, d.dayOfMonth)
            if (h != null) {
                days++
                if (prev != null) {
                    val p = prev!!
                    val same = p.contentEquals(h)
                    if (same) { dup++; if (bad.size < 5) bad.add("dup at $d ${h.toList()}") }
                    // the next Hijri day is either the next day number, or day 1 of the next month
                    val okNext = (h[2] == p[2] + 1) || (h[2] == 1 && (h[1] == p[1] + 1 || (h[1] == 1 && h[0] == p[0] + 1)))
                    if (!okNext) { gap++; if (bad.size < 5) bad.add("gap $d prev=${p.toList()} now=${h.toList()}") }
                }
                prev = h
            }
            d = d.plusDays(1)
        }
        println("HIJRI_WALK days=$days dup=$dup gap=$gap bad=$bad")
        assertEquals("doubled days: $bad", 0, dup)
        assertEquals("missing days: $bad", 0, gap)
        // The Umm al-Qura table the app ships spans 15,946 days (43.6 years, measured by this walk: days=15946
        // dup=0 gap=0). The range that matters is "decades, not a handful of months", so the floor is 40 years.
        assertTrue("the walk must cover a real range", days > 365 * 40)
    }

    @Test fun gregorianAndCopticHaveNoGaps() {
        var gBad = 0
        for (y in 1900..2100) for (m in 1..12) {
            val len = LocalDate.of(y, m, 1).lengthOfMonth()
            if (len !in 28..31) gBad++
        }
        var cBad = 0
        var cDup = 0
        var d = LocalDate.of(1900, 1, 1)
        val seen = HashSet<String>()
        while (d.year <= 2100) {
            val c = Coptic.fromGregorian(d)
            if (c[1] !in 1..13) cBad++
            if (c[1] in 1..12 && c[2] !in 1..30) cBad++
            if (c[1] == 13 && c[2] !in 1..6) cBad++
            if (!seen.add("${c[0]}/${c[1]}/${c[2]}")) cDup++
            val back = Coptic.toGregorian(c[0], c[1], c[2])
            if (back != d) cBad++
            d = d.plusDays(1)
        }
        println("GREG bad=$gBad · COPTIC days=${seen.size} bad=$cBad dup=$cDup")
        assertEquals("Gregorian month lengths", 0, gBad)
        assertEquals("Coptic range or round-trip", 0, cBad)
        assertEquals("Coptic doubled days", 0, cDup)
    }
}
