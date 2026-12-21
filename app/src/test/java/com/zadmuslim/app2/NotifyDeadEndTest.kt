/* © زاد المسلم · 2026 */
package com.zadmuslim.app2

import android.content.Context
import android.provider.Settings
import androidx.activity.ComponentActivity
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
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
 * عيب «الزرار الميت» (2026-12-12): بعد رفض دائم على أندرويد ١٣+ النظام مش بيعرض حوار الإذن تاني،
 * والزرار كان بيفضل ينادي `launch` — يعني إشعارات الصلاة اتقفلت للأبد ومفيش طريق من جوه التطبيق.
 *
 * **ليه محتاجين فلاج «اتسأل مرة»:** `shouldShowRequestPermissionRationale` بترجّع `false` في حالتين
 * مختلفتين: «لسه ما اتسألش» و«رفض دائم». الدالة لوحدها مش بتفرّق، فلازم boolean واحد محفوظ
 * (مش عدّاد) + الدالة. والحالة الحرجة (اتسأل + رفض دائم + `false`) مكتوبة هنا **صراحةً**، مش مستنتجة.
 *
 * الكاناري: لو الزرار رجع ينادي `launch` في حالة الرفض الدائم، عدد الطلبات بيبقى ١ والتست بيفشل.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], qualifiers = "w400dp-h2400dp-xhdpi")
class NotifyDeadEndTest {
    @get:Rule val rule = createAndroidComposeRule<ComponentActivity>()
    private lateinit var app: Context

    @Before fun setUp() {
        app = RuntimeEnvironment.getApplication()
        App.forget(); App.boot(app)
        PrayerSettings.forget(); PrayerSettings.save(app, PrayerSettings.DEFAULT)
        AlarmScheduler.forceInexactForTest = false
        NotifySilence.forget()
        NotificationGate.askedForTest = null
        NotificationGate.rationaleForTest = null
        NotificationGate.forgetAsked(app)
        shadowOf(RuntimeEnvironment.getApplication()).denyPermissions(NotificationGate.PERMISSION)
    }

    @After fun tearDown() {
        NotificationGate.onRequestForTest = null
        NotificationGate.askedForTest = null
        NotificationGate.rationaleForTest = null
    }

    /**
     * جدول الحالات كامل — الأعمدة: (اتسأل؟ · النظام بيسمح بالسؤال؟ · منح؟) ⇒ الخطوة.
     * السطر الرابع هو العيب اللي اتقفل: اتسأل + رفض دائم + `false` ⇒ **إعدادات**، مش طلب ميت.
     */
    @Test fun stepTable() {
        // اتسأل · rationale · منح · sdk ⇒ متوقع
        val rows = listOf(
            Triple(Triple(false, false, true), 34, NotificationGate.Step.NONE),
            Triple(Triple(false, false, false), 34, NotificationGate.Step.REQUEST),
            Triple(Triple(true, true, false), 34, NotificationGate.Step.REQUEST),
            Triple(Triple(true, false, false), 34, NotificationGate.Step.SETTINGS),
            Triple(Triple(true, false, true), 34, NotificationGate.Step.NONE),
            Triple(Triple(false, false, false), 30, NotificationGate.Step.SETTINGS),
        )
        for ((args, sdk, want) in rows) {
            val (asked, rationale, granted) = args
            assertEquals(
                "asked=" + asked + " rationale=" + rationale + " granted=" + granted + " sdk=" + sdk,
                want,
                NotificationGate.step(sdk, granted, asked, rationale),
            )
        }
    }

    /** الفلاج boolean واحد محفوظ، مش عدّاد: بيتكتب مرة، ويفضل `true` مهما اتنادى. */
    @Test fun askedIsOneBooleanNotACounter() {
        assertEquals("قبل أي طلب", false, NotificationGate.askedBefore(app))
        NotificationGate.markAsked(app)
        assertEquals("بعد أول طلب", true, NotificationGate.askedBefore(app))
        NotificationGate.markAsked(app)
        NotificationGate.markAsked(app)
        assertEquals("فضل boolean واحد، مش عدّاد", true, NotificationGate.askedBefore(app))
        NotificationGate.forgetAsked(app)
        assertEquals("بيتصفّر لما يتقال", false, NotificationGate.askedBefore(app))
    }

    /** أول مرة + منح ⇒ `NONE`: مش محتاجين نسأل أصلًا. (بيتأكد من المسار الحقيقي مش من الدالة لوحدها.) */
    @Test fun grantedNeedsNothing() {
        shadowOf(RuntimeEnvironment.getApplication()).grantPermissions(NotificationGate.PERMISSION)
        assertEquals(NotificationGate.Step.NONE, NotificationGate.stepNow(app))
    }

