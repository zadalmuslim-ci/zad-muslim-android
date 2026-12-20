/* جميع الحقوق محفوظة — دار حمزة للنشر والتوزيع */
/* © زاد المسلم · 2026 */
package com.zadmuslim.app2

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/**
 * 2026-12-11 (F13): باك بلا بصمة ما بيتقبلش. كل تست بيحمرّ لو رجع «مفيش بصمة ⇒ موثوق».
 */
class PackPinTest {
    private val sha = "0123456789abcdef".repeat(4)   // ٦٤ حرف

    @Test fun noPinNeverAccepts() {
        assertFalse("مفيش بصمة متوقعة ⇒ مفيش قبول", PackPin.accept(null, sha))
        assertFalse(PackPin.accept("", sha))
        assertFalse(PackPin.accept("   ", sha))
    }

    @Test fun noMeasuredHashNeverAccepts() {
        assertFalse("مفيش بصمة مقيسة ⇒ مفيش قبول", PackPin.accept(sha, null))
        assertFalse(PackPin.accept(sha, "not-a-hash"))
    }

    @Test fun aMatchAccepts() {
        assertTrue(PackPin.accept(sha, sha))
        assertTrue("الحالة مش فارقة", PackPin.accept(sha.uppercase(), sha))
        assertTrue(PackPin.accept(" $sha ", sha))
    }

    @Test fun aDifferentHashIsRefused() {
        assertFalse(PackPin.accept(sha, "f".repeat(64)))
    }

    @Test fun aTruncatedHashIsRefused() {
        assertFalse("مقارنة على جزء مرفوضة", PackPin.accept(sha, sha.take(32)))
        assertNull(PackPin.normalise(sha.take(32)))
        assertNull(PackPin.normalise("z".repeat(64)))
    }

    @Test fun theSidecarSitsNextToTheFile() {
        val dir = File("/tmp/data")
        assertEquals("/tmp/data/quran.pack.sha", PackPin.sidecar(dir, "quran.pack").path)
    }

    /* 2026-12-11 (F13 wiring): القرار اللى `Packs.extract` بينادي عليه. قبل كده `accept` كان مكتوب
       ومحدش بيناديه — البوابة كانت بتشوف الموديول «بلا مستهلك» بحق. */

    @Test fun verdictRecordsTheFirstExtractOfAnUnpinnedPack() {
        assertEquals("مفيش بصمة من البناء ولا جنبه ⇒ تقاس وتتحفظ مرة واحدة",
            PackPin.Verdict.RECORD, PackPin.verdict(null, null, sha))
        assertEquals(PackPin.Verdict.RECORD, PackPin.verdict("", "  ", sha))
    }

    @Test fun verdictAcceptsOnlyAMatch() {
        assertEquals(PackPin.Verdict.ACCEPT, PackPin.verdict(sha, null, sha))
        assertEquals("البصمة المحفوظة جنبه بتقوم مقام بصمة البناء",
            PackPin.Verdict.ACCEPT, PackPin.verdict(null, sha, sha.uppercase()))
        assertEquals(PackPin.Verdict.REFUSE, PackPin.verdict(sha, null, "f".repeat(64)))
        assertEquals("بصمة البناء أهم من الـsidecar",
            PackPin.Verdict.REFUSE, PackPin.verdict(sha, "f".repeat(64), "f".repeat(64)))
        assertEquals("بصمة مقيسة مش سليمة ⇒ رفض حتى لو فيه بصمة متوقعة",
            PackPin.Verdict.REFUSE, PackPin.verdict(sha, null, null))
        assertEquals(PackPin.Verdict.REFUSE, PackPin.verdict(sha, null, "not-a-hash"))
        assertEquals(PackPin.Verdict.REFUSE, PackPin.verdict(null, null, "not-a-hash"))
    }
}
