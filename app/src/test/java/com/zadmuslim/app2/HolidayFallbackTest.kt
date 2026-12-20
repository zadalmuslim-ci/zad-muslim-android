/* جميع الحقوق محفوظة — دار حمزة للنشر والتوزيع */
/* © زاد المسلم · 2026 */
package com.zadmuslim.app2

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate

/**
 * 2026-12-11: لما `holidays_declared.js` يغيب، قسم العطلات في شاشة التقويم كان بيطلع فاضي تمامًا.
 * دلوقتي بيرجع للتواريخ الثابتة في نص القانون (`EgyptHolidays.FIXED`)، وكل صف معلَّم `source = "law"`
 * عشان يبان إنه محسوب مش معلن. والجدول المعلن، لما يكون موجود، بيفضل هو الأول ومش بيتخلط بصفوف القانون.
 */
class HolidayFallbackTest {

    private val today = LocalDate.of(2026, 1, 1)

    @Test fun missingDeclaredTableFallsBackToTheStatutoryDates() {
        val rows = Calendars.upcomingDeclared("", today, 5)
        assertEquals("البديل لازم يرجّع صفوف مش قائمة فاضية", 5, rows.size)
        assertTrue("كل صف لازم يقول إنه من القانون: " + rows.map { it.source }, rows.all { it.source == "law" })
        assertEquals("عيد الميلاد المجيد", rows[0].name)
        assertEquals(LocalDate.of(2026, 1, 7), rows[0].date)
        assertTrue("الترتيب لازم يكون بالأقرب", rows.zipWithNext().all { (a, b) -> a.days <= b.days })
    }

    @Test fun theAnnouncedTableStillWins() {
        val js = "{\"years\":{\"2026\":{\"announced\":\"بيان\",\"days\":[[1,25,\"ثورة ٢٥ يناير وعيد الشرطة\"],[3,20,\"عيد الفطر\"]]}}}"
        val rows = Calendars.upcomingDeclared(js, today, 5)
        assertTrue(rows.isNotEmpty())
        assertTrue("الجدول المعلن مش بيتخلط بصفوف القانون: " + rows.map { it.source }, rows.none { it.source == "law" })
        assertEquals("ثورة ٢٥ يناير وعيد الشرطة", rows[0].name)
    }

    @Test fun aYearWithoutAnnouncementStillShowsTheFixedDates() {
        val js = "{\"years\":{\"2026\":{\"announced\":\"بيان\",\"days\":[[12,25,\"عيد الميلاد\"]]}}}"
        val rows = Calendars.upcomingDeclared(js, LocalDate.of(2026, 12, 26), 5)
        assertTrue("سنة مش معلنة مش معناها قسم فاضي", rows.isNotEmpty())
        assertTrue(rows.any { it.source == "law" })
    }
}
