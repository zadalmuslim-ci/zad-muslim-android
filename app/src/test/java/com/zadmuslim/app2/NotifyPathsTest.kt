/* © زاد المسلم · 2026 */
package com.zadmuslim.app2

import android.app.NotificationManager
import android.content.Context
import android.content.Intent
import androidx.test.core.app.ApplicationProvider
import org.junit.Assert.assertEquals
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
 * 2026-12-12: إذن الإشعارات مرفوض ⇒ **كل** مسار من المسارات السبعة بيقيس حاجتين مع بعض:
 *  ١) صفر إشعارات في النظام (مش «ما رماش استثناء»)،
 *  ٢) حالة التنبيه = `PERMISSION_DENIED` (مش «شغّال» وهو مش شغّال)،
 *  ٣) والمسار سجّل نفسه عشان الرئيسية تقول للمستخدم.
 *
 * التست اللي بيقيس حاجة واحدة بس مش teste: مسار بيسيب إشعار ورا المستخدم وهو مقفول = فشل، ومسار
 * بيقول «مفيش تنبيه» وهو مش عارف السبب = فشل.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class NotifyPathsTest {

    private fun ctx(): Context = ApplicationProvider.getApplicationContext()
    private fun nm() = shadowOf(ctx().getSystemService(NotificationManager::class.java))

    @Before fun setUp() {
        App.forget(); App.boot(ctx())
        PrayerSettings.forget(); PrayerSettings.save(ctx(), PrayerSettings.DEFAULT)
        NotifySilence.forget()
        AlarmScheduler.forceInexactForTest = false
        shadowOf(RuntimeEnvironment.getApplication()).denyPermissions(NotificationGate.PERMISSION)
    }

    /** القياس الموحّد: صفر إشعارات + PERMISSION_DENIED + المسار مسجَّل، في نفس التست. */
    private fun assertSilenced(path: String, fire: () -> Unit) {
        assertEquals("قبل التنبيه: مفيش إشعارات", 0, nm().size())
        fire()
        assertEquals("صفر إشعارات على مسار " + path, 0, nm().size())
        assertEquals(
            "الحالة لازم تكون PERMISSION_DENIED على مسار " + path,
            PrayerAlarms.NotifyState.PERMISSION_DENIED,
            PrayerAlarms.notifyState(ctx()),
        )
        assertTrue("المسار لازم يسجّل نفسه عشان المستخدم يعرف: " + path, NotifySilence.last.contains(path))
    }

    @Test fun adhanExactPathIsSilencedAndReported() = assertSilenced(NotifyPaths.ADHAN) {
        PrayerAlarms.notifyPrayer(ctx(), "fajr", PrayerSettings.DEFAULT_VOICE)
    }

    @Test fun adhanFallbackPathIsSilencedAndReported() = assertSilenced(NotifyPaths.ADHAN_FALLBACK) {
        PrayerAlarms.notifyPrayerFallback(ctx(), "fajr", PrayerSettings.DEFAULT_VOICE)
    }

    @Test fun iqamaPathIsSilencedAndReported() = assertSilenced(NotifyPaths.IQAMA) {
        IqamaAlarms.notifyIqama(ctx(), "fajr")
    }

    @Test fun fridayPathIsSilencedAndReported() = assertSilenced(NotifyPaths.FRIDAY) {
        FridayScheduler.notifyFriday(ctx())
    }

    /** المسار الوحيد اللي كان بلا حارس قبل ٢٠٢٦-١٢-١٢: لازم يكون محروس زي الستة. */
    @Test fun preAdhanPathIsSilencedAndReported() = assertSilenced(NotifyPaths.PRE_ADHAN) {
        val fajr = PrayerTracker.byId("fajr")
        assertNotNull("الفجر لازم يكون في عدّاد الصلوات", fajr)
        AdhanPrefs.setLead(fajr!!, 10)
        assertEquals("التنبيه قبل الأذان مفعّل للتست", 10, AdhanPrefs.lead(fajr))
        PreAdhanNotify.show(ctx(), "fajr")
    }

    @Test fun timerPathIsSilencedAndReported() = assertSilenced(NotifyPaths.TIMER) {
        ClockAlarms.notifyClock(ctx(), ClockAlarms.KIND_TIMER, System.currentTimeMillis())
    }

    @Test fun alarmPathIsSilencedAndReported() = assertSilenced(NotifyPaths.ALARM) {
        ClockAlarms.notifyClock(ctx(), ClockAlarms.KIND_ALARM, System.currentTimeMillis())
    }

    /** الإذن ممنوح ⇒ الإشعار بيوصل، ومفيش مسار بيتسجّل، ومفيش سطر على الرئيسية. */
    @Test fun grantedAdhanNotifiesAndRecordsNothing() {
        shadowOf(RuntimeEnvironment.getApplication()).grantPermissions(NotificationGate.PERMISSION)
        PrayerAlarms.notifyPrayer(ctx(), "fajr", PrayerSettings.DEFAULT_VOICE)
        assertEquals("الإذن ممنوح ⇒ إشعار واحد", 1, nm().size())
        assertTrue("مفيش مسار اتشال", NotifySilence.last.isEmpty())
        assertEquals("ومفيش سطر اتشال", "", NotifySilence.line())
    }

    /** السبعة أسماء موجودة ومختلفة — مسار بيضيع من القايمة بيضيع من التست والبوابة معاه. */
    @Test fun theSevenPathsAreDeclaredOnce() {
        assertEquals("عدد المسارات", 7, NotifyPaths.ALL.size)
        assertEquals("مفيش تكرار", 7, NotifyPaths.ALL.distinct().size)
        assertTrue("كل مسار ليه اسم عربي", NotifyPaths.ALL.all { NotifyPaths.label(it) != it })
        assertTrue("الإذن بالحرف", NotifyPaths.PERMISSION == "android.permission.POST_NOTIFICATIONS")
    }

    /**
     * المسار السابع من **الباب الحقيقي**: البث اللي بيوقّظ التطبيق، مش الدالة لوحدها.
     * المسار ده كان بلا حارس قبل ٢٠٢٦-١٢-١٢، فلازم يتقاس من نفس المدخل اللي النظام بينادي بيه.
     */
    @Test fun preAdhanThroughTheReceiverIsSilencedAndReported() {
        val fajr = PrayerTracker.byId("fajr")
        assertNotNull("الفجر لازم يكون في عدّاد الصلوات", fajr)
        AdhanPrefs.setLead(fajr!!, 10)
        assertEquals("قبل: مفيش إشعارات", 0, nm().size())
        AlarmReceiver().onReceive(ctx(), Intent(PrayerAlarms.actionForPre("fajr")))
        assertEquals("صفر إشعارات من البث", 0, nm().size())
        assertEquals(
            "الحالة من البث = PERMISSION_DENIED",
            PrayerAlarms.NotifyState.PERMISSION_DENIED,
            PrayerAlarms.notifyState(ctx()),
        )
        assertTrue("البث سجّل المسار عشان المستخدم يشوفه", NotifySilence.last.contains(NotifyPaths.PRE_ADHAN))
    }

    /** القياس الموحّد من البث: صفر إشعارات + PERMISSION_DENIED + المسار مسجَّل. */
    private fun assertReceiverSilenced(path: String, action: String, before: () -> Unit = {}) {
        before()
        assertEquals("قبل: مفيش إشعارات", 0, nm().size())
        AlarmReceiver().onReceive(ctx(), Intent(action))
        assertEquals("صفر إشعارات من البث على " + path, 0, nm().size())
        assertEquals(
            "الحالة من البث = PERMISSION_DENIED على " + path,
            PrayerAlarms.NotifyState.PERMISSION_DENIED,
            PrayerAlarms.notifyState(ctx()),
        )
        assertTrue("البث سجّل المسار: " + path, NotifySilence.last.contains(path))
    }

    /** الأذان على المسار الدقيق من البث الحقيقي. */
    @Test fun adhanThroughTheReceiverIsSilencedAndReported() =
        assertReceiverSilenced(NotifyPaths.ADHAN, PrayerAlarms.actionFor("fajr"))

    /** الأذان على المسار البديل (المنبّه الدقيق مرفوض) من البث الحقيقي. */
    @Test fun adhanFallbackThroughTheReceiverIsSilencedAndReported() =
        assertReceiverSilenced(NotifyPaths.ADHAN_FALLBACK, PrayerAlarms.actionFor("fajr")) {
            AlarmScheduler.forceInexactForTest = true
        }

    /** الإقامة من البث الحقيقي. */
    @Test fun iqamaThroughTheReceiverIsSilencedAndReported() =
        assertReceiverSilenced(NotifyPaths.IQAMA, IqamaAlarms.actionFor("fajr"))

    /** تذكير الجمعة من البث الحقيقي. */
    @Test fun fridayThroughTheReceiverIsSilencedAndReported() =
        assertReceiverSilenced(NotifyPaths.FRIDAY, FridayScheduler.ACTION_FRIDAY)

    /** المؤقّت من البث الحقيقي (بمؤقّت مسلَّح فعلًا). */
    @Test fun clockThroughTheReceiverIsSilencedAndReported() =
        assertReceiverSilenced(NotifyPaths.TIMER, ClockAlarms.ACTION) {
            ClockAlarms.armTimer(ctx(), System.currentTimeMillis(), 60)
        }

    /**
     * المنبّه من البث الحقيقي. **الوقت بيتحسب وقت التشغيل** (دلوقتي + ٦٠ دقيقة) مش وقت ثابت:
     * وقت ثابت بيخلّي التست يفشل يوم في السنة (لما اللحظة تعدّي بين التسليح والبث)، وتست بيفشل
     * أحيانًا أسوأ من مفيش تست — اللي بيعيد تشغيله بيشك في نفسه مش في التست.
     */
    @Test fun alarmThroughTheReceiverIsSilencedAndReported() =
        assertReceiverSilenced(NotifyPaths.ALARM, ClockAlarms.ACTION) {
            val now = System.currentTimeMillis()
            val at = java.util.Calendar.getInstance().apply {
                timeInMillis = now
                add(java.util.Calendar.MINUTE, 60)
            }
            ClockAlarms.armAlarm(
                ctx(), now,
                at.get(java.util.Calendar.HOUR_OF_DAY),
                at.get(java.util.Calendar.MINUTE),
            )
            assertEquals("المسلَّح نوعه منبّه", ClockAlarms.KIND_ALARM, ClockAlarms.saved(ctx())?.kind)
        }
}
