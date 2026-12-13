/* © زاد المسلم · 2026 */
package com.zadmuslim.app2

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Test
import java.time.LocalDate
import java.time.ZoneId

/**
 * حافة `h` في [PrayerAlarms.instantFor] — **قيمة صحيحة أو حالة معلنة، مش استثناء.**
 *
 * 2026-12-13 (مراجعة nemotron، قرار main): الأربع حالات دول كانوا بيفشلوا بطرق مختلفة:
 *   · `h < 0` ⇒ `dayShift` غلط (قسمة Kotlin بتقرّب نحو الصفر) ⇒ `secs` سالب ⇒ `atTime` يرمي.
 *   · `h = 24.5` ⇒ كان بيعدّي بالغلط لـdayShift=1 وباقي موجب، صح بالحظ.
 *   · `h = 23.999999` ⇒ لازم يتقرّب لفوق لنص الليل، مش يرجع ٢٣:٥٩:٥٩.
 *   · `h = 0.0` ⇒ منتصف الليل بالظبط.
 *
 * **أي استثناء في التست ده = FAIL**، وأي `null` على قيمة داخل المدى = FAIL كمان.
 */
class PrayerAlarmEdgeTest {

    private val day: LocalDate = LocalDate.of(2026, 12, 13)
    private val zone: ZoneId = ZoneId.of("Africa/Cairo")

    private fun at(h: Double): Long? = PrayerAlarms.instantFor(day, h, zone, 0)

    @Test fun negativeHourShiftsToThePreviousDayInsteadOfThrowing() {
        val v = at(-0.5)
        assertNotNull("h=-0.5 لازم يبقى لحظة صحيحة، مش null ومش استثناء", v)
        // ‎-0.5 ساعة = ٢٣:٣٠ من اليوم اللي قبله، بنفس المنطقة الزمنية
        val prev = day.minusDays(1).atTime(23, 30).atZone(zone).toInstant().toEpochMilli()
        assertEquals("‎-0.5 ساعة = ٢٣:٣٠ من أمس", prev, v)
    }

    @Test fun hourPastMidnightRollsToTheNextDay() {
        val v = at(24.5)
        assertNotNull(v)
        val next = day.plusDays(1).atTime(0, 30).atZone(zone).toInstant().toEpochMilli()
        assertEquals("٢٤٫٥ ساعة = ٠٠:٣٠ بكرة", next, v)
    }

    @Test fun zeroIsExactMidnight() {
        val v = at(0.0)
        assertNotNull(v)
        assertEquals(day.atStartOfDay(zone).toInstant().toEpochMilli(), v)
    }

    @Test fun justBeforeMidnightRoundsUpToMidnight() {
        val v = at(23.999999)
        assertNotNull(v)
        val nextMidnight = day.plusDays(1).atStartOfDay(zone).toInstant().toEpochMilli()
        assertEquals("٢٣٫٩٩٩٩٩٩ بيتقرّب لفوق لنص الليل (قرار: الإعلان عند الوقت أو بعده)", nextMidnight, v)
    }

    @Test fun outOfRangeIsADeclaredStateNotAnException() {
        // الحالة المعلنة: `null` — صريحة، ومفيش استثناء
        assertNull("h=-24 بالظبط بره المدى المعلن", at(-24.0))
        assertNull("h=48 بره المدى المعلن", at(48.0))
        assertNull("NaN مش وقت", at(Double.NaN))
        assertNull("ما لا نهاية مش وقت", at(Double.POSITIVE_INFINITY))
    }
}
