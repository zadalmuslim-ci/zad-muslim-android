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
import org.robolectric.shadows.ShadowAlarmManager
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
        // 2026-12-22 (وكيل التستات): نفس عزل ExactAlarmContractTest — الراية ستاتيك وافتراضها false،
        // فاليوم الكامل كان بيتمسّح على المسار غير الدقيق حسب ترتيب الكلاسات في الـJVM.
        ShadowAlarmManager.setCanScheduleExactAlarms(true)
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
    /** قياس واحد: اللحظة المستحقة، واللحظة اللي التطبيق ضبطها فعلًا، ونوع التنبيه. */
    private class Shot(val due: Long, val trigger: Long, val what: String) {
        /** التأخير بالملي ثانية: ٠ = على الثانية، وسالب = قبل وقته (ممنوع). */
        val lateMs: Long get() = trigger - due
        val inMinute: Boolean get() = lateMs in 0..59_999L
    }

    /** أرقام اليوم اللي التست بيطبعها وبيقيسها. */
    private class Day(val shots: List<Shot>, val cancelled: List<String>) {
        val inMinute: Int get() = shots.count { it.inMinute }
        val outside: Int get() = shots.count { !it.inMinute }
        val maxLateMs: Long get() = shots.maxOfOrNull { it.lateMs } ?: 0L
        override fun toString(): String =
            "shots=" + shots.size + " inMinute=" + inMinute + " outside=" + outside +
                " cancelled=" + cancelled + " maxLateMs=" + maxLateMs
    }

    /**
     * بيمشي من [from] لـ[endExclusive]، وكل خطوة: إعادة تسليح من لحظة المحاكاة، ثم أخذ أقرب منبّه،
     * وتسجيل (المستحق، المضبوط)، ثم توصيله للـreceiver في لحظته، والتأكد إن التنبيه الصح ظهر.
     * أي منبّه في لحظة مش مستحقة = فشل صريح، وأي لحظة مستحقة ما ضربتش = «اتلغى» بالاسم.
     */
    private fun runDay(from: Long, dueDayStart: Long, endExclusive: Long): Day {
        val due = dueInstants(dueDayStart).filterKeys { it > from }
        val shots = ArrayList<Shot>()
        var now = from
        while (true) {
            armAt(now)
            val next = am().scheduledAlarms.map { it.triggerAtTime }.filter { it > now }.minOrNull() ?: break
            if (next >= endExclusive) break
            // الدقيقة المستحقة اللي المنبّه واقع فيها. أي منبّه قبل لحظته المحسوبة مش هيلاقي نافذة
            // (النوافذ بتبدأ من اللحظة المحسوبة) ⇒ فشل صريح، وده اللي بيمنع أذان قبل وقته.
            val dueAt = due.keys.firstOrNull { next >= it && next < it + 60_000L }
                ?: error("منبّه خارج أي دقيقة مستحقة: $next · المستحق: " + due.keys.sorted())
            val what = due[dueAt]!!
            val alarm = am().scheduledAlarms.first { it.triggerAtTime == next }
            val shot = Shot(dueAt, alarm.triggerAtTime, what)
            AlarmReceiver().onReceive(ctx, shadowOf(alarm.operation).savedIntent)
            val p = what.substringAfter(':')
            if (what.startsWith("adhan:")) {
                assertNotNull("$what في $next: تنبيه الأذان لازم يظهر", shadowOf(nm()).getNotification(PrayerAlarms.reqOf(p)))
            } else {
                assertNotNull("$what في $next: تنبيه الإقامة لازم يظهر", shadowOf(nm()).getNotification(IqamaAlarms.notifId(p)))
            }
            shots.add(shot)
            now = next
        }
        val fired = shots.map { it.due }.toSet()
        val cancelled = due.entries.filter { it.key !in fired }.map { it.value + "@" + it.key }
        return Day(shots, cancelled)
    }

    /** اليوم الأول: يوم عادي (سبت ٢٠٢٦-١٢-٠٥، مفيش توقيت صيفي ومفيش جمعة) ⇒ ١٠ إيقاظات بالظبط. */
    @Test fun aFullDayFiresTenExactAlarmsInTheirMinute() {
        val day = midnight(2026, 12, 5)
        armAt(day)
        // 2026-12-11 (V127b): `Intent.getAction()` بترجع String?، فالقايمة كانت List<String?> والكومبايلر رفض
        // `it.startsWith`. orEmpty() مش mapNotNull: الفلترة كانت هتشيل منبّه بلا action من العدّ نفسه،
        // والعدّ (١٠) جزء من اللي التست بيثبته.
        val actions = am().scheduledAlarms.map { shadowOf(it.operation).savedIntent.action.orEmpty() }
        assertEquals("١٠ منبّهات مجدولة في بداية اليوم: " + actions, 10, actions.size)
        assertTrue("كلها أذان أو إقامة (يعني من المسار الدقيق): " + actions,
            actions.all { it.startsWith(PrayerAlarms.ACTION) || it.startsWith(IqamaAlarms.ACTION) })

        val d = runDay(day, day, day + 24 * 3_600_000L)
        println("DAY1 " + d)

        assertEquals("العدد الكلي: مش ٩ ولا ١١", 10, d.shots.size)
        assertEquals("١٠/١٠ في دقيقتهم", 10, d.inMinute)
        assertEquals("٠ ضربوا بره الدقيقة", 0, d.outside)
        assertEquals("٠ اتلغوا", emptyList<String>(), d.cancelled)
        assertEquals("٥ أذان", 5, d.shots.count { it.what.startsWith("adhan:") })
        assertEquals("٥ إقامة", 5, d.shots.count { it.what.startsWith("iqama:") })
        assertEquals("مفيش لحظة اتكررت", 10, d.shots.map { it.due }.distinct().size)
    }

    /** اليوم الثاني: ليلة تغيير التوقيت الصيفي في مصر (٢٠٢٦-٠٤-٢٤، +02 ⇒ +03) — كل تنبيه في لحظته. */
    @Test fun theDayThatCrossesTheDstChangeStillFiresTenOnTime() {
        val nightBefore = midnight(2026, 4, 23) + 23 * 3_600_000L
        val day = midnight(2026, 4, 24)
        assertEquals("قبل التغيير +02", 2 * 3_600_000, TimeZone.getDefault().getOffset(nightBefore))
        assertEquals("بعد التغيير +03", 3 * 3_600_000, TimeZone.getDefault().getOffset(day + 12 * 3_600_000L))

        val d = runDay(nightBefore, day, day + 24 * 3_600_000L)
        println("DAY2_DST " + d)

        assertEquals("١٠ إيقاظات رغم تغيير الساعة", 10, d.shots.size)
        assertEquals("١٠/١٠ في دقيقتهم", 10, d.inMinute)
        assertEquals("٠ بره الدقيقة", 0, d.outside)
        assertEquals("٠ اتلغوا", emptyList<String>(), d.cancelled)
        // ولا واحد منها قبل وقته المحسوب — الأذان ما يتقدّمش أبدًا (قرار الوكيل، LIMITS §10)
        for (shot in d.shots) {
            assertTrue("قبل وقته المحسوب: " + shot.what + " lateMs=" + shot.lateMs, shot.lateMs >= 0)
            if (shot.what.startsWith("iqama:")) {
                val p = shot.what.substringAfter(':')
                val adhan = dueInstants(day).entries.first { it.value == "adhan:" + p }.key
                assertTrue(shot.what + " قبل أذانه", shot.due > adhan)
            }
        }
    }

    /** اليوم الثالث: ريستارت في نص النهار — المنبّهات بتتلغي وبتترجع بالتسليح، واليوم لسه ١٠. */
    @Test fun aRebootMidDayRearmsAndTheDayStillFiresTen() {
        val day = midnight(2026, 12, 5)
        val noon = day + 12 * 3_600_000L

        val before = runDay(day, day, noon)
        println("DAY3_BEFORE " + before)
        assertTrue("لازم يكون فات تنبيهات قبل الريستارت: " + before.shots.size, before.shots.size in 1..9)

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
        println("DAY3_AFTER " + after)
        val all = before.shots + after.shots
        println("DAY3 " + Day(all, before.cancelled + after.cancelled))
        assertEquals("اليوم كله ١٠ إيقاظات رغم الريستارت", 10, all.size)
        assertEquals("١٠/١٠ في دقيقتهم", 10, all.count { it.inMinute })
        assertEquals("٠ بره الدقيقة", 0, all.count { !it.inMinute })
        assertEquals("٠ اتلغوا", emptyList<String>(), before.cancelled + after.cancelled)
        assertEquals("ونفس اللحظات بالظبط", dueInstants(day).keys.sorted(), all.map { it.due }.sorted())
        assertEquals("مفيش لحظة اتكررت", all.size, all.map { it.due }.distinct().size)
    }
}
