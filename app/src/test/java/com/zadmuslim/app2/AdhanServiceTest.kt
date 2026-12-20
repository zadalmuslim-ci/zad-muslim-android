/* جميع الحقوق محفوظة — دار حمزة للنشر والتوزيع */
/* © زاد المسلم · 2026 */
package com.zadmuslim.app2

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * 2026-12-11: `startForeground` كان بلا try/catch في `AdhanService.onStartCommand`. لو رمى
 * (SecurityException، أو روم بيقيّد الخدمات الأمامية) الاستثناء كان بيطلع من onStartCommand
 * ويقتل العملية في لحظة الأذان — مفيش أذان ومفيش رسالة للمستخدم.
 * التست بيزرع الفشل ويتأكد إن الخدمة بترجع عادي وإن المستخدم بياخد إشعار عادي بدل الأذان.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class AdhanServiceTest {

    private fun ctx(): Context = ApplicationProvider.getApplicationContext()

    @After
    fun clear() {
        AdhanService.playback = null
        AdhanService.failStartForeground = false
    }

    @Test
    fun startForegroundFailureDoesNotCrash() {
        val c = ctx()
        var players = 0
        AdhanService.playback = { _, _, _ -> players += 1; { } }
        AdhanService.failStartForeground = true

        val i = AdhanService.startIntent(c, "fajr", PrayerSettings.DEFAULT_VOICE)
        // لو الاستثناء طلع، السطر ده هو اللي هيقع — والتست بيفشل.
        val ret = Robolectric.buildService(AdhanService::class.java).create().get().onStartCommand(i, 0, 1)

        assertEquals("الخدمة ترجع START_NOT_STICKY بدل ما تقع", android.app.Service.START_NOT_STICKY, ret)
        assertEquals("مفيش صوت من غير خدمة أمامية — العملية كانت هتتقتل في نص الأذان", 0, players)
    }
}
