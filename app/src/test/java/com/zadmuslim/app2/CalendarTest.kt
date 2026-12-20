/* جميع الحقوق محفوظة — دار حمزة للنشر والتوزيع */
/* © زاد المسلم · 2026 */
package com.zadmuslim.app2

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import zadcore.Coptic
import zadcore.Hijri
import java.io.File
import java.time.LocalDate

/** Item 13: four calendars against a saved reference — Gregorian, Coptic, the Egyptian seasons, and Umm al-Qura Hijri.
 *  Reference: cal_ref_20261205.csv (10 dates) through TestPaths. Robolectric: JVM only, not a device. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [33, 34])
class CalendarTest {
    private val ref by lazy { File(TestPaths.ref("cal_ref_20261205.csv").path) }

    @Test fun fourCalendarsMatchTheReference() {
        org.junit.Assert.assertTrue("reference not present", ref.isFile)
        val rows = ref.readLines().filter { it.isNotBlank() }.drop(1).map { it.split(",") }
        assertEquals("reference rows", 10, rows.size)
        var ok = 0
        val bad = ArrayList<String>()
        for (r in rows) {
            val d = LocalDate.parse(r[0])
            // 1) Gregorian: the reference date itself
            assertEquals("gregorian ${r[0]}", r[0], d.toString()); ok++
            // 2) Coptic
            val c = Coptic.fromGregorian(d)
            if (c[0] == r[1].toInt() && c[1] == r[2].toInt() && c[2] == r[3].toInt()) ok++ else bad.add("coptic ${r[0]} got ${c.toList()} want ${r.subList(1, 4)}")
            // 3) the Egyptian seasons over the Coptic months
            if (Coptic.monthName(c[1]) == r[4] && Coptic.season(c[1]) == r[5]) ok++ else bad.add("season ${r[0]} got ${Coptic.monthName(c[1])}/${Coptic.season(c[1])} want ${r[4]}/${r[5]}")
            // 4) Hijri from the app's own Umm al-Qura table
            val t = Hijri.table(zadcore.DataJs.parse(File("src/main/assets/hijri.js").readText(), "umalqura"))
            val h = Hijri.g2h(t, d.year, d.monthValue, d.dayOfMonth)
            if (h != null && h[0] == r[6].toInt() && h[1] == r[7].toInt() && h[2] == r[8].toInt()) ok++ else bad.add("hijri ${r[0]} got ${h?.toList()} want ${r.subList(6, 9)}")
            // round trip
            assertEquals("round trip ${r[0]}", d, Coptic.toGregorian(c[0], c[1], c[2]))
        }
        println("CAL_CONVERSIONS=$ok OF=${rows.size * 4} BAD=$bad")
        assertEquals("mismatches: $bad", rows.size * 4, ok)
    }

    @Test fun leapBoundaryAndNayrouz() {
        // The Coptic year before a Julian leap year carries six short-month days: 1 Thout 1744 = 12 September 2027.
        assertEquals(LocalDate.of(2027, 9, 12), Coptic.toGregorian(1744, 1, 1))
        assertEquals(LocalDate.of(2026, 9, 11), Coptic.toGregorian(1743, 1, 1))
        assertEquals(6, (Coptic.toGregorian(1744, 1, 1).toEpochDay() - Coptic.toGregorian(1743, 1, 1).toEpochDay()).toInt() - 360)
        // Coptic Christmas is 29 Koiak, and the official holiday table puts it on 7 January.
        assertEquals(LocalDate.of(2027, 1, 7), Coptic.toGregorian(1743, 4, 29))
        println("NAYROUZ_OK COP_XMAS=1743-04-29 -> 2027-01-07")
    }

    @Test fun noDayIsLostOrRepeated() {
        // Walk 1,500 consecutive days and require every Coptic day exactly once.
        val seen = HashSet<String>()
        var d = LocalDate.of(2026, 1, 1)
        repeat(1500) {
            val c = Coptic.fromGregorian(d)
            assertTrue("duplicate ${c.toList()} at $d", seen.add("${c[0]}-${c[1]}-${c[2]}"))
            d = d.plusDays(1)
        }
        assertEquals("distinct coptic days", 1500, seen.size)
        println("COP_NO_DUP=1500")
    }
}
