/* جميع الحقوق محفوظة — دار حمزة للنشر والتوزيع */
/* © زاد المسلم · 2026 */
package com.zadmuslim.app2

import org.junit.Assert.assertEquals
import org.junit.Test
import zadcore.DataJs
import zadcore.Hijri
import java.time.LocalDate

/**
 * قرار المرجع: **دار الإفتاء المصرية** هي الأصل. والقياس على جدول أم القرى اللي التطبيق شايله بيقول إن
 * الجدول نفسه مطابق للإعلان عند المراسي، فالإزاحة الافتراضية صفر:
 *
 *  | الإعلان الرسمي | الجدول بلا إزاحة |
 *  | ١ محرم ١٤٤٨ = الثلاثاء ١٦ يونيو ٢٠٢٦ (بيان دار الإفتاء ١٥ يونيو) | ١٤٤٨-١-١ ✓ |
 *  | ١ شوال ١٤٤٧ = الجمعة ٢٠ مارس ٢٠٢٦ (بيان ١٩ مارس) | ١٤٤٧-١٠-١ ✓ |
 *  | ٩ ذي الحجة ١٤٤٧ = الثلاثاء ٢٦ مايو ٢٠٢٦ و١٠ه = الأربعاء ٢٧ مايو (بيان ١٧ مايو) | ✓ |
 *  | ١ محرم ١٤٤٧ = الخميس ٢٦ يونيو ٢٠٢٥ | ١٤٤٧-١-١ ✓ |
 *  | ١٢ ربيع الأول ١٤٤٧ = الخميس ٤ سبتمبر ٢٠٢٥ | ١٤٤٧-٣-١٢ ✓ |
 *
 * والاستثناء المقيس: الفطر ١٤٤٦ — الإعلان الاثنين ٣١ مارس ٢٠٢٥، والجدول بيحط ١ شوال = الأحد ٣٠ مارس،
 * فاليوم ٣١ مارس = ٢ شوال في الجدول. الفرق يوم واحد، وده اللي الإزاحة اليدوية موجودة عشانه.
 *
 * **الرقم الغلط اللي كان هنا**: «١٨ يونيو ٢٠٢٦ = ١ محرم» — ده يوم **الإجازة** المعلن في صفحة رئاسة الجمهورية
 * (قرار تأجيل الإجازة)، مش أول الشهر. دار الإفتاء قالت ١٦ يونيو، والجدول متفق معاها.
 */
class HijriOffsetTest {
    private val table by lazy { Hijri.table(DataJs.parse(TestPaths.asset("hijri.js").readText(), "umalqura")) }

    private fun hijriOf(d: LocalDate, offset: Int): String? {
        val s = d.plusDays(Calendars.HijriOffset.clamp(offset).toLong())
        val h = Hijri.g2h(table, s.year, s.monthValue, s.dayOfMonth) ?: return null
        return "${h[0]}-${h[1]}-${h[2]}"
    }

    @Test fun theDefaultOffsetIsZeroAndTheTableAgreesWithDarAlIfta() {
        assertEquals("الافتراضية صفر", 0, Calendars.HijriOffset.DEFAULT)
        assertEquals("١ محرم ١٤٤٨ في ١٦ يونيو ٢٠٢٦", "1448-1-1", hijriOf(LocalDate.of(2026, 6, 16), Calendars.HijriOffset.DEFAULT))
        assertEquals("١ شوال ١٤٤٧ في ٢٠ مارس ٢٠٢٦", "1447-10-1", hijriOf(LocalDate.of(2026, 3, 20), Calendars.HijriOffset.DEFAULT))
        assertEquals("٩ ذي الحجة في ٢٦ مايو ٢٠٢٦", "1447-12-9", hijriOf(LocalDate.of(2026, 5, 26), Calendars.HijriOffset.DEFAULT))
        assertEquals("١٠ ذي الحجة في ٢٧ مايو ٢٠٢٦", "1447-12-10", hijriOf(LocalDate.of(2026, 5, 27), Calendars.HijriOffset.DEFAULT))
        assertEquals("١ محرم ١٤٤٧ في ٢٦ يونيو ٢٠٢٥", "1447-1-1", hijriOf(LocalDate.of(2025, 6, 26), Calendars.HijriOffset.DEFAULT))
        assertEquals("١٢ ربيع الأول في ٤ سبتمبر ٢٠٢٥", "1447-3-12", hijriOf(LocalDate.of(2025, 9, 4), Calendars.HijriOffset.DEFAULT))
    }

    @Test fun theHolidayDayIsNotTheFirstOfTheMonth() {
        // ١٨ يونيو ٢٠٢٦ هو يوم الإجازة المعلن، وتاريخه الهجري ٣ محرم لا ١ محرم.
        assertEquals("٣ محرم في ١٨ يونيو ٢٠٢٦", "1448-1-3", hijriOf(LocalDate.of(2026, 6, 18), 0))
    }

    @Test fun theKnownOneDayGapIsRecordedNotHidden() {
        // الفطر ١٤٤٦: الإعلان ٣١ مارس ٢٠٢٥ = ١ شوال، والجدول بيقول ٢ شوال (١ شوال عنده ٣٠ مارس).
        assertEquals("الجدول بيسبق الإعلان بيوم في ١٤٤٦", "1446-10-2", hijriOf(LocalDate.of(2025, 3, 31), 0))
    }

    @Test fun theOffsetIsClampedToTheAllowedRange() {
        assertEquals(-2, Calendars.HijriOffset.clamp(-9))
        assertEquals(2, Calendars.HijriOffset.clamp(9))
        assertEquals(1, Calendars.HijriOffset.clamp(1))
        // الإزاحة بتتحرك على التاريخ قبل التحويل: ١٦ يونيو + ٢ = ١٨ يونيو = ٣ محرم.
        assertEquals("+9 يتعامل زي +2", "1448-1-3", hijriOf(LocalDate.of(2026, 6, 16), 9))
        assertEquals("−2 على ١٦ يونيو", "1447-12-28", hijriOf(LocalDate.of(2026, 6, 16), -2))
    }
}