    /**
     * الحالة الحقيقية للرفض الدائم: الإذن مرفوض + **الحوار اتعرض قبل كده** + النظام مش بيسمح بالسؤال.
     * الزرار لازم يفتح شاشة معلومات التطبيق، وميبعتش طلب مش هيعرض حاجة، **وميسجّلش الفلاج**
     * (مسار الإعدادات مش «حوار اتعرض» — تسجيله هناك بيكبّر الفلاج بلا داعي).
     */
    @Test fun permanentDenialOpensSystemSettingsFromTheAdhanScreen() {
        NotificationGate.askedForTest = { true }
        NotificationGate.rationaleForTest = { false }
        val asked = ArrayList<String>()
        NotificationGate.onRequestForTest = { asked.add(it) }
        rule.setContent { MaterialTheme { AdhanSettings(rule.activity) } }
        rule.waitForIdle()
        rule.onNodeWithTag("adhan_perm_button").performClick()
        rule.waitForIdle()
        assertEquals("صفر طلبات: الطلب بعد رفض دائم مش هيعرض حوار", 0, asked.size)
        val started = shadowOf(rule.activity).nextStartedActivity
        assertNotNull("الزرار لازم يفتح شاشة نظام، مش يفضل مكانه", started)
        assertEquals(
            "شاشة معلومات التطبيق",
            Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
            started.action,
        )
        // الفلاج الحقيقي (المخزن) لسه ما اتلمسش: مسار الإعدادات مش حوار.
        NotificationGate.askedForTest = null
        assertEquals("الفلاج مابيتسجلش على مسار الإعدادات", false, NotificationGate.askedBefore(app))
    }

    /** ونفس الحالة على السطر في الرئيسية: زرار الطلب بيختفي ويفضل زرار الإعدادات. */
    @Test fun permanentDenialHidesTheDeadRequestOnTheHomeLine() {
        NotificationGate.askedForTest = { true }
        NotificationGate.rationaleForTest = { false }
        rule.setContent { MaterialTheme { NotifyDeniedLine() } }
        rule.waitForIdle()
        rule.onNodeWithTag("notify_denied_settings").assertExists()
        assertEquals(
            "زرار الطلب مش بيتعرض لما الحوار مش مضمون",
            0,
            rule.onAllNodesWithTag("notify_denied_allow").fetchSemanticsNodes().size,
        )
    }

    /**
     * قرار الوكيل (2026-12-12 — مش قرار محمد: رسالته ١١ ديسمبر «هنفضل بدون صلاحيات زي ما احنا»).
     * صفر صلاحيات موقع/كاميرا/مايك/تخزين؛ الاستثناء الوحيد POST_NOTIFICATIONS لأن أندرويد ١٣+ بيمنع
     * الإشعارات من غيرها ومن غيرها الأذان مش هيضرب.
     * الإذن بيُطلب **مرة واحدة في أول لحظة ليه معنى** — أول فتحة لشاشة المواقيت.
     * التست بيقيس إن الطلب اتبعت فعلًا مرة واحدة، وإن الفلاج اتسجل، وإن اللي بعده بقى إعدادات مش طلب.
     */
    @Test fun openingThePrayerScreenAsksOnceOnly() {
        val asked = ArrayList<String>()
        NotificationGate.onRequestForTest = { asked.add(it) }
        rule.setContent { MaterialTheme { Prayer() } }
        rule.waitForIdle()
        assertEquals("أول فتحة لشاشة المواقيت: طلب واحد", 1, asked.size)
        assertEquals(NotificationGate.PERMISSION, asked[0])
        assertTrue("الحوار اتعرض ⇒ الفلاج اتسجل", NotificationGate.askedBefore(app))
        assertEquals(
            "ولو رفض: الطريق بقى إعدادات النظام مش طلب تاني",
            NotificationGate.Step.SETTINGS,
            NotificationGate.stepNow(app),
        )
    }

    /** مرة واحدة بس: الفلاج المحفوظ بيمنع التكرار حتى لو المستخدم رجع للشاشة تاني. */
    @Test fun thePrayerScreenDoesNotAskTwice() {
        val asked = ArrayList<String>()
        NotificationGate.onRequestForTest = { asked.add(it) }
        var show by mutableStateOf(true)
        rule.setContent { MaterialTheme { if (show) Prayer() } }
        rule.waitForIdle()
        rule.runOnIdle { show = false }
        rule.runOnIdle { show = true }
        rule.waitForIdle()
        assertEquals("لسه طلب واحد — الفلاج بيمنع التكرار", 1, asked.size)
    }

    /** وأول مرة: الحوار لسه مضمون ⇒ الزرار بيطلب فعلًا، و«اتسأل» بيتسجل قبل الطلب. */
    @Test fun firstTimeStillAsksAndRecordsTheAttempt() {
        NotificationGate.rationaleForTest = { false }
        val asked = ArrayList<String>()
        NotificationGate.onRequestForTest = { asked.add(it) }
        rule.setContent { MaterialTheme { NotifyDeniedLine() } }
        rule.waitForIdle()
        rule.onNodeWithTag("notify_denied_allow").performClick()
        rule.waitForIdle()
        assertEquals("الطلب اتبعت مرة", 1, asked.size)
        assertEquals(NotificationGate.PERMISSION, asked[0])
        assertTrue("«اتسأل» اتسجل قبل الطلب", NotificationGate.askedBefore(app))
    }
}
