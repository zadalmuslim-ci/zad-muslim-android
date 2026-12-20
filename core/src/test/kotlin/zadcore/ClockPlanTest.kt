/* جميع الحقوق محفوظة — دار حمزة للنشر والتوزيع */
/* © زاد المسلم · 2026 */
package zadcore

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDateTime
import java.time.ZoneId

/** المؤقّت والمنبّه: الحساب الخالص قبل أي أندرويد — ١٢ حالة معروفة، والنتيجة متوقعة بالحساب. */
class ClockPlanTest {
    private val cairo: ZoneId = ZoneId.of("Africa/Cairo")
    private fun ms(y: Int, mo: Int, d: Int, h: Int, mi: Int): Long =
        LocalDateTime.of(y, mo, d, h, mi).atZone(cairo).toInstant().toEpochMilli()

    @Test fun theTimerFiresExactlyTheRequestedSecondsLater() {
        val now = ms(2026, 12, 11, 19, 0)
        for (s in intArrayOf(1, 30, 60, 300, 3600, 24 * 3600)) {
            val p = ClockPlan.timer(now, s)
            assertTrue("مدة $s لازم تتحسب", p.ok)
            assertEquals("مدة $s", now + s * 1000L, p.fireAt)
        }
        println("CLOCK_TIMER cases=6 all_exact=true")
    }

    @Test fun theTimerRejectsWhatItCannotHonour() {
        val now = ms(2026, 12, 11, 19, 0)
        for (s in intArrayOf(0, -5, 24 * 3600 + 1, 100000)) {
            val p = ClockPlan.timer(now, s)
            assertFalse("مدة $s لازم تترفض", p.ok)
            assertTrue("سبب مكتوب لمدة $s", p.why.isNotBlank())
        }
        println("CLOCK_TIMER_REJECT cases=4 all_with_reason=true")
    }

    @Test fun theAlarmLandsTodayWhenTheTimeIsStillAheadAndTomorrowWhenItPassed() {
        // ١١ ديسمبر ٢٠٢٦ الساعة ١٩:٠٠ القاهرة.
        val now = ms(2026, 12, 11, 19, 0)
        val later = ClockPlan.alarm(now, 21, 30, cairo)
        assertEquals("٢١:٣٠ النهاردة", ms(2026, 12, 11, 21, 30), later.fireAt)
        val passed = ClockPlan.alarm(now, 6, 0, cairo)
        assertEquals("٦:٠٠ بكرة", ms(2026, 12, 12, 6, 0), passed.fireAt)
        val same = ClockPlan.alarm(now, 19, 0, cairo)
        assertEquals("نفس اللحظة ⇒ بكرة (مش صفر انتظار)", ms(2026, 12, 12, 19, 0), same.fireAt)
        println("CLOCK_ALARM today=2026-12-11T21:30 tomorrow=2026-12-12T06:00 equal_goes_next_day=true")
    }

    @Test fun theAlarmCrossesTheDstChangeWithTheRealZone() {
        // ٢٠٢٦: التوقيت الصيفي بيبدأ ٢٤ أبريل وبيخلص ٣٠ أكتوبر.
        val beforeDst = ClockPlan.alarm(ms(2026, 4, 23, 22, 0), 6, 0, cairo)
        assertEquals("٦:٠٠ يوم ٢٤ أبريل", ms(2026, 4, 24, 6, 0), beforeDst.fireAt)
        val afterDst = ClockPlan.alarm(ms(2026, 10, 29, 22, 0), 6, 0, cairo)
        assertEquals("٦:٠٠ يوم ٣٠ أكتوبر", ms(2026, 10, 30, 6, 0), afterDst.fireAt)
        println("CLOCK_ALARM_DST april=" + beforeDst.fireAt + " october=" + afterDst.fireAt)
    }

    @Test fun theAlarmRejectsImpossibleClockTimes() {
        val now = ms(2026, 12, 11, 19, 0)
        for (h in intArrayOf(-1, 24, 99)) assertFalse("ساعة $h", ClockPlan.alarm(now, h, 0, cairo).ok)
        for (m in intArrayOf(-1, 60, 120)) assertFalse("دقيقة $m", ClockPlan.alarm(now, 12, m, cairo).ok)
        println("CLOCK_ALARM_REJECT hours=3 minutes=3 all_rejected=true")
    }

    @Test fun theCountdownNeverGoesNegativeAndReadsAsHoursMinutesSeconds() {
        assertEquals("٠", 0L, ClockPlan.remaining(1000L, 500L))
        assertEquals("٩٠ ثانية", 90_000L, ClockPlan.remaining(0L, 90_000L))
        assertEquals("00:00:00", ClockPlan.countdown(0L))
        assertEquals("00:00:59", ClockPlan.countdown(59_000L))
        assertEquals("00:01:00", ClockPlan.countdown(60_000L))
        assertEquals("01:00:00", ClockPlan.countdown(3_600_000L))
        assertEquals("24:00:00", ClockPlan.countdown(86_400_000L))
        println("CLOCK_COUNTDOWN cases=6 negative_clamped=true")
    }
}
