/* جميع الحقوق محفوظة — دار حمزة للنشر والتوزيع */
/* © زاد المسلم · 2026 */
package com.zadmuslim.app2

import org.junit.Assert.assertEquals
import org.junit.Test

/** 2026-12-11 (F3): رقم جيل keys.enc. قبل التغيير مكانش فيه جيل خالص، فمفيش دوران ولا رفض لبناء أحدث. */
class KeyGenTest {
    @Test fun anOldFileWithoutAGenerationIsGenerationZero() {
        assertEquals(0, KeyGen.parse("pack1 aabb\npack2 ccdd\n").first)
        assertEquals("pack1 aabb\npack2 ccdd\n", KeyGen.parse("pack1 aabb\npack2 ccdd\n").second)
    }

    @Test fun theGenerationRoundTrips() {
        val (gen, rest) = KeyGen.parse(KeyGen.compose(7, "pack1 aabb\n"))
        assertEquals(7, gen)
        assertEquals("pack1 aabb\n", rest)
    }

    @Test fun olderIsRewrittenAndNewerIsRefused() {
        assertEquals(KeyGen.Decision.REWRITE, KeyGen.decide(0))
        assertEquals(KeyGen.Decision.REWRITE, KeyGen.decide(KeyGen.CURRENT - 1))
        assertEquals(KeyGen.Decision.KEEP, KeyGen.decide(KeyGen.CURRENT))
        assertEquals(KeyGen.Decision.REFUSE, KeyGen.decide(KeyGen.CURRENT + 1))
    }

    @Test fun aBrokenGenerationLineIsTreatedAsZero() {
        assertEquals(0, KeyGen.parse("gen=abc\nbody").first)
    }
}
