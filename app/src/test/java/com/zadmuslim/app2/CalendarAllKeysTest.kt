/* جميع الحقوق محفوظة — دار حمزة للنشر والتوزيع */
/* © زاد المسلم · 2026 */
package com.zadmuslim.app2

import org.junit.Assert.assertTrue
import org.junit.Test
import zadcore.Hijri
import java.time.LocalDate

/** عيب مقيس 2026-12-06: upcoming() كانت بتقرا المفتاح "g" بس، فالهجري والقبطي مكانوش بيظهروا أبدًا. */
class CalendarAllKeysTest {
    private val mini = """
        window.DB=window.DB||{};
        DB.events={
         g:[[1,1,'رأس السنة الميلادية','o','pres']],
         c:[[1,1,'رأس السنة القبطية (النيروز)','o','wiki']],
         h:[[10,1,'عيد الفطر','h','hij'],[12,10,'عيد الأضحى','h','hij']]
        };
    """.trimIndent()

    /** جدول صناعي: نفس الجدول هو المرجع للاتجاهين، فالعكس لازم يطابق. */
    private fun fakeTable() = Hijri.Table(1444780800000L, 1437, IntArray(540) { 30 })

    @Test fun hijriHolidayIsInTheUpcomingList() {
        val up = Calendars.upcoming(mini, LocalDate.of(2026, 12, 6), 30, fakeTable())
        assertTrue("الهجري مش في القائمة: " + up.map { it.name }, up.any { it.source == "hijri" })
        assertTrue("عيد الفطر مش موجود", up.any { it.name == "عيد الفطر" })
    }

    @Test fun copticHolidayIsInTheUpcomingList() {
        val up = Calendars.upcoming(mini, LocalDate.of(2026, 12, 6), 30, fakeTable())
        assertTrue("القبطي مش في القائمة: " + up.map { it.name }, up.any { it.source == "coptic" })
    }

    @Test fun gregorianOfficialStays() {
        val up = Calendars.upcoming(mini, LocalDate.of(2026, 12, 6), 30, fakeTable())
        assertTrue("الميلادي الرسمي اختفى", up.any { it.source == "pres" })
    }

    @Test fun hijriToGregorianRoundTrips() {
        val t = fakeTable()
        val d = LocalDate.of(2027, 3, 10)
        val h = Hijri.g2h(t, d.year, d.monthValue, d.dayOfMonth)!!
        val back = Calendars.h2g(t, h[0], h[1], h[2])
        assertTrue("h2g مش عكس g2h: $d -> ${h.toList()} -> $back", back == d)
    }
}
