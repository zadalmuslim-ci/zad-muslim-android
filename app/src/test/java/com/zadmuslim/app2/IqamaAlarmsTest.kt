/* جميع الحقوق محفوظة — دار حمزة للنشر والتوزيع */
/* © زاد المسلم · 2026 */
package com.zadmuslim.app2

import android.app.AlarmManager
import android.content.Context
import androidx.test.core.app.ApplicationProvider
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config

/**
 * 2026-12-11: تنبيه الإقامة — بيتسلّح بس لما يكون فيه فرق معروف، وبيتلغي لما الفرق يتشال.
 * الفحص بيقرا من AlarmManager نفسه (ShadowAlarmManager) مش من كودنا.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class IqamaAlarmsTest {

    private fun ctx(): Context = ApplicationProvider.getApplicationContext()
    private fun am() = shadowOf(ctx().getSystemService(AlarmManager::class.java))

    private fun iqamaActions(): List<String> =
        am().scheduledAlarms.mapNotNull { shadowOf(it.operation).savedIntent.action }
            .filter { it.startsWith(IqamaAlarms.ACTION) }

    @Before fun setUp() {
        App.forget(); App.boot(ctx())
        PrayerSettings.forget(); PrayerSettings.save(ctx(), PrayerSettings.DEFAULT)
        MasjidStore.forget()
        AlarmScheduler.forceInexactForTest = false
        am().scheduledAlarms.clear()
    }

    @After fun tearDown() { MasjidStore.forget() }

    /** مفيش مسجد ⇒ صفر تنبيه إقامة. المستخدم اللي مامسجّلش مسجده بيفضل على ٥ منبّهات زي قبل الميزة. */
    @Test fun withoutAMasjidNoIqamaAlarmIsScheduled() {
        assertEquals(0, IqamaAlarms.armAll(ctx()))
        assertTrue("مفيش تنبيه إقامة: " + iqamaActions(), iqamaActions().isEmpty())
    }

    /** فروق للخمس ⇒ خمس تنبيهات، كل واحد بعد أذانه بالفرق بالظبط. */
    @Test fun fiveOffsetsGiveFiveAlarmsEachAtAdhanPlusOffset() {
        val offs = mapOf("fajr" to 20, "dhuhr" to 14, "asr" to 14, "maghrib" to 6, "isha" to 12)
        MasjidStore.save(ctx(), Masjid("مسجد المحطة", 30.72665, 31.66842, offs))
        val now = AppClock.nowMillis()
        assertEquals(5, IqamaAlarms.armAll(ctx(), now))
        assertEquals(5, iqamaActions().size)

        val adhan = PrayerAlarms.plan(now, PrayerSettings.load(ctx()))
        for ((p, off) in offs) {
            val want = IqamaRules.at(adhan[p]!!, p, off)!!
            val got = am().scheduledAlarms.first { shadowOf(it.operation).savedIntent.action == IqamaAlarms.actionFor(p) }
            assertEquals("وقت إقامة " + p, want, got.triggerAtTime)
        }
    }

    /** صلاة مقفولة أو مسجد اتمسح ⇒ التنبيه بيتلغي في نفس النداء. */
    @Test fun clearingTheMasjidCancelsEveryIqamaAlarm() {
        MasjidStore.save(ctx(), Masjid("م", 30.0, 31.0, mapOf("fajr" to 20, "isha" to 12)))
        assertEquals(2, IqamaAlarms.armAll(ctx()))
        MasjidStore.clear(ctx())
        assertEquals("بعد المسح مفيش تسليح", 0, IqamaAlarms.armAll(ctx()))
        assertTrue("التنبيهات اتلغت", iqamaActions().isEmpty())
    }

    /** تنبيه الإقامة منفصل عن الأذان: أكشن مختلف وطلب مختلف، ومفيش تعارض. */
    @Test fun iqamaAndAdhanUseDifferentActionsAndRequestCodes() {
        for (p in PrayerAlarms.PRAYERS) {
            assertTrue(IqamaAlarms.actionFor(p) != PrayerAlarms.actionFor(p))
            assertTrue("طلب " + p + " مختلف", IqamaAlarms.reqOf(p) != PrayerAlarms.reqOf(p))
            assertEquals(p, IqamaAlarms.prayerOf(IqamaAlarms.actionFor(p)))
        }
        assertEquals("أكشن الأذان مش إقامة", null, IqamaAlarms.prayerOf(PrayerAlarms.actionFor("fajr")))
    }
}
