/* جميع الحقوق محفوظة — دار حمزة للنشر والتوزيع */
/* © زاد المسلم · 2026 */
package com.zadmuslim.app2

import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** 2026-12-11 (F4): عدّاد الرجوع للخلف جوّه البلوب. قبل التغيير مكانش فيه عدّاد، فنسخة قديمة من enc/state كانت بتتقبل. */
class SeqTest {
    @Test fun theCounterAndPayloadRoundTrip() {
        val p = "hello".toByteArray()
        val (n, back) = Seq.unframe(Seq.frame(41, p))
        assertEquals(41L, n)
        assertArrayEquals(p, back)
    }

    @Test fun aLargeCounterSurvivesTheEightBytes() {
        val big = 0x0102030405060708L
        assertEquals(big, Seq.unframe(Seq.frame(big, ByteArray(0))).first)
    }

    @Test fun aLegacyBlobHasNoCounter() {
        val legacy = "just plain".toByteArray()
        val (n, back) = Seq.unframe(legacy)
        assertNull("بلوب قديم بلا عدّاد", n)
        assertArrayEquals(legacy, back)
    }

    @Test fun aShortBlobIsLegacyNotACrash() {
        assertNull(Seq.unframe(ByteArray(3)).first)
        assertNull(Seq.unframe(ByteArray(0)).first)
    }

    @Test fun onlyTheOlderCounterIsRefused() {
        assertTrue("نفس العدّاد", Seq.verdict(5, 5))
        assertTrue("أحدث", Seq.verdict(5, 6))
        assertFalse("أقدم = إرجاع للخلف", Seq.verdict(5, 4))
    }
}
