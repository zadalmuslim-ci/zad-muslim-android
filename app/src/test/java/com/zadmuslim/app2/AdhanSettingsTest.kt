/* © زاد المسلم · 2026 */
package com.zadmuslim.app2

import android.app.AlarmManager
import android.content.Context
import androidx.activity.ComponentActivity
import androidx.compose.material3.MaterialTheme
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config

/**
 * إعدادات الأذان: Robolectric، JVM فقط، ليس جهازًا.
 * المنبّهات تُقرأ من AlarmManager الخاص بالـActivity نفسه الذي رسم الشاشة (Robolectric يعطى نسخة لكل Context).
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], qualifiers = "w400dp-h800dp-xhdpi")
class AdhanSettingsTest {
    @get:Rule val rule = createAndroidComposeRule<ComponentActivity>()
    private lateinit var app: Context

    @Before fun setUp() {
        app = RuntimeEnvironment.getApplication()
        App.forget(); App.boot(app)
        PrayerSettings.forget(); PrayerSettings.save(app, PrayerSettings.DEFAULT)
        AlarmScheduler.forceInexactForTest = false
    }

    private fun ui() = rule.activity as Context
    private fun alarms() = shadowOf(ui().getSystemService(AlarmManager::class.java)).scheduledAlarms
    private fun content() = rule.setContent { MaterialTheme { AdhanSettings(ui()) } }

    /** الشاشة بتحسب وتجدول خمسة فعليًا عند الرسم. */
    @Test fun screenSchedulesFiveOnOpen() {
        content()
        rule.waitForIdle()
        println("SETTINGS_INITIAL alarms=" + alarms().size)
        assertEquals(5, alarms().size)
    }

    @Test fun pickersExistForEveryPrayerWithItsVoice() {
        content()
        rule.waitForIdle()
        for (p in PrayerAlarms.PRAYERS) {
            rule.onNodeWithTag("prayer_on_" + p).assertExists()
            rule.onNodeWithTag("prayer_voice_" + p).assertExists()
            rule.onNodeWithTag("prayer_preview_" + p).assertExists()
        }
        rule.onNodeWithTag("adhan_city").assertExists()
        rule.onNodeWithTag("adhan_method").assertExists()
        rule.onNodeWithTag("adhan_status").assertExists()
    }

    /** الاختيار بيُحفظ وبيغيّر الصوت الفعلي للصلاة (المنطق، مش القائمة المنسدلة). */
    @Test fun voiceChoicePersistsAndReachesTheNotificationChannel() {
        PrayerSettings.save(app, PrayerSettings.DEFAULT.withVoice("fajr", "549a2daa"))
        assertEquals("549a2daa", PrayerSettings.load(app).voiceOf("fajr"))
        assertEquals(PrayerSettings.DEFAULT_VOICE, PrayerSettings.load(app).voiceOf("dhuhr"))
        PrayerAlarms.notifyPrayer(app, "fajr", PrayerSettings.load(app).voiceOf("fajr"))
        val ch = app.getSystemService(android.app.NotificationManager::class.java).getNotificationChannel("adhan_fajr_549a2daa")
        assertTrue("قناة الصوت المختار لازم تكون موجودة", ch != null)
    }

    @Test fun deniedNotificationsShowsRedWarningAndSettingsButton() {
        shadowOf(RuntimeEnvironment.getApplication()).denyPermissions("android.permission.POST_NOTIFICATIONS")
        content()
        rule.waitForIdle()
        rule.onNodeWithTag("adhan_perm_warning").assertExists()
        rule.onNodeWithTag("adhan_perm_button").assertExists()
        assertTrue(PrayerAlarms.status(app).contains("ممنوعة"))
    }
}
