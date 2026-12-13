/* © زاد المسلم · 2026 */
package com.zadmuslim.app2

import android.app.AlarmManager
import android.app.NotificationManager
import android.content.Context
import androidx.test.core.app.ApplicationProvider
import org.junit.After
import org.junit.Assert.*
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import java.util.Calendar
import java.util.TimeZone

/**
 * تذكير الأذكار والإشعارات اللطيفة (2026-12-13): البوابة اللي بتقيس إن المفتاح **بيسلّح منبّهًا
 * حقيقيًا**، مش بيخزّن قيمة وبس.
 *
 * العيب اللي الملف ده بيقفله: قبل كده المفتاح كان بيتخزن في [UserData] وما كانش فيه ولا مسار واحد
 * في النظام بيقراه، فالمستخدم بيفتح التذكير وما بييجي حاجة. التستات هنا بتقيس ثلاث حاجات بالترتيب:
 * التسليح (منبّه موجود في AlarmManager)، والوصول (إشعار فعلًا اتبعت)، وإعادة التسليح بعد الوصول.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class RemindersTest {
    private val app: Context get() = ApplicationProvider.getApplicationContext()
    private val am get() = app.getSystemService(Context.ALARM_SERVICE) as AlarmManager
    private val nm get() = app.getSystemService(NotificationManager::class.java)
    private val cairo = TimeZone.getTimeZone("Africa/Cairo")

    private fun millis(y: Int, mo: Int, d: Int, h: Int, mi: Int): Long =
        Calendar.getInstance(cairo).apply {
            clear(); set(y, mo, d, h, mi, 0)
        }.timeInMillis

    @Before fun setUp() {
        App.forget(); App.boot(app)
        NotifySilence.forget()
        Reminders.zone = { cairo }
        Reminders.now = { millis(2026, Calendar.DECEMBER, 13, 9, 0) }
        shadowOf(app).grantPermissions(NotificationGate.PERMISSION)
        Reminders.cancel(app, Reminders.ADHKAR)
        Reminders.cancel(app, Reminders.QUIET)
    }

    @After fun tearDown() {
        Reminders.now = { System.currentTimeMillis() }
        Reminders.zone = { TimeZone.getDefault() }
    }

    // ── منطق نقي ────────────────────────────────────────────────────────────
    @Test fun nextAtIsTodayWhenTheTimeHasNotPassed() {
        val now = millis(2026, Calendar.DECEMBER, 13, 6, 0)
        val at = Reminders.nextAt(7, 0, now, cairo)
        assertEquals(millis(2026, Calendar.DECEMBER, 13, 7, 0), at)
    }

    @Test fun nextAtRollsToTomorrowWhenTheTimePassed() {
        val now = millis(2026, Calendar.DECEMBER, 13, 8, 0)
        val at = Reminders.nextAt(7, 0, now, cairo)
        assertEquals(millis(2026, Calendar.DECEMBER, 14, 7, 0), at)
    }

    @Test fun nextAtIsStrictlyInTheFutureWhenNowIsExactlyTheTime() {
        val now = millis(2026, Calendar.DECEMBER, 13, 7, 0)
        assertTrue(Reminders.nextAt(7, 0, now, cairo) > now)
    }

    @Test fun quietHoursWrapAroundMidnight() {
        assertTrue(Reminders.inQuietHours(23))
        assertTrue(Reminders.inQuietHours(2))
        assertTrue(Reminders.inQuietHours(6))
        assertFalse(Reminders.inQuietHours(7))
        assertFalse(Reminders.inQuietHours(12))
        assertFalse(Reminders.inQuietHours(21))
    }

    // ── التسليح الحقيقي ─────────────────────────────────────────────────────
    @Test fun turningAdhkarOnArmsBothDailyAlarms() {
        val before = shadowOf(am).scheduledAlarms.size
        assertNull(Reminders.set(app, Reminders.ADHKAR, true))
        assertTrue(Reminders.enabled(app, Reminders.ADHKAR))
        assertEquals(before + 2, shadowOf(am).scheduledAlarms.size)
        // الأوقات المسلّحة: ١٩:٠٠ النهاردة (لسه ما جاش) و٧:٠٠ بكرة (فات) — بتوقيت الجهاز.
        val armed = shadowOf(am).scheduledAlarms
            .filter { it.operation?.let { p -> shadowOf(p).savedIntent.action?.startsWith(Reminders.ACTION_PREFIX) == true } == true }
            .map { it.triggerAtTime }.sorted()
        assertEquals(
            listOf(millis(2026, Calendar.DECEMBER, 13, 19, 0), millis(2026, Calendar.DECEMBER, 14, 7, 0)),
            armed,
        )
    }

    @Test fun turningItOffCancelsEveryAlarmAndClearsTheFlag() {
        Reminders.set(app, Reminders.ADHKAR, true)
        assertNull(Reminders.set(app, Reminders.ADHKAR, false))
        assertFalse(Reminders.enabled(app, Reminders.ADHKAR))
        val live = shadowOf(am).scheduledAlarms.filter { it.operation?.let { p -> shadowOf(p).savedIntent.action?.startsWith(Reminders.ACTION_PREFIX) == true } == true }
        assertTrue(live.isEmpty())
    }

    @Test fun refusedPermissionKeepsTheSwitchOffAndSaysWhy() {
        shadowOf(app).denyPermissions(NotificationGate.PERMISSION)
        val before = shadowOf(am).scheduledAlarms.size
        val note = Reminders.set(app, Reminders.ADHKAR, true)
        assertNotNull("المفتاح ما ينفعش يفضل مفتوح من غير إذن", note)
        assertFalse(Reminders.enabled(app, Reminders.ADHKAR))
        assertEquals(before, shadowOf(am).scheduledAlarms.size)
    }

    // ── الوصول والإعادة ─────────────────────────────────────────────────────
    @Test fun firingPostsTheNotificationAndRearmsTomorrow() {
        Reminders.set(app, Reminders.ADHKAR, true)
        Reminders.onFire(app, Reminders.ACTION_PREFIX + Reminders.ADHKAR, 0)
        assertEquals(1, shadowOf(nm).size())
        assertTrue(shadowOf(nm).allNotifications.first().extras.getString("android.title").orEmpty().isNotEmpty())
        // لسه متسلّح: تذكير بكرة مش ضايع بعد ما واحد وصل.
        assertTrue(Reminders.enabled(app, Reminders.ADHKAR))
        assertTrue(shadowOf(am).scheduledAlarms.isNotEmpty())
    }

    @Test fun aClosedSwitchDoesNotNotifyAndClearsTheAlarm() {
        Reminders.set(app, Reminders.ADHKAR, true)
        Reminders.set(app, Reminders.ADHKAR, false)
        Reminders.onFire(app, Reminders.ACTION_PREFIX + Reminders.ADHKAR, 0)
        assertEquals(0, shadowOf(nm).size())
    }

    @Test fun theGentleOneStaysSilentInsideQuietHours() {
        Reminders.set(app, Reminders.QUIET, true)
        Reminders.now = { millis(2026, Calendar.DECEMBER, 13, 23, 0) }
        Reminders.onFire(app, Reminders.ACTION_PREFIX + Reminders.QUIET, 0)
        assertEquals("إشعار «لطيف» ما يصحّيش حد ١١ بالليل", 0, shadowOf(nm).size())
    }

    @Test fun theGentleOneArrivesInTheDay() {
        Reminders.set(app, Reminders.QUIET, true)
        Reminders.now = { millis(2026, Calendar.DECEMBER, 13, 12, 30) }
        Reminders.onFire(app, Reminders.ACTION_PREFIX + Reminders.QUIET, 0)
        assertEquals(1, shadowOf(nm).size())
    }

    @Test fun bootRearmsOnlyWhatIsOn() {
        Reminders.set(app, Reminders.ADHKAR, true)
        Reminders.set(app, Reminders.QUIET, false)
        assertEquals(2, Reminders.armEnabled(app))
    }
}
