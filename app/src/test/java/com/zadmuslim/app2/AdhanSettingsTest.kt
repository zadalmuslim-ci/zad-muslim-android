/* © زاد المسلم · 2026 */
package com.zadmuslim.app2

import android.app.AlarmManager
import android.content.Context
import androidx.activity.ComponentActivity
import androidx.compose.material3.MaterialTheme
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.assertIsOff
import androidx.compose.ui.test.assertIsOn
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.test.performClick
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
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
@Config(sdk = [34], qualifiers = "w400dp-h2400dp-xhdpi")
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
        // 2026-12-13: الرمز هو العقد، والنص العربي عرض في مكان واحد (PrayerAlarms.notifyStateText).
        assertEquals("الحالة لازم تكون PERMISSION_DENIED",
            PrayerAlarms.NotifyState.PERMISSION_DENIED, PrayerAlarms.notifyState(app))
        assertNotEquals("مش OK والإذن مرفوض",
            PrayerAlarms.NotifyState.OK, PrayerAlarms.notifyState(app))
        assertTrue("سطر الحالة لازم يحمل نص الحالة نفسه",
            PrayerAlarms.status(app).contains(PrayerAlarms.notifyStateText(PrayerAlarms.NotifyState.PERMISSION_DENIED)))
        // 2026-12-11: النص بيقول ليه قبل الزرار، والزرار بيدّي على الطلب الحقيقي مش على الإعدادات.
        // النص نفسه مش عقد: اللي بيتأكد إن التحذير ظاهر (تاج) والزرار ظاهر، والرمز هو الحالة.
        rule.onNodeWithTag("adhan_perm_warning").assertExists()
        rule.onNodeWithText("اسمح بالإشعارات", substring = true).assertExists()
    }

    /** الإذن ممنوح ⇒ مفيش تحذير إشعارات، ومفيش زرار بيطلب إذن. */
    @Test fun grantedNotificationsShowsNoNotificationWarning() {
        shadowOf(RuntimeEnvironment.getApplication()).grantPermissions("android.permission.POST_NOTIFICATIONS")
        content()
        rule.waitForIdle()
        assertEquals("الإذن ممنوح ⇒ الحالة OK", PrayerAlarms.NotifyState.OK, PrayerAlarms.notifyState(app))
        assertEquals("مفيش زرار بيطلب إذن الإشعارات", true,
            rule.onAllNodesWithText("اسمح بالإشعارات", substring = true).fetchSemanticsNodes().isEmpty())
    }

    /**
     * اللحظة الطبيعية: المستخدم بيفعّل صلاة وهو مش ممنوح له ⇒ الطلب بيتبعت فعلًا.
     * الخطّاف `NotificationGate.onRequestForTest` بيتسجل قبل ما الطلب يوصل للنظام، عشان الفحص ما يعتمدش
     * على سلوك Robolectric في تسليم نتيجة الإذن.
     */
    @Test fun turningAPrayerOnAsksForTheNotificationPermission() {
        shadowOf(RuntimeEnvironment.getApplication()).denyPermissions("android.permission.POST_NOTIFICATIONS")
        PrayerSettings.save(app, PrayerSettings.DEFAULT.withOn("fajr", false))
        val asked = ArrayList<String>()
        NotificationGate.onRequestForTest = { asked.add(it) }
        try {
            content()
            rule.waitForIdle()
            assertEquals("مفيش طلب قبل ما المستخدم يفعّل", 0, asked.size)
            rule.onNodeWithTag("prayer_on_fajr").assertIsOff().performSemanticsAction(SemanticsActions.OnClick)
            rule.waitForIdle()
            rule.onNodeWithTag("prayer_on_fajr").assertIsOn()
            rule.waitForIdle()
            assertEquals("الطلب لازم يتبعت مرة واحدة", 1, asked.size)
            assertEquals(NotificationGate.PERMISSION, asked[0])
        } finally { NotificationGate.onRequestForTest = null }
    }

    /** والإذن ممنوح ⇒ مفيش طلب لما المستخدم يفعّل صلاة (مفيش إزعاج بلا سبب). */
    @Test fun turningAPrayerOnAsksNothingWhenNotificationsAreGranted() {
        shadowOf(RuntimeEnvironment.getApplication()).grantPermissions("android.permission.POST_NOTIFICATIONS")
        PrayerSettings.save(app, PrayerSettings.DEFAULT.withOn("fajr", false))
        val asked = ArrayList<String>()
        NotificationGate.onRequestForTest = { asked.add(it) }
        try {
            content()
            rule.waitForIdle()
            rule.onNodeWithTag("prayer_on_fajr").assertIsOff().performSemanticsAction(SemanticsActions.OnClick)
            rule.waitForIdle()
            rule.onNodeWithTag("prayer_on_fajr").assertIsOn()
            rule.waitForIdle()
            assertEquals("مفيش طلب والإذن ممنوح", 0, asked.size)
        } finally { NotificationGate.onRequestForTest = null }
    }
}
