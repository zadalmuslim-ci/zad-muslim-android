/* © زاد المسلم · 2026 */
package com.zadmuslim.app2

import android.content.Context
import androidx.activity.ComponentActivity
import androidx.compose.material3.MaterialTheme
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithTag
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

/**
 * تثبيت نضيف: **من غير أي `grant` ولا `deny` في التست** — الحالة الافتراضية للنظام هي اللي بتتقاس.
 *
 * على أندرويد ١٣+ إذن الإشعارات بيبدأ **مرفوض** لحد ما المستخدم يمنحه، يعني أول فتحة للتطبيق:
 * `canNotify = false` ⇒ السطر بيظهر **قبل** أي حوار. ده اللي بيمنع الحالة الصامتة اللي العيب كله كان عنها.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], qualifiers = "w400dp-h2400dp-xhdpi")
class NotifyFreshInstallTest {
    @get:Rule val rule = createAndroidComposeRule<ComponentActivity>()
    private lateinit var app: Context

    @Before fun setUp() {
        app = RuntimeEnvironment.getApplication()
        App.forget(); App.boot(app)
        PrayerSettings.forget(); PrayerSettings.save(app, PrayerSettings.DEFAULT)
        NotifySilence.forget()
        NotificationGate.forgetAsked(app)
        NotificationGate.askedForTest = null
        NotificationGate.rationaleForTest = null
    }

    @Test fun freshInstallIsDeniedByDefaultAndShowsTheLineBeforeAnyPrompt() {
        assertEquals("الافتراضي على ١٣+: الإذن مرفوض من غير أي تدخّل", false, PrayerAlarms.canNotify(app))
        rule.setContent { MaterialTheme { NotifyDeniedLine() } }
        rule.waitForIdle()
        rule.onNodeWithTag("notify_denied_line").assertExists()
        assertEquals(
            "ولسه ما اتسألش ⇒ زرار الطلب ظاهر",
            1,
            rule.onAllNodesWithTag("notify_denied_allow").fetchSemanticsNodes().size,
        )
    }
}
