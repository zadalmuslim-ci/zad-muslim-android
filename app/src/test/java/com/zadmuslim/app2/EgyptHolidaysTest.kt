/* جميع الحقوق محفوظة — دار حمزة للنشر والتوزيع */
/* © زاد المسلم · 2026 */
package com.zadmuslim.app2

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import zadcore.DataJs
import zadcore.EgyptHolidays
import zadcore.Hijri
import java.time.LocalDate

/**
 * الجدول المدمج للمتحركة (الفطر/الأضحى/عرفة/محرم) مقابل الجدول الفلكي اللي التطبيق شايله — «مقارنة» مش توليد.
 * كل تاريخ في [EgyptHolidays.OFFICIAL] مأخوذ من بيان دار الإفتاء المصري، والمصدر مكتوب مع الصف.
 *
 * المقيس: كل الصفوف بفرق صفر ما عدا الفطر ١٤٤٦ (الجدول بيسبق الإعلان بيوم)، وهو مسجّل هنا صريح بدل ما يتخفي.
 */
class EgyptHolidaysTest {
    private val table by lazy { Hijri.table(DataJs.parse(TestPaths.asset("hijri.js").readText(), "umalqura")) }

    @Test fun theEmbeddedTableIsComparedWithTheComputedOne() {
        val rows = EgyptHolidays.compare(table, 0)
        assertTrue("المقارنة لازم تغطي ٩ صفوف على الأقل", rows.size >= 9)
        val bad = rows.filter { it.days != 0L }
        for (r in rows) println("HIJRI_CMP ${r.what} official=${r.official} computed=${r.computed} days=${r.days}")
        assertEquals("الصفوف اللي بفرق غير صفر: " + bad.map { it.what + "=" + it.days }, 1, bad.size)
        assertEquals("الاستثناء المعروف هو الفطر ١٤٤٦", "1446 شوال ١", bad[0].what)
        assertEquals("والفرق يوم واحد", -1L, bad[0].days)
        assertEquals("وتاريخ الإعلان ٣١ مارس ٢٠٢٥", LocalDate.of(2025, 3, 31), bad[0].official)
    }

    @Test fun everyOfficialRowCarriesItsSource() {
        assertTrue("مفيش صف بلا مصدر", EgyptHolidays.OFFICIAL.all { it.source.isNotBlank() })
        assertTrue("مفيش صف بلا تاريخ فطر", EgyptHolidays.OFFICIAL.filter { it.fitr != null }.size >= 2)
        assertTrue("مفيش صف بلا تاريخ أضحى", EgyptHolidays.OFFICIAL.filter { it.adha != null }.size >= 2)
    }
}
