/* جميع الحقوق محفوظة — دار حمزة للنشر والتوزيع */
/* © زاد المسلم · 2026 */
package com.zadmuslim.app2

import android.app.AlarmManager
import android.app.NotificationManager
import android.content.Context
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import java.time.LocalDateTime
import java.time.ZoneId

/**
 * المؤقّت والمنبّه: التسليح بيتحط على AlarmManager بنفس اللحظة المحسوبة، والتنبيه بيطلع عند الإطلاق،
 * والحالة بتفضل بعد «إعادة التشغيل»، والملغي بيتشال. كل رقم مطبوع.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class ClockAlarmsTest {
    private lateinit var ctx: Context
    private val zone: ZoneId = ZoneId.systemDefault()

    @Before fun setUp() {
        ctx = RuntimeEnvironment.getApplication()
        // إشعارات أندرويد ١٣+: من غير المنح، notify() مش بيطلع تنبيه أصلًا.
        shadowOf(ctx as android.app.Application).grantPermissions(android.Manifest.permission.POST_NOTIFICATIONS)
        App.forget(); App.boot(ctx)
        ClockAlarms.forget()
        ClockAlarms.cancel(ctx)
    }

    private fun am(): AlarmManager = ctx.getSystemService(AlarmManager::class.java)

    @Test fun armingATimerSetsTheAlarmOnTheComputedInstant() {
        val now = LocalDateTime.of(2026, 12, 11, 19, 0).atZone(zone).toInstant().toEpochMilli()
        val mode = ClockAlarms.armTimer(ctx, now, 90)
        val saved = ClockAlarms.saved(ctx)
        assertNotNull("لازم يكون محفوظ", saved)
        assertEquals("النوع", ClockAlarms.KIND_TIMER, saved?.kind)
        assertEquals("اللحظة", now + 90_000L, saved?.fireAt)
        val next = shadowOf(am()).nextScheduledAlarm
        assertNotNull("مفيش منبّه مسلّح", next)
        assertEquals("لحظة المنبّه", now + 90_000L, next.triggerAtTime)
        println("CLOCK_ARM mode=" + mode + " kind=" + saved?.kind + " fireAt=" + saved?.fireAt + " alarm=" + next.triggerAtTime)
    }

    @Test fun theStateSurvivesAProcessRestart() {
        val now = LocalDateTime.of(2026, 12, 11, 19, 0).atZone(zone).toInstant().toEpochMilli()
        ClockAlarms.armAlarm(ctx, now, 21, 30)
        ClockAlarms.forget()
        val again = ClockAlarms.saved(ctx)
        assertNotNull("الحالة ضاعت بعد إعادة القراءة", again)
        assertEquals("النوع بعد إعادة القراءة", ClockAlarms.KIND_ALARM, again?.kind)
        val want = LocalDateTime.of(2026, 12, 11, 21, 30).atZone(zone).toInstant().toEpochMilli()
        assertEquals("اللحظة بعد إعادة القراءة", want, again?.fireAt)
        println("CLOCK_PERSIST kind=" + again?.kind + " fireAt=" + again?.fireAt)
    }

    @Test fun firingPostsANotificationAndClearsTheState() {
        val now = LocalDateTime.of(2026, 12, 11, 19, 0).atZone(zone).toInstant().toEpochMilli()
        ClockAlarms.armTimer(ctx, now, 60)
        val before = shadowOf(ctx.getSystemService(NotificationManager::class.java)).size()
        ClockAlarms.onFire(ctx, ClockAlarms.KIND_TIMER, now + 60_000L)
        val after = shadowOf(ctx.getSystemService(NotificationManager::class.java)).size()
        assertEquals("تنبيه واحد", before + 1, after)
        assertNull("الحالة اتشالت بعد الإطلاق", ClockAlarms.saved(ctx))
        println("CLOCK_FIRE notifications=" + before + "->" + after + " cleared=true")
    }

    @Test fun cancellingRemovesBothTheAlarmAndTheSavedState() {
        val now = LocalDateTime.of(2026, 12, 11, 19, 0).atZone(zone).toInstant().toEpochMilli()
        ClockAlarms.armTimer(ctx, now, 600)
        ClockAlarms.cancel(ctx)
        assertNull("الحالة", ClockAlarms.saved(ctx))
        assertNull("المنبّه", shadowOf(am()).nextScheduledAlarm)
        println("CLOCK_CANCEL alarm=null saved=null")
    }

    @Test fun aRestartRearmsWhatIsStillAheadAndDropsWhatPassed() {
        val now = LocalDateTime.of(2026, 12, 11, 19, 0).atZone(zone).toInstant().toEpochMilli()
        ClockAlarms.armTimer(ctx, now, 600)
        ClockAlarms.forget()
        val armed = ClockAlarms.rearm(ctx, now + 60_000L)
        ClockAlarms.cancel(ctx)
        ClockAlarms.armTimer(ctx, now, 60)
        ClockAlarms.forget()
        val expired = ClockAlarms.rearm(ctx, now + 120_000L)
        assertEquals("اللي عدّى بيتشال", "expired", expired)
        assertNull("مفيش محفوظ بعد الانتهاء", ClockAlarms.saved(ctx))
        println("CLOCK_REARM armed=" + armed + " expired=" + expired)
    }

    @Test fun anInvalidDurationIsRejectedWithAReasonAndNothingIsArmed() {
        val now = LocalDateTime.of(2026, 12, 11, 19, 0).atZone(zone).toInstant().toEpochMilli()
        val r = ClockAlarms.armTimer(ctx, now, 0)
        assertTrue("لازم يترفض بسبب", r.startsWith("rejected:"))
        assertNull("مفيش منبّه", shadowOf(am()).nextScheduledAlarm)
        assertNull("مفيش حالة", ClockAlarms.saved(ctx))
        println("CLOCK_REJECT result=" + r)
    }
}
