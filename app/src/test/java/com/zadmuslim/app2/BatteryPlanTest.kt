/* جميع الحقوق محفوظة — دار حمزة للنشر والتوزيع */
/* © زاد المسلم · 2026 */
package com.zadmuslim.app2

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** قرار 2026-12-06: الفحص كان بيعدّي على رقم غلط (١ صلاة/يوم بدل ٥). التستات دي بتحمر لو رجع. */
class BatteryPlanTest {
    @Test fun prayerPlanCountsEveryScheduledPrayer() {
        assertEquals("كل صلاة مجدولة لازم يكون لها صف",
            PrayerAlarms.PRAYERS.size.toDouble(), AlarmPlan.prayerPerDay, 0.0001)
    }

    @Test fun prayerPlanIsFive() {
        assertEquals(5.0, AlarmPlan.prayerPerDay, 0.0001)
    }

    @Test fun everyPrayerRowPointsAtArmAll() {
        val rows = AlarmPlan.rows.filter { it.name in PrayerAlarms.PRAYERS }
        assertEquals("عدد صفوف الصلوات", 5, rows.size)
        assertTrue("مصدر كل صف لازم يكون armAll", rows.all { it.source == "PrayerAlarms.armAll" })
    }

    @Test fun planStaysUnderTheCap() {
        assertTrue("perDay=${AlarmPlan.perDay} > cap=${AlarmPlan.cap}", AlarmPlan.perDay <= AlarmPlan.cap)
        assertTrue("كل المنبّهات لازم تكون one-shot", AlarmPlan.allOneShot)
    }

    @Test fun counterEqualsScheduledPrayers() {
        assertEquals("العدّاد لازم يساوي عدد الصلوات المجدولة",
            AlarmPlan.scheduledPrayers.toDouble(), AlarmPlan.prayerPerDay, 0.0001)
    }

    /** كاناري (قرار 2026-12-07 12:07): عدّاد بيقرا ١ صلاة/يوم والسقف ٥ لازم يوقّع الفحص. */
    @Test fun canaryCounterReadingOneFailsTheCheck() {
        val item = BatteryAudit.run(null, prayerPerDay = 1.0).first { it.name == "bat_prayer_cap" }
        assertFalse("عدّاد ١ صلاة/يوم لازم يفشل الفحص: " + item.value, item.ok)
    }

    @Test fun canaryCounterOverTheCapFailsTheCheck() {
        val item = BatteryAudit.run(null, prayerPerDay = 6.0).first { it.name == "bat_prayer_cap" }
        assertFalse("عدّاد فوق السقف لازم يفشل الفحص: " + item.value, item.ok)
    }

    @Test fun realCounterPassesTheCheck() {
        val item = BatteryAudit.run(null).first { it.name == "bat_prayer_cap" }
        assertTrue("العدّاد الحقيقي لازم يعدّى: " + item.value, item.ok)
    }

    @Test fun capExactRejectsAnyNumberThatIsNotTheScheduledCount() {
        assertTrue(BatteryAudit.capExact(5.0, 5, 5.0))
        assertFalse(BatteryAudit.capExact(1.0, 5, 5.0))
        assertFalse(BatteryAudit.capExact(4.0, 5, 5.0))
        assertFalse(BatteryAudit.capExact(6.0, 5, 5.0))
        assertFalse(BatteryAudit.capExact(5.0, 0, 5.0))
    }

    // ---------- ٢٠٢٦-١٢-١١: مسار المنبّه الدقيق ----------

    /** الإيقاظات الدقيقة = الصلوات فقط. تذكير الجمعة مش محتاج دقة الثانية، فما بياخدش مسار المنبّه الدقيق. */
    @Test fun exactWakesAreExactlyThePrayers() {
        assertEquals("الإيقاظ الدقيق في اليوم", 5.0, AlarmPlan.exactPerDay, 0.0001)
        assertEquals("الإيقاظ غير الدقيق في اليوم (تذكير الجمعة)", 1.0 / 7.0, AlarmPlan.inexactPerDay, 1e-9)
        assertEquals("المجموع ما اتغيّرش", 5.0 + 1.0 / 7.0, AlarmPlan.perDay, 1e-9)
        assertTrue("الفحص لازم يقبل الواقع", AlarmPlan.exactIsOnlyPrayers(AlarmPlan.exactPerDay, AlarmPlan.scheduledPrayers))
        val item = BatteryAudit.run(null).first { it.name == "bat_exact_cap" }
        assertTrue("بند المسار الدقيق لازم يعدّى: " + item.value, item.ok)
    }

    /** كاناري: عدّاد بيقول ٦ إيقاعات دقيقة (زى قبل التغيير) لازم يوقّع الفحص. */
    @Test fun canaryExactCounterIncludingFridayFails() {
        val item = BatteryAudit.run(null, exactPerDay = 5.0 + 1.0 / 7.0).first { it.name == "bat_exact_cap" }
        assertFalse("عدّاد ٦ إيقاعات دقيقة لازم يفشل: " + item.value, item.ok)
        assertFalse(BatteryAudit.exactIsOnlyPrayers(6.0, 5))
        assertFalse(BatteryAudit.exactIsOnlyPrayers(5.0, 0))
        assertFalse(BatteryAudit.exactIsOnlyPrayers(4.0, 5))
    }
}
