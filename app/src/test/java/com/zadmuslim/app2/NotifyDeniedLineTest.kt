/* © زاد المسلم · 2026 */
package com.zadmuslim.app2

import android.content.Context
import androidx.activity.ComponentActivity
import androidx.compose.material3.MaterialTheme
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.lifecycle.Lifecycle
import org.junit.Assert.assertEquals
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
 * سطر إذن الإشعارات على الرئيسية (2026-12-12): بيظهر لما الإذن مرفوض، وبيسمّي الإذن بالحرف واللي
 * المستخدم بيخسره، وفيه زرار بيطلب الإذن فعلًا وزرار بيفتح شاشة التطبيق — وبيختفي أول ما الإذن يرجع
 * **بلا إعادة تشغيل** (الحالة بتتقرا كل رسم وعند كل رجوع للتطبيق).
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], qualifiers = "w400dp-h2400dp-xhdpi")
class NotifyDeniedLineTest {
    @get:Rule val rule = createAndroidComposeRule<ComponentActivity>()
    private lateinit var app: Context

    @Before fun setUp() {
        app = RuntimeEnvironment.getApplication()
        App.forget(); App.boot(app)
        PrayerSettings.forget(); PrayerSettings.save(app, PrayerSettings.DEFAULT)
        NotifySilence.forget()
    }

    private fun content() = rule.setContent { MaterialTheme { NotifyDeniedLine() } }

    @Test fun deniedShowsThePermissionByNameTheLossAndBothButtons() {
        shadowOf(RuntimeEnvironment.getApplication()).denyPermissions(NotificationGate.PERMISSION)
        content()
        rule.waitForIdle()
        rule.onNodeWithTag("notify_denied_line").assertExists()
        rule.onNodeWithTag("notify_denied_permission").assertExists()
        rule.onNodeWithTag("notify_denied_lost").assertExists()
        rule.onNodeWithTag("notify_denied_settings").assertExists()
        rule.onNodeWithTag("notify_denied_allow").assertExists()
        rule.onNodeWithText("android.permission.POST_NOTIFICATIONS", substring = true).assertExists()
        rule.onNodeWithText(NotifyPaths.LOSS, substring = true).assertExists()
    }

    /** مسار إعادة الطلب شغّال: الزرار بيبعت طلب الإذن الحقيقي للنظام، مش بيودّي على الإعدادات وبس. */
    @Test fun theAllowButtonAsksTheSystemForThePermission() {
        shadowOf(RuntimeEnvironment.getApplication()).denyPermissions(NotificationGate.PERMISSION)
        val asked = ArrayList<String>()
        NotificationGate.onRequestForTest = { asked.add(it) }
        try {
            content()
            rule.waitForIdle()
            rule.onNodeWithTag("notify_denied_allow").performClick()
            rule.waitForIdle()
            assertEquals("الطلب لازم يتبعت مرة واحدة", 1, asked.size)
            assertEquals(NotificationGate.PERMISSION, asked[0])
        } finally { NotificationGate.onRequestForTest = null }
    }

    @Test fun grantedShowsNoLine() {
        shadowOf(RuntimeEnvironment.getApplication()).grantPermissions(NotificationGate.PERMISSION)
        content()
        rule.waitForIdle()
        assertEquals(
            "الإذن ممنوح ⇒ مفيش سطر",
            0,
            rule.onAllNodesWithTag("notify_denied_line").fetchSemanticsNodes().size,
        )
    }

    /** الشرط الحقيقي: السطر بيختفي أول ما الإذن يرجع، والشاشة شغّالة — من غير إعادة تشغيل. */
    @Test fun lineDisappearsWhenThePermissionComesBack() {
        shadowOf(RuntimeEnvironment.getApplication()).denyPermissions(NotificationGate.PERMISSION)
        content()
        rule.waitForIdle()
        rule.onNodeWithTag("notify_denied_line").assertExists()
        shadowOf(RuntimeEnvironment.getApplication()).grantPermissions(NotificationGate.PERMISSION)
        // المستخدم رجع من إعدادات النظام: ON_RESUME ⇒ الحالة بتتقرا تاني ⇒ السطر بيختفي.
        rule.activityRule.scenario.moveToState(Lifecycle.State.CREATED)
        rule.activityRule.scenario.moveToState(Lifecycle.State.RESUMED)
        rule.waitForIdle()
        assertEquals(
            "الإذن رجع ⇒ السطر لازم يختفي بلا إعادة تشغيل",
            0,
            rule.onAllNodesWithTag("notify_denied_line").fetchSemanticsNodes().size,
        )
    }

    /**
     * السلسلة كاملة، مش الطرفين لوحدهم: مسار **حقيقي** بيتبعت والإذن مقفول (الأذان) ⇒ السطر بيسمّي
     * الأذان بالعربي. ده اللي بيثبت إن المستخدم بيشوف **إيه** اللي ضاع، مش بس إن في سطر.
     */
    @Test fun aRealSilencedAdhanIsNamedOnTheLine() {
        shadowOf(RuntimeEnvironment.getApplication()).denyPermissions(NotificationGate.PERMISSION)
        PrayerAlarms.notifyPrayer(app, "fajr", PrayerSettings.DEFAULT_VOICE)
        content()
        rule.waitForIdle()
        rule.onNodeWithTag("notify_denied_silenced").assertExists()
        rule.onNodeWithText(NotifySilence.line(), substring = true).assertExists()
        assertTrue(
            "السطر لازم يسمّي الأذان: " + NotifySilence.line(),
            NotifySilence.line().contains(NotifyPaths.label(NotifyPaths.ADHAN)),
        )
    }
}
