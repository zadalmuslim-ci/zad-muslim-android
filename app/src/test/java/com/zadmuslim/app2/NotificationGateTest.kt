/* جميع الحقوق محفوظة — دار حمزة للنشر والتوزيع */
/* © زاد المسلم · 2026 */
package com.zadmuslim.app2

import android.content.Intent
import android.provider.Settings
import androidx.test.core.app.ApplicationProvider
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * إذن الإشعارات: القرار نقي ومقيس، والتنفيذ بيودّي على شاشة إعدادات التطبيق نفسها.
 * Robolectric — JVM فقط، مش جهاز.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class NotificationGateTest {

    @Test fun grantedMeansNothingToDo() {
        assertEquals(NotificationGate.Step.NONE, NotificationGate.step(34, true))
        assertEquals(NotificationGate.Step.NONE, NotificationGate.step(26, true))
    }

    @Test fun android13AndUpAsksTheSystem() {
        // ٣٣ و٣٤ و٣٦: الإذن وقت تشغيل، فالطلب بيتبعت والنظام هو اللي بيقرر يعرض الحوار.
        for (sdk in listOf(33, 34, 35, 36, 37)) {
            assertEquals("sdk=" + sdk, NotificationGate.Step.REQUEST, NotificationGate.step(sdk, false))
        }
    }

    @Test fun belowAndroid13HasNoDialogSoItOpensSettings() {
        for (sdk in listOf(24, 26, 30, 32)) {
            assertEquals("sdk=" + sdk, NotificationGate.Step.SETTINGS, NotificationGate.step(sdk, false))
        }
    }

    @Test fun settingsIntentTargetsThisAppsNotificationPage() {
        val ctx = ApplicationProvider.getApplicationContext<android.content.Context>()
        val i = NotificationGate.settingsIntent(ctx)
        assertEquals(Settings.ACTION_APP_NOTIFICATION_SETTINGS, i.action)
        assertEquals(ctx.packageName, i.getStringExtra(Settings.EXTRA_APP_PACKAGE))
        assertTrue("لازم يفتح من غير Activity", (i.flags and Intent.FLAG_ACTIVITY_NEW_TASK) != 0)
    }
}
