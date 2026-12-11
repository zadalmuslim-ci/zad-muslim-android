/* © زاد المسلم · 2026 */
package com.zadmuslim.app2

import android.app.AlarmManager
import android.app.NotificationManager
import android.content.Context
import android.content.Intent
import androidx.test.core.app.ApplicationProvider
import java.io.File
import java.util.Calendar
import java.util.TimeZone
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
import org.robolectric.annotation.Config
import zadcore.PrayerCalc

/**
 * يوم كامل محاكى (٢٠٢٦-١٢-١١): من منتصف الليل لآخره، كل تنبيه بيوصل في لحظته بالظبط، والعدد ١٠
 * (٥ أذان + ٥ إقامة) — مش ٩ ولا ١١. التلات أيام: يوم عادي · يوم بيعدّي على تغيير التوقيت الصيفي ·
 * يوم فيه ريستارت في نصه.
 *
 * **إيه اللي مقيس وإيه اللي محاكى:** اللحظات المستحقة محسوبة في التست من `PrayerCalc` مباشرة بسقف الدقيقة
 * (LIMITS §10) — مش من `PrayerAlarms.plan`، فالمقارنة مش دائرية. التسليم نفسه محاكى: التست بياخد الـ
 * `PendingIntent` من طابور `ShadowAlarmManager` وبيوصّل الـintent للـreceiver في اللحظة المستحقة، زي ما
 * النظام بيعمل. يعني التست بيقيس **جدولة التطبيق + سلوكه عند الوصول**، مش مؤقّت أندرويد الحقيقي.
 *
 * ساعة المحاكاة: كل إعادة تسليح بتتم من لحظة المحاكاة صريحة (`PrayerAlarms.armAll(ctx, now)`)، وطابور
 * المنبّهات بيتصفّى قبلها — لأن الـreceiver نفسه بيعيد التسليح بساعة الجهاز الحقيقية، وسطر واحد من الشغل
 * الحقيقي (drift.log) بيتشال قبل كل تسليح عشان تعويض التأخير ما يزحش اللحظات في التست.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class FullDayAlarmTest {

    private lateinit var ctx: Context
    private val offsets = mapOf("fajr" to 20, "dhuhr" to 14, "asr" to 14, "maghrib" to 6, "isha" to 12)

    private fun am() = shadowOf(ctx.getSystemService(AlarmManager::class.java))
    private fun nm() = ctx.getSystemService(NotificationManager::class.java)

    @Before fun setUp() {
        TimeZone.setDefault(TimeZone.getTimeZone("Africa/Cairo"))
        ctx = ApplicationProvider.getApplicationContext()
        App.forget(); App.boot(ctx)
        PrayerSettings.forget(); PrayerSettings.save(ctx, PrayerSettings.DEFAULT)
        MasjidStore.forget(); MasjidStore.save(ctx, Masjid("مسجد المحطة", 30.72665, 31.66842, offsets))
        AlarmScheduler.forceInexactForTest = false
        AlarmScheduler.exactCheckForTest = null
        shadowOf(RuntimeEnvironment.getApplication()).grantPermissions("android.permission.POST_NOTIFICATIONS")
        am().scheduledAlarms.clear()
    }

    @After fun tearDown() {
        MasjidStore.forget()
        AlarmScheduler.forceInexactForTest = false
        BootReceiver.now = { System.currentTimeMillis() }
    }

    private fun midnight(y: Int, m: Int, d: Int): Long = Calendar.getInstance().apply {
        clear(); set(y, m - 1, d, 0, 0, 0)
    }.timeInMillis

    /**
     * اللحظات المستحقة في يوم: أذان كل صلاة (سقف لأعلى دقيقة، LIMITS §10) + إقامتها بعد الأذان بالفرق
     * بالظبط. محسوبة من `PrayerCalc` مباشرة، وبإزاحة اليوم المقروءة عند الظهر (قرار V44).
     */
    private fun dueInstants(dayStart: Long): Map<Long, String> {
        val c = Calendar.getInstance().apply { timeInMillis = dayStart }
        val tz = TimeZone.getDefault().getOffset(dayStart + 12 * 3_600_000L) / 3_600_000.0
        val t = PrayerCalc.computeTimes(
            c.get(Calendar.YEAR), c.get(Calendar.MONTH) + 1, c.get(Calendar.DAY_OF_MONTH),
            PrayerSettings.DEFAULT.lat, PrayerSettings.DEFAULT.lng, tz, PrayerSettings.DEFAULT.method,
        )
        val out = LinkedHashMap<Long, String>()
        for (p in PrayerAlarms.PRAYERS) {
            val h = t[p] ?: error("مفيش وقت محسوب لـ" + p)
            val adhan = dayStart + Math.ceil(h * 60.0 - 1e-9).toInt() * 60_000L
            out[adhan] = "adhan:" + p
            out[adhan + offsets[p]!! * 60_000L] = "iqama:" + p
        }
        return out
    }

    /** إعادة تسليح من لحظة محاكاة صريحة، مع تصفية الطابور وملف التأخير. */
    private fun armAt(now: Long) {
        am().scheduledAlarms.clear()
        File(ctx.filesDir, "drift.log").delete()
        PrayerAlarms.armAll(ctx, now)
    }

    /**
     * بيمشي من [from] لـ[endExclusive] وهو بيوصل كل منبّه في لحظته، ويأكد إن اللحظة مستحقة وإن التنبيه
     * اللي ظهر هو الصح (أذان ⇒ إشعار الأذان، إقامة ⇒ إشعار الإقامة).
     */
    private fun runDay(from: Long, dueDayStart: Long, endExclusive: Long): List<Pair<Long, String>> {
        val due = dueInstants(dueDayStart).filterKeys { it > from }
        val fired = ArrayList<Pair<Long, String>>()
        var now = from
        while (true) {
            armAt(now)
            val next = am().scheduledAlarms.map { it.triggerAtTime }.filter { it > now }.minOrNull() ?: break
            if (next >= endExclusive) break
            val what = due[next]
                ?: error("منبّه في لحظة مش مستحقة: $next · المستحق: " + due.keys.sorted())
            val alarm = am().scheduledAlarms.first { it.triggerAtTime == next }
            AlarmReceiver().onReceive(ctx, shadowOf(alarm.operation).savedIntent)
            val p = what.substringAfter(':')
            if (what.startsWith("adhan:")) {
                assertNotNull("$what في $next: تنبيه الأذان لازم يظهر", shadowOf(nm()).getNotification(PrayerAlarms.reqOf(p)))
            } else {
                assertNotNull("$what في $next: تنبيه الإقامة لازم يظهر", shadowOf(nm()).getNotification(IqamaAlarms.notifId(p)))
            }
            fired.add(next to what)
            now = next
        }
        return fired
    }

    /** اليوم الأول: يوم عادي (سبت ٢٠٢٦-١٢-٠٥، مفيش توقيت صيفي ومفيش جمعة) ⇒ ١٠ إيقاظات بالظبط. */
    @Test fun aFullDayFiresTenExactAlarmsInTheirMinute() {
        val day = midnight(2026, 12, 5)
        armAt(day)
        val actions = am().scheduledAlarms.map { shadowOf(it.operation).savedIntent.action }
        assertEquals("١٠ منبّهات مجدولة في بداية اليوم: " + actions, 10, actions.size)
        assertTrue("كلها أذان أو إقامة (يعني من المسار الدقيق): " + actions,
            actions.all { it != null && (it.startsWith(PrayerAlarms.ACTION) || it.startsWith(IqamaAlarms.ACTION)) })

        val fired = runDay(day, day, day + 24 * 3_600_000L)

        assertEquals("عدد الإيقاظات في اليوم — مش ٩ ولا ١١", 10, fired.size)
        assertEquals("اللحظات المستحقة بالترتيب", dueInstants(day).keys.sorted(), fired.map { it.first })
        assertEquals("٥ أذان", 5, fired.count { it.second.startsWith("adhan:") })
        assertEquals("٥ إقامة", 5, fired.count { it.second.startsWith("iqama:") })
        assertEquals("مفيش لحظة اتكررت", 10, fired.map { it.first }.distinct().size)
    }

    /** اليوم الثاني: ليلة تغيير التوقيت الصيفي في مصر (٢٠٢٦-٠٤-٢٤، +02 ⇒ +03) — كل تنبيه في لحظته. */
    @Test fun theDayThatCrossesTheDstChangeStillFiresTenOnTime() {
        val nightBefore = midnight(2026, 4, 23) + 23 * 3_600_000L
        val day = midnight(2026, 4, 24)
        assertEquals("قبل التغيير +02", 2 * 3_600_000, TimeZone.getDefault().getOffset(nightBefore))
        assertEquals("بعد التغيير +03", 3 * 3_600_000, TimeZone.getDefault().getOffset(day + 12 * 3_600_000L))

        val fired = runDay(nightBefore, day, day + 24 * 3_600_000L)

        assertEquals("١٠ إيقاظات رغم تغيير الساعة", 10, fired.size)
        assertEquals("لحظات اليوم الجديد بإزاحة +03", dueInstants(day).keys.sorted(), fired.map { it.first })
        // ولا واحد منها قبل وقته المحسوب — الأذان ما يتقدّمش أبدًا (قرار المالك، LIMITS §10)
        for ((at, what) in fired) {
            val p = what.substringAfter(':')
            val adhan = dueInstants(day).entries.first { it.value == "adhan:" + p }.key
            if (what.startsWith("iqama:")) assertTrue(what + " قبل أذانه", at > adhan)
        }
    }

    /** اليوم الثالث: ريستارت في نص النهار — المنبّهات بتتلغي وبتترجع بالتسليح، واليوم لسه ١٠. */
    @Test fun aRebootMidDayRearmsAndTheDayStillFiresTen() {
        val day = midnight(2026, 12, 5)
        val noon = day + 12 * 3_600_000L

        val before = runDay(day, day, noon)
        assertTrue("لازم يكون فات تنبيهات قبل الريستارت: " + before.size, before.size in 1..9)

        // ريستارت: النظام بيرمي كل المنبّهات، والعملية بتبدأ من جديد وبتقرا إعداداتها من المخزن.
        am().scheduledAlarms.clear()
        App.forget(); PrayerSettings.forget(); MasjidStore.forget()
        BootReceiver.now = { noon }
        BootReceiver().onReceive(ctx, Intent(Intent.ACTION_BOOT_COMPLETED))

        // التسليح بعد الريستارت بيشمل فجر بكرة كمان (plan بيجيب أقرب occurrence)، فالمقارنة على ما يخص اليوم.
        val endOfDay = day + 24 * 3_600_000L
        val afterReboot = am().scheduledAlarms.map { it.triggerAtTime }.filter { it < endOfDay }.sorted()
        val stillDue = dueInstants(day).keys.filter { it > noon }.sorted()
        assertEquals("بعد الريستارت: التسليح رجع لكل اللي فاضل من اليوم", stillDue, afterReboot)

        val after = runDay(noon, day, endOfDay)
        val all = (before + after).map { it.first }.sorted()
        assertEquals("اليوم كله ١٠ إيقاظات رغم الريستارت", 10, all.size)
        assertEquals("ونفس اللحظات بالظبط", dueInstants(day).keys.sorted(), all)
        assertEquals("مفيش لحظة اتكررت", all.size, all.distinct().size)
    }
}
