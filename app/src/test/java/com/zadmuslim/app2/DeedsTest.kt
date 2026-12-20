/* جميع الحقوق محفوظة — دار حمزة للنشر والتوزيع */
/* © زاد المسلم · 2026 */
package com.zadmuslim.app2.deeds

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.TimeZone

/**
 * تستات المنطق النقي. مفيش أندرويد هنا: بتشتغل على JVM عادي بـ`./gradlew test`.
 * كل رقم متوقع في الملف ده محسوب من التقويم نفسه، مش مأخوذ من تشغيل الكود.
 */
class DeedsTest {

    // ٢٠٢٦-١٢-١١ جمعة، و٢٠٢٦-١٢-٠١ ثلاثاء.
    private val today = DeedCalendar.epochDayOf(2026, 12, 11)   // 20798

    // ============ التقويم ============

    @Test fun epochDayKnownValues() {
        assertEquals(0, DeedCalendar.epochDayOf(1970, 1, 1))
        assertEquals(20788, DeedCalendar.epochDayOf(2026, 12, 1))
        assertEquals(20798, DeedCalendar.epochDayOf(2026, 12, 11))
        assertEquals(11016, DeedCalendar.epochDayOf(2000, 2, 29))
        assertEquals(47541, DeedCalendar.epochDayOf(2100, 3, 1))
    }

    @Test fun civilRoundTripsEveryDay() {
        // من ١٩٧٠ لـ٢٠٣٠: ٢٢٢٨٠ يوم، والعكس لازم يرجّع نفس التاريخ.
        var day = 0
        val end = DeedCalendar.epochDayOf(2030, 12, 31)
        while (day <= end) {
            val c = DeedCalendar.civilOf(day)
            assertEquals("يوم $day", day, DeedCalendar.epochDayOf(c.year, c.month, c.day))
            day++
        }
    }

    @Test fun weekdayIsSundayBased() {
        assertEquals(4, DeedCalendar.weekdayIndex(0))                    // ١٩٧٠-٠١-٠١ خميس
        assertEquals(5, DeedCalendar.weekdayIndex(today))                // جمعة
        assertEquals(2, DeedCalendar.weekdayIndex(DeedCalendar.epochDayOf(2026, 12, 1))) // ثلاثاء
    }

    @Test fun leapYears() {
        assertTrue(DeedCalendar.isLeap(2000))
        assertTrue(DeedCalendar.isLeap(2024))
        assertTrue(!DeedCalendar.isLeap(2100))
        assertTrue(!DeedCalendar.isLeap(2026))
        assertEquals(29, DeedCalendar.daysInMonth(2024, 2))
        assertEquals(28, DeedCalendar.daysInMonth(2026, 2))
    }

    @Test fun monthGridStartsOnSunday() {
        val g = DeedCalendar.monthGrid(2026, 12)      // ١ ديسمبر ثلاثاء → خانتين فاضيتين
        assertEquals(2, g.indexOfFirst { it != null })
        assertEquals(33, g.size)
        assertEquals(1, g[2])
        assertEquals(31, g[32])
        val nov = DeedCalendar.monthGrid(2026, 11)     // ١ نوفمبر أحد → من غير خانات فاضية
        assertEquals(0, nov.indexOfFirst { it != null })
        assertEquals(30, nov.size)
    }

    @Test fun epochDayOfMillisUsesDeviceZone() {
        val cairo = TimeZone.getTimeZone("Africa/Cairo")
        // ٢٠٢٦-١٢-١١ ٠٠:٣٠ القاهرة = ٢٠٢٦-١٢-١٠ ٢٢:٣٠ UTC → اليوم لازم يبقى ١١ مش ١٠.
        val millis = 1_796_941_800_000L
        val z = DeedCalendar.epochDayOfMillis(millis, cairo)
        val utc = DeedCalendar.epochDayOfMillis(millis, TimeZone.getTimeZone("UTC"))
        assertEquals(20798, z)
        assertEquals(20797, utc)
    }

    // ============ التسجيل ============

    @Test fun toggleAddsThenRemoves() {
        val a = DeedLog().toggle(today, Deed.WIRD)
        assertTrue(a.has(today, Deed.WIRD))
        assertEquals(1, a.days.size)
        val b = a.toggle(today, Deed.WIRD)
        assertTrue(!b.has(today, Deed.WIRD))
        assertEquals(0, b.days.size)          // اليوم بيتشال، مش بيفضل صف فاضي
        assertEquals(0, b.mask(today))
    }

    @Test fun twoDeedsSameDayDoNotCollide() {
        val a = DeedLog().toggle(today, Deed.WIRD).toggle(today, Deed.SADAQA)
        assertEquals(1, a.days.size)
        assertTrue(a.has(today, Deed.WIRD))
        assertTrue(a.has(today, Deed.SADAQA))
        assertTrue(!a.has(today, Deed.SAWM))
        assertEquals(listOf(Deed.WIRD, Deed.SADAQA), Deed.of(a.mask(today)))
    }

    @Test fun setExplicitAndResetDay() {
        val a = DeedLog().set(today, Deed.HIFZ, true).set(today, Deed.HIFZ, false)
        assertEquals(0, a.days.size)
        val b = DeedLog().toggle(today, Deed.HIFZ).toggle(today - 1, Deed.SAWM).resetDay(today)
        assertEquals(0, b.mask(today))
        assertEquals(1, b.days.size)
    }

    // ============ السلسلة ============

    @Test fun streakCountsThroughToday() {
        val log = DeedLog()
            .toggle(today, Deed.WIRD).toggle(today - 1, Deed.WIRD).toggle(today - 2, Deed.WIRD)
        assertEquals(3, log.streak(Deed.WIRD, today))
    }

