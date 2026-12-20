/* جميع الحقوق محفوظة — دار حمزة للنشر والتوزيع */
/* © زاد المسلم · 2026 */
package com.zadmuslim.app2

import java.time.LocalDate
import java.time.ZoneId
import java.util.TimeZone
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Item 14: التوقيت الصيفي المصري بقاعدة القانون (zadcore.EgyptDst) مش بقاعدة بيانات المنطقة الزمنية في الجهاز.
 *
 * اللي بيثبته: الحدود الأربعة (آخر جمعة أبريل · آخر خميس أكتوبر) عند الظهر بالتوقيت المحلي، وإن القاعدة
 * مقصورة على توقيت مصر. اللي مش بيثبته: إن جهاز بقاعدة بيانات قديمة كان بيغلط قبل الإصلاح — ده محتاج
 * جهاز فعلي ومش قابل للمحاكاة على JVM.
 */
class EgyptDstWiringTest {

    private val cairo = TimeZone.getTimeZone("Africa/Cairo")
    private val cairoZone = ZoneId.of("Africa/Cairo")

    /** الظهر المحلي — نفس اللحظة اللي `PrayerAlarms.displayFor` بيقرا عندها الإزاحة. */
    private fun noon(y: Int, m: Int, d: Int): Long =
        LocalDate.of(y, m, d).atTime(12, 0).atZone(cairoZone).toInstant().toEpochMilli()

    @Test fun summerStartsOnTheLastFridayOfApril() {
        assertFalse("٢٣ أبريل = توقيت قياسي", TzOffset.dstActive(cairo, noon(2026, 4, 23)))
        assertTrue("٢٤ أبريل = أول يوم صيفي", TzOffset.dstActive(cairo, noon(2026, 4, 24)))
    }

    @Test fun summerEndsOnTheLastThursdayOfOctober() {
        assertTrue("٢٩ أكتوبر = آخر يوم صيفي", TzOffset.dstActive(cairo, noon(2026, 10, 29)))
        assertFalse("٣٠ أكتوبر = توقيت قياسي", TzOffset.dstActive(cairo, noon(2026, 10, 30)))
    }

    @Test fun theRuleIsForEgyptOnly() {
        assertTrue("القاهرة", TzOffset.isEgypt(TimeZone.getTimeZone("Africa/Cairo")))
        assertTrue("الاسم البديل", TzOffset.isEgypt(TimeZone.getTimeZone("Egypt")))
        assertFalse("لندن مش مصر", TzOffset.isEgypt(TimeZone.getTimeZone("Europe/London")))
    }

    @Test fun winterIsQuietInsideEgypt() {
        for (m in intArrayOf(11, 12, 1, 2, 3)) {
            assertFalse("شهر " + m, TzOffset.dstActive(cairo, noon(2027, m, 15)))
        }
    }
}
