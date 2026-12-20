/* جميع الحقوق محفوظة — دار حمزة للنشر والتوزيع */
/* © زاد المسلم · 2026 */
package com.zadmuslim.app2

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.Instant
import java.util.TimeZone

/** بند ١٣٠: حساب أقرب جمعة — منطق خالص، JVM. */
class FridayTest {
    private val utc = TimeZone.getTimeZone("UTC")
    private fun at(s: String) = Instant.parse(s).toEpochMilli()

    @Test fun fridayBeforeTheHourStaysToday() {
        val now = at("2026-12-04T08:00:00Z")
        assertEquals(at("2026-12-04T10:00:00Z"), Friday.next(now, 10, 0, utc))
    }

    @Test fun fridayAfterTheHourMovesAWeek() {
        val now = at("2026-12-04T11:00:00Z")
        assertEquals(at("2026-12-11T10:00:00Z"), Friday.next(now, 10, 0, utc))
    }

    @Test fun sundayGoesToTheComingFriday() {
        val now = at("2026-12-06T00:00:00Z")
        assertEquals(at("2026-12-11T10:00:00Z"), Friday.next(now, 10, 0, utc))
    }

    /** Canary: الناتج دائمًا بعد الآن، ودائمًا يوم جمعة، وإن مرّ وقت الجمعة ينتقل أسبوعًا. */
    @Test fun canaryResultIsAlwaysAFutureFriday() {
        var now = at("2026-12-01T00:00:00Z")
        repeat(20) {
            val r = Friday.next(now, 10, 0, utc)
            assertTrue("result must be after now", r > now)
            assertTrue("result must be a Friday", Friday.isFriday(r, utc))
            assertTrue("at most 7 days away", r - now <= 7L * 24 * 3600 * 1000)
            now += 11L * 3600 * 1000
        }
    }

    /** Canary: وقت غير صالح يرجع للافتراضي ١٠:٠٠ بدل نتيجة عشوائية. */
    @Test fun canaryInvalidTimeFallsBackToDefault() {
        val now = at("2026-12-04T08:00:00Z")
        assertEquals(Friday.next(now, 10, 0, utc), Friday.next(now, 99, 99, utc))
    }
}
