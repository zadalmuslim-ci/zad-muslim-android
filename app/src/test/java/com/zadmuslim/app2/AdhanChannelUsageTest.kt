/* جميع الحقوق محفوظة — دار حمزة للنشر والتوزيع */
/* © زاد المسلم · 2026 */
package com.zadmuslim.app2

import android.app.NotificationManager
import android.content.Context
import android.media.AudioAttributes
import android.os.Build
import androidx.test.core.app.ApplicationProvider
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * 2026-12-11 (قرار المالك: «الأذان لازم يضرب في الصامت»): قناة الإشعار والخدمة كانتا
 * USAGE_NOTIFICATION / USAGE_MEDIA — الاتنين بيتكتموا في الصامت و«عدم الإزعاج»، فالأذان
 * ما كانش بيضرب. السلوك المعلن رجع لـUSAGE_ALARM، والتست ده بيقيس الـusage الفعلي.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class AdhanChannelUsageTest {

    private fun ctx(): Context = ApplicationProvider.getApplicationContext()

    @Test
    fun channelUsageMatchesTheDeclaredBehaviour() {
        val c = ctx()
        val voice = PrayerSettings.DEFAULT_VOICE
        val id = PrayerAlarms.ensureChannel(c, "fajr", voice)

        // الخدمة: الـusage اللي بيتحط على MediaPlayer.
        val attrs = AdhanService.playbackAttributes()
        assertEquals("الخدمة لازم تشغّل الأذان بـUSAGE_ALARM",
            AudioAttributes.USAGE_ALARM, attrs.usage)

        // القناة: صوتها null (مسار واحد)، فالمهم إنها مش USAGE_NOTIFICATION لو حد رجّع لها صوت.
        if (Build.VERSION.SDK_INT >= 26) {
            val nm = c.getSystemService(NotificationManager::class.java)
            val ch = nm.getNotificationChannel(id)
            val chUsage = ch.audioAttributes?.usage
            assertTrue("قناة الأذان ما تكونش USAGE_NOTIFICATION",
                chUsage == null || chUsage == AudioAttributes.USAGE_ALARM)
        }
    }
}
