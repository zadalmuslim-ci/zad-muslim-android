/* جميع الحقوق محفوظة — دار حمزة للنشر والتوزيع */
/* © زاد المسلم · 2026 */
package com.zadmuslim.app2

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.os.Build
import androidx.test.core.app.ApplicationProvider
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.Shadows
import org.robolectric.shadows.ShadowAlarmManager

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [33, 34])
class AlarmSchedulerTest {
    private val ctx get() = ApplicationProvider.getApplicationContext<Context>()
    private fun target(): PendingIntent = PendingIntent.getActivity(ctx, 0, Intent(ctx, MainActivity::class.java), PendingIntent.FLAG_IMMUTABLE)

    @Test fun decisionLogicExactOnlyWithGrant() {
        assertTrue(AlarmScheduler.chooseExact(30, null))
        assertTrue(AlarmScheduler.chooseExact(31, true))
        assertFalse(AlarmScheduler.chooseExact(31, false))
        assertFalse(AlarmScheduler.chooseExact(34, null))
    }

    @Test fun grantedPathSchedulesExact() {
        val am = ctx.getSystemService(Context.ALARM_SERVICE) as AlarmManager
        ShadowAlarmManager.setCanScheduleExactAlarms(true)
        val mode = AlarmScheduler.scheduleOnce(ctx, System.currentTimeMillis() + 60000, target())
        assertEquals("exact", mode)
        assertNotNull(Shadows.shadowOf(am).nextScheduledAlarm)
    }

    @Test fun ungrantedPathFallsBackToInexactWithoutCrash() {
        val am = ctx.getSystemService(Context.ALARM_SERVICE) as AlarmManager
        // Robolectric's shadow does not move canScheduleExactAlarms(), so the documented seam is the only way to
        // exercise the refused-grant path. Driving it through the shadow made this test assert a state it never set.
        AlarmScheduler.exactCheckForTest = { false }
        try {
            val mode = AlarmScheduler.scheduleOnce(ctx, System.currentTimeMillis() + 60000, target())
            // canScheduleExactAlarms exists from API 31. Below 31 there is no exact-alarm grant to refuse:
            // setExactAndAllowWhileIdle is always allowed, so the honest expectation there is "exact".
            if (Build.VERSION.SDK_INT < 31) assertEquals("exact", mode) else assertEquals("inexact", mode)
            assertNotNull(Shadows.shadowOf(am).nextScheduledAlarm)
        } finally { AlarmScheduler.exactCheckForTest = null }
    }
}