    @Test fun streakSurvivesUnmarkedToday() {
        // النهارده لسه ما اتسجّلش، وأمس و٥ أيام قبله مسجّلين: السلسلة ٢ مش صفر.
        val log = DeedLog().toggle(today - 1, Deed.HIFZ).toggle(today - 2, Deed.HIFZ)
        assertEquals(2, log.streak(Deed.HIFZ, today))
    }

    @Test fun streakBreaksOnGap() {
        val log = DeedLog().toggle(today, Deed.SAWM).toggle(today - 2, Deed.SAWM)
        assertEquals(1, log.streak(Deed.SAWM, today))
        assertEquals(0, log.streak(Deed.SADAQA, today))
    }

    @Test fun bestStreakIsIndependentOfToday() {
        val log = DeedLog()
            .toggle(today - 10, Deed.SADAQA).toggle(today - 9, Deed.SADAQA)
            .toggle(today - 8, Deed.SADAQA).toggle(today - 7, Deed.SADAQA)
            .toggle(today, Deed.SADAQA)
        assertEquals(4, log.bestStreak(Deed.SADAQA))
        assertEquals(1, log.streak(Deed.SADAQA, today))
    }

    // ============ ملخص الشهر ============

    @Test fun monthSummaryCountsOnlyThatMonth() {
        val log = DeedLog()
            .toggle(today, Deed.WIRD).toggle(today - 1, Deed.WIRD).toggle(today - 2, Deed.WIRD)
            .toggle(today, Deed.SADAQA)
            .toggle(DeedCalendar.epochDayOf(2026, 11, 30), Deed.WIRD)   // برّه الشهر
        val s = log.summary(2026, 12)
        assertEquals(3, s.perDeed[Deed.WIRD])
        assertEquals(1, s.perDeed[Deed.SADAQA])
        assertEquals(0, s.perDeed[Deed.SAWM])
        assertEquals(3, s.recordedDays)      // ٩ و١٠ و١١ ديسمبر
        assertEquals(0, s.fullDays)
        assertEquals(3, s.masks.size)
        assertEquals(9, s.masks[11])       // ورد + صدقة = ١ + ٨
    }

    @Test fun fullDayCountsWhenAllFourMarked() {
        val day = DeedCalendar.epochDayOf(2026, 12, 5)
        var log = DeedLog()
        for (d in Deed.ALL) log = log.toggle(day, d)
        val s = log.summary(2026, 12)
        assertEquals(1, s.fullDays)
        assertEquals(4, s.masks[5])
        assertEquals(1, s.perDeed[Deed.HIFZ])
    }

    // ============ الدمج ============

    @Test fun mergeIsUnionAndIdempotent() {
        val a = DeedLog().toggle(today, Deed.WIRD).toggle(today - 1, Deed.SAWM)
        val b = DeedLog().toggle(today, Deed.HIFZ).toggle(today - 5, Deed.SADAQA)
        val m = a.mergedWith(b)
        assertTrue(m.has(today, Deed.WIRD))
        assertTrue(m.has(today, Deed.HIFZ))
        assertTrue(m.has(today - 1, Deed.SAWM))
        assertTrue(m.has(today - 5, Deed.SADAQA))
        assertEquals(3, m.days.size)
        assertEquals(m, m.mergedWith(b))
        assertEquals(m, b.mergedWith(a))      // الدمج ما بيعتمدش على الترتيب
        assertEquals(a, a.mergedWith(DeedLog()))
    }

    // ============ الترميز ============

    @Test fun codecRoundTrip() {
        val log = DeedLog().toggle(today, Deed.WIRD).toggle(today, Deed.SAWM).toggle(today - 3, Deed.HIFZ)
        val text = DeedCodec.encode(log)
        assertEquals("v1;20795=2,20798=5", text)
        assertEquals(log, DeedCodec.decode(text))
    }

    @Test fun codecIsOrderIndependent() {
        val a = DeedLog(linkedMapOf(20798 to 1, 20795 to 2))
        val b = DeedLog(linkedMapOf(20795 to 2, 20798 to 1))
        assertEquals(DeedCodec.encode(a), DeedCodec.encode(b))
    }

    @Test fun codecEmptyLog() {
        assertEquals("v1;", DeedCodec.encode(DeedLog()))
        assertEquals(DeedLog(), DeedCodec.decode("v1;"))
    }

    @Test fun codecRejectsGarbage() {
        assertNull(DeedCodec.decode(null))
        assertNull(DeedCodec.decode(""))
        assertNull(DeedCodec.decode("v2;20798=1"))       // نسخة تانية
        assertNull(DeedCodec.decode("v1;20798"))         // مفيش =
        assertNull(DeedCodec.decode("v1;abc=1"))
        assertNull(DeedCodec.decode("v1;20798=99"))      // بتات برّه الأعمال الأربعة
        assertNotNull(DeedCodec.decode("v1;20798=15"))
    }

    @Test fun backupImportMergesAndNeverErases() {
        val current = DeedLog().toggle(today, Deed.WIRD)
        val payload = DeedCodec.encode(DeedLog().toggle(today, Deed.HIFZ).toggle(today - 2, Deed.SAWM))
        val after = DeedsBackup.import(payload, current)
        assertTrue(after.has(today, Deed.WIRD))
        assertTrue(after.has(today, Deed.HIFZ))
        assertTrue(after.has(today - 2, Deed.SAWM))
        assertEquals(after, DeedsBackup.import(payload, after))       // إعادة الاستيراد بنفس النتيجة
        assertEquals(current, DeedsBackup.import("مش بتاعنا", current)) // حمولة بايظة ما بتمسحش حاجة
        assertEquals(current, DeedsBackup.import(null, current))
        assertEquals("deeds_v1", DeedsBackup.KEY)
    }
}
