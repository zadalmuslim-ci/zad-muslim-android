/* © زاد المسلم · 2026 */
package com.zadmuslim.app2

import android.app.AlarmManager
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import androidx.test.core.app.ApplicationProvider
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import org.robolectric.shadows.ShadowAlarmManager
import org.robolectric.annotation.Config
import java.io.File

/**
 * 2026-12-11 (قرار الوكيل: `USE_EXACT_ALARM` تفضل): الصلاحية دي مالهاش أي إشارة في مسار كود — أثرها
 * ضمني بالكامل (`canScheduleExactAlarms()` ترجع true بلا منح). التست ده هو الحارس: بيقيس إن المسار
 * الدقيق بيتاخد فعلًا، وإن اللحظة بتتسجل بالظبط، وإن المنبّه لما يوصل بينتج تنبيه الأذان.
 * يوم ما الإعلان يتشال أو المسار يتغير، ده بيقع قبل ما مستخدم يلاحظ أذان متأخر.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class ExactAlarmContractTest {

    private fun ctx(): Context = ApplicationProvider.getApplicationContext()
    private fun am() = shadowOf(ctx().getSystemService(AlarmManager::class.java))

    @Before fun setUp() {
        App.forget(); App.boot(ctx())
        PrayerSettings.forget(); PrayerSettings.save(ctx(), PrayerSettings.DEFAULT)
        MasjidStore.forget()
        AlarmScheduler.forceInexactForTest = false
        AlarmScheduler.exactCheckForTest = null
        // 2026-12-22 (وكيل التستات): `ShadowAlarmManager.setCanScheduleExactAlarms` **ستاتيك**،
        // وقيمته الافتراضية false. يعني نتيجة التست كانت بتعتمد على ما إذا كان كلاس تانى في نفس
        // الـJVM نادى عليها قبله (AlarmSchedulerTest بيناديها true) — عزل مكسور، مش عيب منتج.
        // المانيفست بيعلن USE_EXACT_ALARM (منحة تلقائية على الأجهزة الحقيقية)، فبيئة التست الصح
        // هي «الإذن موجود». القياس نفسه ما اتغيّرش: التست لسه بيثبت إن المسار الدقيق بيتاخد.
        ShadowAlarmManager.setCanScheduleExactAlarms(true)
        am().scheduledAlarms.clear()
        shadowOf(RuntimeEnvironment.getApplication()).grantPermissions("android.permission.POST_NOTIFICATIONS")
    }

    @After fun tearDown() {
        AlarmScheduler.forceInexactForTest = false
        AlarmScheduler.exactCheckForTest = null
    }

    /** المسار الدقيق بيتاخد، واللحظة بتتسجل زي ما هي بالمللي ثانية — مفيش تدوير ولا نافذة. */
    @Test fun theExactPathIsTakenAndTheInstantIsKept() {
        val t = System.currentTimeMillis() + 5 * 60_000L
        val pi = PendingIntent.getBroadcast(ctx(), 7, Intent(ctx(), AlarmReceiver::class.java)
            .setAction(PrayerAlarms.actionFor("fajr")), PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)

        assertEquals("لازم المسار الدقيق", "exact", AlarmScheduler.scheduleOnce(ctx(), t, pi))
        val a = am().scheduledAlarms.single()
        assertEquals("اللحظة بالمللي ثانية", t, a.triggerAtTime)
        assertEquals(AlarmManager.RTC_WAKEUP, a.type)
    }

    /** كاناري: لما الإذن يبقى مرفوض المسار بيبقى غير دقيق — يعني التست اللي فوق مش بيمرّ لوحده. */
    @Test fun withoutTheGrantThePathIsInexact() {
        AlarmScheduler.forceInexactForTest = true
        val pi = PendingIntent.getBroadcast(ctx(), 8, Intent(ctx(), AlarmReceiver::class.java)
            .setAction(PrayerAlarms.actionFor("asr")), PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
        assertEquals("من غير الإذن: غير دقيق", "inexact", AlarmScheduler.scheduleOnce(ctx(), System.currentTimeMillis() + 60_000L, pi))
    }

    /** المنبّه لما يوصل بينتج تنبيه الأذان فعلًا — مش مجرد رقم في AlarmManager. */
    @Test fun whenTheAlarmFiresTheAdhanNotificationAppears() {
        AlarmReceiver().onReceive(ctx(), Intent(ctx(), AlarmReceiver::class.java).setAction(PrayerAlarms.actionFor("dhuhr")))
        val nm = ctx().getSystemService(NotificationManager::class.java)
        assertNotNull("تنبيه الظهر", shadowOf(nm).getNotification(PrayerAlarms.reqOf("dhuhr")))
    }

    /** الإعلان نفسه موجود في المانيفست وفي المصدر الواحد، وسببه مكتوب — مش صلاحية سايبة. */
    @Test fun theDeclarationIsInTheManifestAndInTheSingleSource() {
        val manifest = File("src/main/AndroidManifest.xml").readText()
        assertTrue("المانيفست", manifest.contains("android.permission.USE_EXACT_ALARM"))
        assertTrue("المصدر الواحد", AppPermissions.names.contains("USE_EXACT_ALARM"))
        val decl = AppPermissions.declared.first { it.name == "USE_EXACT_ALARM" }
        assertTrue("السبب لازم يذكر المنبّه الدقيق: " + decl.reason, decl.reason.contains("الثانية"))
        assertTrue("والسبب لازم يذكر وضع التقييد: " + decl.reason, decl.reason.contains("التقييد"))
        // ولازم يكون فيه تعليق في المصدر يشرح الاعتماد — الصلاحية دي أثرها ضمني بالكامل.
        val src = File("src/main/java/com/zadmuslim/app2/AppPermissions.kt").readText()
        assertTrue("تعليق الاعتماد", src.contains("canScheduleExactAlarms") && src.contains("ExactAlarmContractTest"))
    }
}
