/* © زاد المسلم · 2026 */
package com.zadmuslim.app2

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.File

/** V42: DriftGuard existed with tests but nothing in main called it. This test drives the wired path:
 *  a drift log on disk -> PrayerAlarms.driftComp -> the instant handed to the scheduler. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class AlarmDriftWiringTest {

    /** أرقام التست نفسها، مسمّاة عشان البوابة تشوف مصدرها. */
    private companion object {
        const val DRIFT_COMP_MS = 45_000L
        const val STALE_MS = 12_000L
    }

    private fun ctx(): Context = ApplicationProvider.getApplicationContext()

    private fun writeLog(c: Context, driftMs: Long, n: Int = 6) {
        val base = 1_800_000_000_000L
        val sb = StringBuilder()
        for (i in 0 until n) sb.append("D|").append(base + i * 86_400_000L).append('|')
            .append(base + i * 86_400_000L + driftMs).append('\n')
        File(c.filesDir, "drift.log").writeText(sb.toString())
    }

    @Test fun aStableDriftOnDiskReachesTheSchedulingInstant() {
        val c = ctx()
        File(c.filesDir, "drift.log").delete()
        assertEquals("no log means no compensation", 0L, PrayerAlarms.driftComp(c))
        // 2026-12-22 (وكيل التستات): التست كان بيقيس السلوك القديم — تقديم المنبّه بمقدار تأخير
        // الجهاز. القرار المسجّل 2026-12-13 في `DriftGuard.adjustTrigger` غيّره لاتجاه واحد:
        // **المنبّه ما يضربش قبل وقت الصلاة المحسوب بأى مقدار** (الصلاة قبل دخول الوقت باطلة)،
        // والتأخير مسموح. فالسطر القديم كان بيثبت سلوك اتشال بقرار، مش عيب في الكود.
        // القياس دلوقتي على القاعدة الحالية، وفي الاتجاهين، واللحظة بتيجي من نفس المسار الموصّل.
        // جهاز بيضرب بدري (drift سالب) ⇒ التأخير بيوصل للحظة الجدولة.
        writeLog(c, -DRIFT_COMP_MS)
        assertEquals("the wired path must read the log and compensate", -DRIFT_COMP_MS, PrayerAlarms.driftComp(c))
        val prayer = 1_800_000_500_000L
        assertEquals("early-firing device: the alarm is delayed by the compensation", prayer + DRIFT_COMP_MS,
            DriftGuard.adjustTrigger(prayer, PrayerAlarms.driftComp(c)))
        // وجهاز بيتأخر (drift موجب) ⇒ صفر تقديم: نفس اللحظة بالحرف.
        writeLog(c, DRIFT_COMP_MS)
        assertEquals("late device: compensation is read but never advances the alarm", DRIFT_COMP_MS,
            PrayerAlarms.driftComp(c))
        assertEquals("never before the prayer time", prayer, DriftGuard.adjustTrigger(prayer, PrayerAlarms.driftComp(c)))
        println("V42 comp=${PrayerAlarms.driftComp(c)}ms prayer=$prayer armed=${DriftGuard.adjustTrigger(prayer, PrayerAlarms.driftComp(c))}")
    }

    @Test fun anUnstableLogCompensatesNothing() {
        val c = ctx()
        val base = 1_800_000_000_000L
        val sb = StringBuilder()
        for (i in 0 until 6) sb.append("D|").append(base + i * 1000).append('|')
            .append(base + i * 1000 + if (i % 2 == 0) 90_000L else -70_000L).append('\n')
        File(c.filesDir, "drift.log").writeText(sb.toString())
        assertEquals("alternating drift must not be compensated", 0L, PrayerAlarms.driftComp(c))
        println("V42 unstable comp=${PrayerAlarms.driftComp(c)}ms")
    }

    @Test fun aFiredAlarmAppendsToTheLog() {
        val c = ctx()
        File(c.filesDir, "drift.log").delete()
        val scheduled = 1_800_000_000_000L
        PrayerAlarms.recordDelivery(c, scheduled, scheduled + STALE_MS)
        val lines = File(c.filesDir, "drift.log").readLines().filter { it.startsWith("D|") }
        assertEquals("the receiver's write must land in the log", 1, lines.size)
        assertTrue(lines[0], lines[0].endsWith("|" + (scheduled + STALE_MS)))
        println("V42 log=${lines[0]}")
    }

    @Test fun aCompensationNeverSchedulesInThePast() {
        val now = 1_800_000_000_000L
        val prayer = now + 60_000L                 // one minute from now
        val bigComp = 600_000L                     // ten minutes of drift
        assertEquals("an adjusted trigger behind the clock falls back to the prayer time",
            prayer, DriftGuard.adjustTrigger(prayer, bigComp, now))
        // 2026-12-13 (قرار main): التعويض الموجب ما بيقدّمش منبّه الصلاة. الوقت المحسوب هو الحد الأدنى.
        assertEquals("تعويض موجب ما يقدّمش المنبّه أبدًا",
            prayer, DriftGuard.adjustTrigger(prayer, 30_000L, now))
        assertEquals("تعويض سالب بيأخّر (متأخر مسموح)",
            prayer + 30_000L, DriftGuard.adjustTrigger(prayer, -30_000L, now))
        println("V42 pastGuard now=$now prayer=$prayer comp=$bigComp armed=${DriftGuard.adjustTrigger(prayer, bigComp, now)}")
    }
}
