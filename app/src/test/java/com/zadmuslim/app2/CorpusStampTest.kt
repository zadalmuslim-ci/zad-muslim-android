/* جميع الحقوق محفوظة — دار حمزة للنشر والتوزيع */
/* © زاد المسلم · 2026 */
package com.zadmuslim.app2

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 2026-12-11 (V1/V2): الختم اللى بيتفتح عليه المصحف المستورد.
 * كل تست بيحمرّ لو رجع «الطول كفاية» أو «ختم غير موقّع مقبول».
 */
class CorpusStampTest {
    private val sha = "da2488b15b584ee48ae676dddbce383ee3b12ff5b10c7780c926529b3b4774e4"
    private val key = ByteArray(32) { (it * 7).toByte() }
    private val hmac = { d: ByteArray -> javax.crypto.Mac.getInstance("HmacSHA256")
        .also { it.init(javax.crypto.spec.SecretKeySpec(key, "HmacSHA256")) }.doFinal(d) }

    @Test fun aSealedStampVerifiesAndBindsBothNumbers() {
        val s = CorpusStamp.seal(sha, 339_132_509L, hmac)
        assertTrue(CorpusStamp.authentic(s, hmac))
        assertEquals(Pair(sha, 339_132_509L), CorpusStamp.binding(s))
    }

    @Test fun aChangedLengthInTheBodyBreaksTheSignature() {
        val s = CorpusStamp.seal(sha, 339_132_509L, hmac).replace("339132509", "339132510")
        assertFalse("تغيير الطول لازم يكسر التوقيع", CorpusStamp.authentic(s, hmac))
    }

    @Test fun aChangedHashInTheBodyBreaksTheSignature() {
        val s = CorpusStamp.seal(sha, 339_132_509L, hmac).replace(sha, "f".repeat(64))
        assertFalse(CorpusStamp.authentic(s, hmac))
        assertEquals("f".repeat(64), CorpusStamp.binding(s)!!.first)   // التوقيع هو اللى بيرفض، مش الشكل
    }

    @Test fun aTruncatedOrMissingTagIsRefused() {
        val s = CorpusStamp.seal(sha, 100L, hmac)
        assertFalse(CorpusStamp.authentic(s.substring(0, s.indexOf('\n')), hmac))
        assertFalse(CorpusStamp.authentic(s.dropLast(4), hmac))
        assertFalse(CorpusStamp.authentic(null, hmac))
        assertFalse(CorpusStamp.authentic("", hmac))
    }

    @Test fun anotherKeyCannotSign() {
        val other = { d: ByteArray -> javax.crypto.Mac.getInstance("HmacSHA256")
            .also { it.init(javax.crypto.spec.SecretKeySpec(ByteArray(32) { 9 }, "HmacSHA256")) }.doFinal(d) }
        assertFalse("ختم موقّع بمفتاح تانى مرفوض", CorpusStamp.authentic(CorpusStamp.seal(sha, 100L, other), hmac))
    }

    @Test fun aPlainTextStampIsNotAuthentic() {
        assertFalse("ختم نصى بلا توقيع مرفوض", CorpusStamp.authentic("$sha 100", hmac))
        assertNull(CorpusStamp.binding("$sha 100"))
        assertNull(CorpusStamp.legacyBinding(CorpusStamp.seal(sha, 100L, hmac)))
    }

    @Test fun theLegacyStampIsReadOnlyForTheUpgrade() {
        assertEquals(Pair(sha, 339_132_509L), CorpusStamp.legacyBinding("$sha 339132509"))
        assertNull(CorpusStamp.legacyBinding("$sha"))
        assertNull(CorpusStamp.legacyBinding("nonsense 12"))
    }

    @Test fun aSealedStampRoundTripsThroughAFileLine() {
        val s = CorpusStamp.seal(sha, 7L, hmac) + "\n"
        assertTrue(CorpusStamp.authentic(s, hmac))
        assertEquals(7L, CorpusStamp.binding(s)!!.second)
    }
}
