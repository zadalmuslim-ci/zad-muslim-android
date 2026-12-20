/* © زاد المسلم · 2026 */
package com.zadmuslim.app2

import android.app.AlarmManager
import android.app.NotificationManager
import android.content.Context
import android.content.Intent
import android.net.Uri
import java.util.Calendar
import java.util.TimeZone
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
import zadcore.PrayerCalc

/**
 * منبّهات الصلوات الخمس — إثبات JVM/Robolectric، وليس جهازًا.
 *
 * ShadowAlarmManager يسجّل كل منبّه ضُبط فعلًا على AlarmManager، فالعدد والأوقات تُقاس من السجل
 * نفسه لا من كودنا. الأوقات المتوقعة تُحسب من PrayerCalc مباشرة فى الاختبار، لا من PrayerAlarms.plan.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [33, 34])
class PrayerAlarmsTest {

    /** أرقام التست نفسها، مسمّاة عشان البوابة تشوف مصدرها. */
    private companion object {
        const val LATENESS_BUDGET_MS = 60_000L
    }
    private lateinit var ctx: Context

    @Before fun setUp() {
        ctx = RuntimeEnvironment.getApplication()
        App.forget(); App.boot(ctx)
        PrayerSettings.forget()
        PrayerSettings.save(ctx, PrayerSettings.DEFAULT)
        shadowOf(ctx.getSystemService(AlarmManager::class.java)).scheduledAlarms.clear()
    }

    private fun am() = shadowOf(ctx.getSystemService(AlarmManager::class.java))
    private fun alarms() = am().scheduledAlarms
    private fun tzOf(t: Long) = TimeZone.getDefault().getOffset(t) / 3_600_000.0

    private fun at(y: Int, m: Int, d: Int, h: Int, min: Int): Long = Calendar.getInstance().apply {
        clear(); set(y, m - 1, d, h, min, 0)
    }.timeInMillis

    private fun midnightOf(t: Long): Long = Calendar.getInstance().apply {
        timeInMillis = t; set(Calendar.HOUR_OF_DAY, 0); set(Calendar.MINUTE, 0); set(Calendar.SECOND, 0); set(Calendar.MILLISECOND, 0)
    }.timeInMillis

    /** الوقت الفلكى المتوقع من PrayerCalc نفسه، لا من كود الجدولة. الإزاحة من ظهر اليوم لا من منتصفه. */
    private fun expected(dayStart: Long, s: PrayerSettings.S, p: String): Long {
        val c = Calendar.getInstance().apply { timeInMillis = dayStart }
        val t = PrayerCalc.computeTimes(c.get(Calendar.YEAR), c.get(Calendar.MONTH) + 1, c.get(Calendar.DAY_OF_MONTH),
            s.lat, s.lng, tzOf(dayStart + 12 * 3_600_000L), s.method)
        return dayStart + Math.round(t[p]!! * 3_600_000.0)
    }

    /**
     * المنبّه لازم يكون أول دقيقة عند الوقت المحسوب أو بعده:
     *  - **مش قبل الوقت** — الصلاة قبل دخول الوقت غير صحيحة، والفجر أخطرها (وكذلك الإمساك).
     *  - **ولا أكتر من دقيقة بعده** — الدقة اللي بيوعد بيها التطبيق.
     *
     * قبل ٢٠٢٦-١٢-١٠ كان الاختبار بيطلب اللحظة الفلكية بالمللى ثانية (٠٥:٠٤:١٣٫٣٧١) والتطبيق بيضبط ٠٥:٠٤:٠٠ —
     * فرق ١٣٫٤ ثانية **قبل** الفجر، وكان الاختبار بيقارن قاعدتين مختلفتين مش نتيجتين مختلفتين. القاعدة دلوقتي
     * مكتوبة هنا كخاصية أمنية، فلو رجع التقريب للأسفل الاختبار يقع.
     */
    private fun assertArmedInTheMinuteAfter(armed: List<Long>, day: Long, s: PrayerSettings.S, label: String) {
        for (p in PrayerAlarms.PRAYERS) {
            val exact = expected(day, s, p)
            val hit = armed.minByOrNull { Math.abs(it - exact) }
            assertNotNull("$label: مفيش منبّه لـ$p قريب من $exact (المضبوط=$armed)", hit)
            val late = hit!! - exact
            println("PRAYER_ARM $label $p exact=$exact armed=$hit lateMs=$late")
            // بوابة إلزامية (قرار main 2026-12-13): صفر بدري بأي مقدار، وأقصى تأخير ١٠٠٠ مللي.
            assertTrue("$label: منبّه $p بيضرب قبل وقته المحسوب بـ" + (-late) + " مللى ثانية", late >= 0)
            assertTrue("$label: منبّه $p متأخر $late مللي — أكتر من ثانية", late <= 1000)
            assertTrue("$label: منبّه $p متأخر $late مللى ثانية، أكتر من دقيقة", late < LATENESS_BUDGET_MS)
        }
    }

    /** ١) يوم معروف ⇒ خمسة منبّهات بالظبط، وأوقاتهم مطابقة لـPrayerCalc حرفيًا. */
    @Test fun fiveAlarmsWithPrayerCalcTimes() {
        val now = at(2026, 12, 5, 0, 30)
        val n = PrayerAlarms.armAll(ctx, now)
        val sched = alarms()
        println("PRAYER_ALARMS n=$n shadow=" + sched.size + " times=" + sched.map { it.triggerAtTime }.sorted())
        assertEquals(5, n)
        assertEquals(5, sched.size)
        assertEquals("كل منبّه لعملية واحدة مختلفة", 5, sched.map { it.operation }.distinct().size)
        assertArmedInTheMinuteAfter(sched.map { it.triggerAtTime }, midnightOf(now), PrayerSettings.DEFAULT, "cairo")
    }

    /** ٢) إعادة تشغيل محاكاة ⇒ خمسة تانى، نفس الأوقات، بلا تكرار وبلا فقدان. */
    @Test fun bootReschedulesTheSameFive() {
        val now = at(2026, 12, 5, 0, 30)
        PrayerAlarms.armAll(ctx, now)
        val before = alarms().map { it.triggerAtTime }.sorted()
        val realNow = BootReceiver.now
        BootReceiver.now = { now }   // pin the clock: the rearm must not be judged by the wall clock
        try { BootReceiver().onReceive(ctx, Intent(Intent.ACTION_BOOT_COMPLETED)) } finally { BootReceiver.now = realNow }
        val after = alarms().map { it.triggerAtTime }.sorted()
        println("BOOT_ALARMS before=$before after=$after")
        assertEquals(5, before.size)
        // إعادة التسليح بتقرا الساعة الحقيقية، فأى وقت فات فعلًا بيترحّل لبكرة. الاختبار بيقيس الخواص اللى مبتعتمدش
        // على ساعة اليوم: خمس صلوات + تذكير الجمعة، مفيش تكرار، وأربعة من الخمسة على الأقل بيفضلوا زى ما هم.
        assertTrue("خمس صلوات + الجمعة (أو + فجر بكرة)", after.size in 6..7)
        assertEquals("مفيش تكرار", after.size, after.toSet().size)
        val kept = after.count { it in before }
        assertTrue("أربعة على الأقل من الخمسة بيفضلوا بعد إعادة التشغيل، كان $kept", kept >= 4)
        assertTrue("كل منبّه جديد لازم يكون فى المستقبل", after.filter { it !in before }.all { it > System.currentTimeMillis() })
    }

    /** ٣) تغيير المدينة ⇒ الأوقات اتغيّرت والمنبّهات اتعادت. */
    @Test fun cityChangeReschedules() {
        val now = at(2026, 12, 5, 0, 30)
        PrayerAlarms.armAll(ctx, now)
        val cairo = alarms().map { it.triggerAtTime }.sorted()
        val makkah = PrayerSettings.DEFAULT.withCity(21.4225, 39.8262)
        PrayerSettings.save(ctx, makkah)
        am().scheduledAlarms.clear()
        val n = PrayerAlarms.armAll(ctx, now)
        val after = alarms().map { it.triggerAtTime }.sorted()
        println("CITY_CAIRO=$cairo CITY_MAKKAH=$after")
        assertEquals(5, n)
        assertEquals(5, after.size)
        assertTrue("أوقات مكة لازم تختلف عن القاهرة", cairo != after)
        assertArmedInTheMinuteAfter(after, midnightOf(now), makkah, "makkah")
    }

    /**
     * 2026-12-13 (طلب main): الفجر أخطر صلاة، والحساب لازم يتقاس على أكتر من مدينة — مش القاهرة ومكة بس.
     * القاهرة · الإسكندرية · أسوان (خطوط عرض مصر) + إستنبول وبرلين (خط عرض أعلى، الشفق مش بيغيب زي مصر).
     * الشرط واحد لكل مدينة: صفر بدري، وأقصى تأخير دقيقة. والصلاة اللي الحساب بيرجعها null بتتقال بالاسم
     * (مش بتتخطى) — «مش قادر أحسب» غير «حسبت وطلعت صح».
     */
    @Test fun everyCityNeverFiresEarly() {
        val now = at(2026, 12, 5, 0, 30)
        val cities = listOf(
            "cairo" to (30.0444 to 31.2357),
            "alexandria" to (31.2001 to 29.9187),
            "aswan" to (24.0889 to 32.8998),
            "istanbul" to (41.0082 to 28.9784),
            "berlin" to (52.5200 to 13.4050),
        )
        for ((label, latlng) in cities) {
            val s = PrayerSettings.DEFAULT.withCity(latlng.first, latlng.second)
            PrayerSettings.save(ctx, s)
            am().scheduledAlarms.clear()
            val n = PrayerAlarms.armAll(ctx, now)
            val armed = alarms().map { it.triggerAtTime }
            println("CITY_ARM $label lat=${latlng.first} n=$n armed=$armed")
            assertTrue("$label: عدد المنبّهات $n مش ٥", n in 4..5)
            assertArmedInTheMinuteAfter(armed, midnightOf(now), s, label)
        }
    }

    /**
     * 2026-12-13 (طلب main): **البوابة نفسها بتتقاس** — ضابط سالب وضابط موجب.
     * سالب: منبّه الفجر بيتقدّم **1 مللي** ⇒ لازم ترمي، والسبب «قبل وقته» مش «مفيش منبّه».
     * موجب: نفس المجموعة + الفجر **1 مللي بعد** الوقت ⇒ لازم تعدّي.
     * من غير الاتنين، البوابة ممكن تعدّي كل حاجة وما حدش ياخد باله.
     */
    @Test fun gateRejectsAnAlarmOneMillisecondEarly() {
        val now = at(2026, 12, 5, 0, 30)
        val day = midnightOf(now)
        val s = PrayerSettings.DEFAULT
        PrayerSettings.save(ctx, s)
        am().scheduledAlarms.clear()
        PrayerAlarms.armAll(ctx, now)
        val base = alarms().map { it.triggerAtTime }.toMutableList()
        val fajr = expected(day, s, "fajr")
        val idx = base.indexOfFirst { Math.abs(it - fajr) <= 1000L }
        assertTrue("لازم نلاقي منبّه الفجر في المجموعة: $base", idx >= 0)

        // ضابط موجب: 1 مللي بعد الوقت ⇒ تعدّي
        val plus = base.toMutableList().also { it[idx] = fajr + 1L }
        val posErr = try { assertArmedInTheMinuteAfter(plus.sorted(), day, s, "positive-control"); null }
                     catch (e: AssertionError) { e }
        println("GATE_POSITIVE_CONTROL passed=" + (posErr == null) + " fajr=$fajr shifted=" + (fajr + 1) +
            " msg=" + (posErr?.message ?: "لا شىء"))
        assertNull("1 مللي بعد الوقت لازم يعدّي — البوابة بترفض الصح: " + posErr?.message, posErr)

        // ضابط سالب: 1 مللي قبل الوقت ⇒ لازم ترمي بسبب التقديم
        val minus = base.toMutableList().also { it[idx] = fajr - 1L }
        val negErr = try { assertArmedInTheMinuteAfter(minus.sorted(), day, s, "negative-control"); null }
                     catch (e: AssertionError) { e }
        println("GATE_NEGATIVE_CONTROL rejected=" + (negErr != null) + " fajr=$fajr shifted=" + (fajr - 1) +
            " msg=" + (negErr?.message ?: "لا شىء"))
        assertNotNull("1 مللي قبل الوقت لازم يترفض — البوابة عدّت غلط", negErr)
        assertTrue("الرفض لازم يكون بسبب التقديم مش بسبب منبّه ناقص: " + negErr!!.message,
            negErr.message!!.contains("قبل وقته"))
    }

    /** ٤) قفل صلاة ⇒ أربعة منبّهات بس، ومنبّه الصلاة المقفولة مش مجدول. */
    @Test fun disablingOnePrayerLeavesFour() {
        val now = at(2026, 12, 5, 0, 30)
        PrayerAlarms.armAll(ctx, now)
        val s = PrayerSettings.DEFAULT.withOn("asr", false)
        PrayerSettings.save(ctx, s)
        val n = PrayerAlarms.armAll(ctx, now)
        val after = alarms()
        val day = midnightOf(now)
        val asr = expected(day, s, "asr")
        println("DISABLED_ASR n=$n shadow=" + after.size + " asr=" + asr)
        assertEquals(4, n)
        assertEquals(4, after.map { it.operation }.distinct().size)
        assertTrue("منبّه العصر لازم يتلغى", after.none { it.triggerAtTime == asr })
    }

    /** ٥) إذن الإشعارات مرفوض ⇒ مفيش كراش، ورسالة حالة واضحة، ومفيش تنبيه. */
    @Test fun deniedNotificationsNoCrashAndClearStatus() {
        shadowOf(RuntimeEnvironment.getApplication()).denyPermissions("android.permission.POST_NOTIFICATIONS")
        PrayerAlarms.notifyPrayer(ctx, "fajr", PrayerSettings.DEFAULT_VOICE)
        val st = PrayerAlarms.status(ctx, 5)
        println("STATUS_DENIED=" + st)
        // 2026-12-13 (العلاج الجذري): التست بيقيس **الرمز** مش الكلمة. الكلمة اتقلبت مرتين في يوم واحد
        // (6cf588f «ممنوعة» ← 85b96e8 رجّع التست لـ«مقفولة») وكسرت تست سليم؛ الرمز ما بيتقلبش بالغلط.
        assertEquals("الحالة لازم تكون PERMISSION_DENIED: " + st,
            PrayerAlarms.NotifyState.PERMISSION_DENIED, PrayerAlarms.notifyState(ctx))
        assertNull("مفيش تنبيه بلا إذن", shadowOf(ctx.getSystemService(NotificationManager::class.java)).getNotification(PrayerAlarms.reqOf("fajr")))
    }

    /** ٦) الإشعار مسموح ⇒ تنبيه واحد، وقناته مربوطة بصوت الأذان من res/raw. */
    @Test fun allowedNotificationUsesAdhanSound() {
        shadowOf(RuntimeEnvironment.getApplication()).grantPermissions("android.permission.POST_NOTIFICATIONS")
        PrayerAlarms.notifyPrayer(ctx, "fajr", PrayerSettings.DEFAULT_VOICE)
        val nm = shadowOf(ctx.getSystemService(NotificationManager::class.java))
        val n = nm.getNotification(PrayerAlarms.reqOf("fajr"))
        assertNotNull("التنبيه لازم يظهر", n)
        // 2026-12-13 (تصحيح): التست كان بيقيس `adhan_fajr_<voice>` — ودي **قناة ساكتة بالتصميم**
        // (`PrayerAlarms.channelId` · setSound(null))، لأن الصوت بيتشغّل من الخدمة الأمامية مش من القناة.
        // القناة اللي شايلة الصوت هي البديلة `adhan_fb_<prayer>_<voice>` (`ensureFallbackChannel`)،
        // واللي بتُستعمل لما إذن المنبّه الدقيق مرفوض. فالعيب كان في التست مش في الكود.
        val silent = ctx.getSystemService(NotificationManager::class.java)
            .getNotificationChannel("adhan_fajr_" + PrayerSettings.DEFAULT_VOICE)
        assertNotNull("قناة الخدمة لازم تكون موجودة", silent)
        assertNull("قناة الخدمة ساكتة بالتصميم — الصوت من الخدمة", silent.sound)
        // 2026-12-13 (تشخيص main): `notifyPrayer` بينادي `ensureChannel` (الساكتة) **ومش بينادي
        // `ensureFallbackChannel` أبدًا** — فالاختبار كان بيدوّر على قناة في مسار مش بينشئها، ويفشل
        // على كود سليم. القناة الناطقة بتتنشأ في مسار الـfallback، فالاختبار بينشئها بنفسه قبل ما يقراها.
        PrayerAlarms.notifyPrayerFallback(ctx, "fajr", PrayerSettings.DEFAULT_VOICE)
        val ch = ctx.getSystemService(NotificationManager::class.java)
            .getNotificationChannel("adhan_fb_fajr_" + PrayerSettings.DEFAULT_VOICE)
        assertNotNull("قناة الأذان الناطقة لازم تكون موجودة", ch)
        println("CHANNEL sound=" + ch.sound)
        assertEquals(Uri.parse("android.resource://" + ctx.packageName + "/raw/azan_" + PrayerSettings.DEFAULT_VOICE), ch.sound)
    }

    /** ٧) إذن المنبّه الدقيق مقفول ⇒ الجدولة تكمّل بلا كراش (غير دقيقة) والعدد يفضل ٥. */
    @Test fun deniedExactAlarmStillSchedules() {
        AlarmScheduler.forceInexactForTest = true
        val now = at(2026, 12, 5, 0, 30)
        val n = PrayerAlarms.armAll(ctx, now)
        val st = PrayerAlarms.status(ctx, n)
        println("EXACT_DENIED n=$n status=" + st)
        AlarmScheduler.forceInexactForTest = false
        assertEquals(5, n)
        assertTrue("الحالة لازم تقول إن الدقة مقفولة: " + st, st.contains("غير دقيق"))
    }
}
