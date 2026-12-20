/* جميع الحقوق محفوظة — دار حمزة للنشر والتوزيع */
/* © زاد المسلم · 2026 */
package zpk

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 2026-12-11 (V5): سقف الحجز الواحد. صافى، من غير أندرويد.
 * القاعدة: ربع ذاكرة العملية، بأرضية ١٦ ميجا — والرفض بيسمّى الرقمين.
 */
class EntryCapTest {

    private val mb = 1L shl 20

    @Test fun theLimitIsAQuarterOfTheHeap() {
        assertEquals(128 * mb, EntryCap.limitFor(512 * mb))
        assertEquals(32 * mb, EntryCap.limitFor(128 * mb))
    }

    @Test fun aSmallHeapGetsTheFloorNotAFractionOfNothing() {
        // ٦٤ ميجا ÷ ٤ = ١٦، و٣٢ ÷ ٤ = ٨ — الأرضية بتمنع سقف أصغر من أى كتاب شرعى.
        assertEquals(16 * mb, EntryCap.limitFor(32 * mb))
        assertEquals(16 * mb, EntryCap.limitFor(0))
    }

    @Test fun anEntryAtTheLimitIsAllowedAndOneByteOverIsNot() {
        val limit = EntryCap.limitFor(512 * mb)
        assertNull(EntryCap.refusal(limit, limit))
        assertNull(EntryCap.refusal(limit - 1, limit))
        assertTrue(EntryCap.refusal(limit + 1, limit) != null)
    }

    @Test fun theRefusalNamesBothNumbers() {
        val limit = EntryCap.limitFor(92 * mb)          // تليفون صغير: ٢٣ ميجا
        val s = EntryCap.refusal(96 * mb, limit)!!
        assertTrue(s, s.contains((96 * mb).toString()))
        assertTrue(s, s.contains(limit.toString()))
    }

    @Test fun aTwoGigabyteEntryIsRefusedOnEveryDevice() {
        val s = EntryCap.refusal(Int.MAX_VALUE.toLong(), EntryCap.limitFor(1024 * mb))
        assertTrue("١ جيجا هيت بيسمح ٢٥٦ ميجا، فطلب ٢ جيجا مرفوض", s != null)
    }
}
