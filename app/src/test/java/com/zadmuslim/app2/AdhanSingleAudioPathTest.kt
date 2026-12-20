/* جميع الحقوق محفوظة — دار حمزة للنشر والتوزيع */
/* © زاد المسلم · 2026 */
package com.zadmuslim.app2

import android.app.NotificationManager
import android.content.Context
import android.media.AudioAttributes
import android.os.Build
import androidx.test.core.app.ApplicationProvider
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * 2026-12-11: الأذان كان بيضرب من مسارين في نفس اللحظة — قناة الإشعار (`PrayerAlarms.ensureChannel`)
 * بتشغّل `azan_<voice>`، والخدمة الأمامية (`AdhanService`) بتشغّل نفس الملف بـMediaPlayer.
 * النتيجة: صوتين متراكبين. القرار: مسار واحد بس — الخدمة بتشغّل، والقناة ساكتة.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class AdhanSingleAudioPathTest {

    private fun ctx(): Context = ApplicationProvider.getApplicationContext()

    @After
    fun clear() {
        AdhanService.playback = null
    }

    /** عدد مسارات الصوت اللي بتشتغل فعلًا لما المنبّه بيفتح الأذان: مسار واحد بالظبط. */
    @Test
    fun prayerFireUsesExactlyOnePlayer() {
        val c = ctx()
        // مسار الخدمة: بنحقن مشغّل بديل يعدّ النداءات بدل ما يفتح MediaPlayer حقيقي.
        var players = 0
        AdhanService.playback = { _, _, _ -> players += 1; { } }

        // مسار القناة: نقرا الصوت المعلن على القناة نفسها.
        val voice = PrayerSettings.DEFAULT_VOICE
        val id = PrayerAlarms.ensureChannel(c, "fajr", voice)
        val nm = c.getSystemService(NotificationManager::class.java)
        val ch = if (Build.VERSION.SDK_INT >= 26) nm.getNotificationChannel(id) else null
        val channelSound = ch?.sound

        // نفتح الخدمة بنفس اللي AlarmReceiver بيعمله.
        val i = AdhanService.startIntent(c, "fajr", voice)
        Robolectric.buildService(AdhanService::class.java).create().get().onStartCommand(i, 0, 1)

        assertEquals("مسار صوت واحد بس: الخدمة شغّالة والقناة ساكتة", 1, players)
        assertTrue("قناة الإشعار لازم تكون ساكتة، وإلا الصوت بيتكرر", channelSound == null)
    }
}
