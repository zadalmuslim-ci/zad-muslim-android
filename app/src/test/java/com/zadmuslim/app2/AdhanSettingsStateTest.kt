/* جميع الحقوق محفوظة — دار حمزة للنشر والتوزيع */
/* © زاد المسلم · 2026 */
package com.zadmuslim.app2

import android.app.AlarmManager
import android.app.NotificationManager
import android.content.Context
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config

/**
 * منطق إعدادات الأذان بلا واجهة: كل أكشن يُختبر مباشرة كما أمر المنسّق.
 * Robolectric، JVM فقط. الصوت نفسه على جهاز: غير مقيس.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [33, 34])
class AdhanSettingsStateTest {
    private lateinit var ctx: Context

    @Before fun setUp() {
        ctx = RuntimeEnvironment.getApplication()
        App.forget(); App.boot(ctx)
        PrayerSettings.forget(); PrayerSettings.save(ctx, PrayerSettings.DEFAULT)
        AlarmScheduler.forceInexactForTest = false
        shadowOf(ctx.getSystemService(AlarmManager::class.java)).scheduledAlarms.clear()
    }

    private fun alarms() = shadowOf(ctx.getSystemService(AlarmManager::class.java)).scheduledAlarms
    private fun times() = alarms().map { it.triggerAtTime }.sorted()
    private fun fresh() = PrayerSettings.let { PrayerSettings.forget(); PrayerSettings.load(ctx) }

    @Test fun togglePrayerFlipsSavesAndReschedules() {
        val st = AdhanSettingsState(ctx)
        assertEquals(5, st.scheduled)
        assertEquals(4, st.togglePrayer("asr"))
        assertFalse(st.s.isOn("asr"))
        assertFalse("لازم تكون اتكتبت على القرص", fresh().isOn("asr"))
        assertEquals(4, alarms().size)
        assertEquals(5, st.togglePrayer("asr"))
        assertTrue(fresh().isOn("asr"))
        assertEquals(5, alarms().size)
        println("STATE_TOGGLE alarms=" + alarms().size)
    }

    @Test fun setVoiceSavesAndReachesTheChannel() {
        val st = AdhanSettingsState(ctx)
        st.setVoice("fajr", "549a2daa")
        assertEquals("549a2daa", fresh().voiceOf("fajr"))
        assertEquals(PrayerSettings.DEFAULT_VOICE, fresh().voiceOf("dhuhr"))
        PrayerAlarms.notifyPrayer(ctx, "fajr", fresh().voiceOf("fajr"))
        assertNotNull(ctx.getSystemService(NotificationManager::class.java).getNotificationChannel("adhan_fajr_549a2daa"))
    }

    @Test fun setCityChangesTheTimesAndKeepsFive() {
        val st = AdhanSettingsState(ctx)
        val cairo = times()
        st.setCity(21.4225, 39.8262)
        val makkah = times()
        println("STATE_CITY cairo=$cairo makkah=$makkah")
        assertEquals(5, alarms().size)
        assertTrue("أوقات مكة لازم تختلف", cairo != makkah)
        assertEquals(21.4225, fresh().lat, 0.0001)
    }

    @Test fun setMethodChangesTheTimes() {
        val st = AdhanSettingsState(ctx)
        val egypt = times()
        st.setMethod("makkah")
        val umm = times()
        println("STATE_METHOD egypt=$egypt umm=$umm")
        assertEquals("makkah", fresh().method)
        assertTrue("طريقة أم القرى لازم تغيّر الأوقات", egypt != umm)
        assertEquals(5, alarms().size)
    }

    @Test fun rearmKeepsFiveAndNoDuplicates() {
        val st = AdhanSettingsState(ctx)
        st.rearm(); st.rearm()
        assertEquals(5, alarms().size)
        assertEquals(5, alarms().map { it.operation }.distinct().size)
    }
}
