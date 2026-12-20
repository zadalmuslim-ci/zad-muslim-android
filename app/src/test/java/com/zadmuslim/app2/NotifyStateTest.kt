/* جميع الحقوق محفوظة — دار حمزة للنشر والتوزيع */
/* © زاد المسلم · 2026 */
package com.zadmuslim.app2

import android.app.NotificationChannel
import android.app.NotificationManager
import android.content.Context
import androidx.test.core.app.ApplicationProvider
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config

/**
 * 2026-12-11: `canNotify` كان بيقرا **صلاحية** POST_NOTIFICATIONS بس. حالتين تانيين بيخلّوا التنبيه
 * يتشال بصمت: المستخدم قافل إشعارات التطبيق من إعدادات النظام (`areNotificationsEnabled() == false`)،
 * أو بلّك قناة الصلاة نفسها (`getNotificationChannel(id).importance == IMPORTANCE_NONE`).
 * التست بيقيس الحالتين + إن سطر الحالة بيقولهم بصراحة بدل «شغالة».
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class NotifyStateTest {

    private fun ctx(): Context = ApplicationProvider.getApplicationContext()

    @Before fun setUp() {
        App.forget(); App.boot(ctx())
        PrayerSettings.forget(); PrayerSettings.save(ctx(), PrayerSettings.DEFAULT)
        shadowOf(RuntimeEnvironment.getApplication()).grantPermissions("android.permission.POST_NOTIFICATIONS")
    }

    private fun nm() = ctx().getSystemService(NotificationManager::class.java)

    /** الحالة الطبيعية: إذن ممنوح، وقنوات مفتوحة ⇒ OK. */
    @Test fun grantedAndOpenChannelsIsOk() {
        PrayerAlarms.ensureChannel(ctx(), "fajr", PrayerSettings.DEFAULT_VOICE)
        assertEquals("كل حاجة مفتوحة ⇒ OK", PrayerAlarms.NotifyState.OK, PrayerAlarms.notifyState(ctx()))
        assertNull("مفيش صلاة مقفولة", PrayerAlarms.blockedPrayer(ctx(), PrayerSettings.load(ctx())))
    }

    /** إذن ممنوح + التطبيق كله مقفول من النظام ⇒ ممنوع (مش OK). */
    @Test fun notificationsDisabledForAppIsPermissionDenied() {
        // Robolectric 4.13 مفيهاش setNotificationsEnabled على الـshadow؛ الحقل نفسه هو اللي
        // `areNotificationsEnabled()` بيقراه، فبنضبطه مباشرة (متحقَّق من وجود الحقل في shadows-framework 4.13).
        org.robolectric.util.ReflectionHelpers.setField(shadowOf(nm()), "mAreNotificationsEnabled", false)
        assertEquals("قفل الإشعارات من النظام = ممنوع", PrayerAlarms.NotifyState.PERMISSION_DENIED, PrayerAlarms.notifyState(ctx()))
        assertEquals("canNotify لازم تتبع نفس الحالة", false, PrayerAlarms.canNotify(ctx()))
    }

    /** إذن ممنوح لكن قناة الفجر مقفولة ⇒ CHANNEL_BLOCKED، والحالة بتسمّي الصلاة. */
    @Test fun blockedChannelIsReportedAndNamed() {
        val voice = PrayerSettings.DEFAULT_VOICE
        val id = PrayerAlarms.ensureChannel(ctx(), "fajr", voice)
        // ده اللي بيحصل لما المستخدم يقفل القناة من إعدادات النظام: نفس المعرّف بأهمية NONE.
        nm().createNotificationChannel(NotificationChannel(id, "أذان الفجر", NotificationManager.IMPORTANCE_NONE))

        assertTrue("القناة المقفولة لازم تبان", PrayerAlarms.channelBlocked(ctx(), "fajr", voice))
        assertEquals("الحالة = قناة مقفولة", PrayerAlarms.NotifyState.CHANNEL_BLOCKED, PrayerAlarms.notifyState(ctx()))
        assertEquals("والحالة بتسمّي الصلاة المقفولة", "fajr", PrayerAlarms.blockedPrayer(ctx(), PrayerSettings.load(ctx())))
    }

    /** صلاة متوقفة عند المستخدم وقناتها مقفولة ⇒ مش عيب، لأنها مش هتنبّه أصلًا. */
    @Test fun switchedOffPrayerIsNotABlockedChannel() {
        val voice = PrayerSettings.DEFAULT_VOICE
        val s = PrayerSettings.load(ctx())
        val onlyFajrOff = s.withOn("fajr", false)
        PrayerSettings.save(ctx(), onlyFajrOff)
        val id = PrayerAlarms.ensureChannel(ctx(), "fajr", voice)
        nm().createNotificationChannel(NotificationChannel(id, "أذان الفجر", NotificationManager.IMPORTANCE_NONE))
        assertEquals("الفجر متوقف فمش بنشتكي من قناته", PrayerAlarms.NotifyState.OK, PrayerAlarms.notifyState(ctx(), onlyFajrOff))
    }

    /** سطر الحالة ما يقولش «شغالة» وهو مقفول — ده اللي كان بيخدع المستخدم. */
    @Test fun statusTextNeverClaimsWorkingWhenBlocked() {
        val voice = PrayerSettings.DEFAULT_VOICE
        val id = PrayerAlarms.ensureChannel(ctx(), "asr", voice)
        nm().createNotificationChannel(NotificationChannel(id, "أذان العصر", NotificationManager.IMPORTANCE_NONE))
        val st = PrayerAlarms.status(ctx(), 5)
        println("STATUS_BLOCKED=" + st)
        assertNotEquals("الحالة مش شغالة", "الإشعارات شغالة", st.substringAfterLast("· ").trim())
        assertTrue("الحالة بتقول إن قناة العصر مقفولة: " + st, st.contains("مقفولة"))
    }
}
