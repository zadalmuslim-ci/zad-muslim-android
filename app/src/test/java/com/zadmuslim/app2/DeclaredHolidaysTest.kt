/* جميع الحقوق محفوظة — دار حمزة للنشر والتوزيع */
/* © زاد المسلم · 2026 */
package com.zadmuslim.app2

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/**
 * العطلات الرسمية لازم تكون **معلنة** بالتاريخ الميلادي من الإعلان الرسمي، مش محسوبة من الهجري.
 * المصدر: صفحة العطلات الرسمية بموقع رئاسة الجمهورية (قُرئت ٢٠٢٦-١٢-٠٦). السنة اللي ما أعلنتش = «غير معلنة».
 */
class DeclaredHolidaysTest {
    private val js by lazy { TestPaths.asset("holidays_declared.js").readText() }

    @Test fun twoThousandTwentySixIsAnnouncedWithItsOwnDates() {
        val d = Calendars.declared(js, 2026)
        assertEquals("عدد أيام العطلات المعلنة ٢٠٢٦", 21, d.days.size)
        assertEquals("تاريخ الإعلان مسجّل", "2026-12-06", d.announced)
        // الذكرى ٢٥ يناير، والإجازة المعلنة ٢٩ يناير: قرار رئيس مجلس الوزراء رقم ١٩٩ لسنة ٢٠٢٦ (١٨ يناير ٢٠٢٦)
        // نص على أن الخميس ٢٩ يناير إجازة رسمية «بدلًا من يوم الأحد الموافق ٢٥ من شهر يناير».
        assertTrue("الإجازة المعلنة ٢٩ يناير", d.days.any { it.first == 1 && it.second == 29 })
        assertTrue("مفيش إجازة معلنة ٢٥ يناير", d.days.none { it.first == 1 && it.second == 25 })
        // الاسم والسند مكتوبين في الملف نفسه (قرار ١٩٩/٢٠٢٦) — بنتأكد من النص المنشور مش من الاسم بعد التحليل.
        assertTrue("الملف بيسمّى عيد الشرطة", js.contains("عيد الشرطة"))
        assertTrue("الملف بينص إن الإجازة بدل ٢٥ يناير", js.contains("٢٥ يناير"))
        assertTrue("رقم القرار مكتوب", js.contains("١٩٩"))
        assertTrue("عيد الفطر خمسة أيام ١٩–٢٣ مارس", (19..23).all { day -> d.days.any { it.first == 3 && it.second == day } })
        assertTrue("رأس السنة الهجرية ١٨ يونيو", d.days.any { it.first == 6 && it.second == 18 })
    }

    @Test fun anUnannouncedYearIsNotComputed() {
        val d = Calendars.declared(js, 2027)
        assertNull("٢٠٢٧ مش معلنة", d.announced)
        assertEquals("مفيش أيام محسوبة لسنة غير معلنة", 0, d.days.size)
    }

    @Test fun theFileCarriesItsSourceAndReadDate() {
        assertTrue("المصدر مكتوب", js.contains("رئاسة الجمهورية"))
        assertTrue("تاريخ القراءة مكتوب", js.contains("2026-12-06"))
    }
}
