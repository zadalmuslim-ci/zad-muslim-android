/* © زاد المسلم · 2026 */
package com.zadmuslim.app2

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 2026-12-11 (F15): السطر اللى بيتكتب فى errors.log بيتنقّح قبل الكتابة.
 * كل تست بيحمرّ لو المسار الكامل أو توكن مشفّر طويل رجع للسجل.
 */
class LogRedactTest {
    @Test fun aFullPathKeepsOnlyTheFileName() {
        val out = LogRedact.clean("/data/user/0/com.zadmuslim.app2/files/data/quran.pack")
        assertTrue("المسار الكامل مكشوف: $out", !out.contains("/data/user"))
        assertTrue("اسم الملف لازم يفضل للتشخيص: $out", out.contains("quran.pack"))
    }

    @Test fun aLongMixedCaseTokenIsReplaced() {
        // 2026-12-13 (main): القيمة دي **وهمية** — بادئتها FAKE_ عشان أي فحص تاني ما يعتبرهاش سر حقيقي.
        val token = "FAKE_AbCdEfGhIjKlMnOpQrStUvWxYz0123456789+/ab"
        assertEquals("sig=<token>", LogRedact.clean("sig=$token"))
    }

    /** F3b: الحشو (`=`) جزء من التوكن. قبل الإصلاح السجل كان بيطلع `sig=<token>==` — نص التوكن مكشوف. */
    @Test fun tokenPaddingIsRedactedWithTheToken() {
        val t = "AbCdEfGhIjKlMnOpQrStUvWxYz0123456789+/ab"
        assertEquals("sig=<token>", LogRedact.clean("sig=$t=="))
        assertEquals("sig=<token>", LogRedact.clean("sig=$t-=="))
        assertEquals("sig=<token>", LogRedact.clean("sig=$t==="))
    }

    /** F3b: عائلة base64url — `-` و`_` في الأبجدية، وكانت بتفلت كاملة قبل التوسيع. */
    @Test fun aBase64UrlTokenIsReplaced() {
        assertEquals("sig=<token>", LogRedact.clean("sig=AbCdEfGhIj-KlMnOpQr_StUvWxYz0123456789abcdefgh"))
    }

    /** F7b: JWT بالنقط — كان الرأس والتوقيع بيتقروا كتوكينين منفصلين، والرأس ٣٦ حرف فبيفلت. */
    @Test fun aJwtIsReplacedAsOneToken() {
        val jwt = "eyJhbGciOiJIUzI1NiIsInR5cCI6IkpXVCJ9.eyJzdWIiOiIxMjM0NTY3ODkwIn0" +
            ".dBjftJeZ4CVPmB92K27uhbUJU1p1r_wW1gFWFOEjXk"
        assertEquals("auth=<jwt>", LogRedact.clean("auth=$jwt"))
    }

    /** F7b: JWT بمقطع متوسط محشو بـ`=` — كان بيوقع كله ويرجع لتنقيح جزئي. */
    @Test fun aPaddedJwtIsReplacedAsOneToken() {
        val jwt = "eyJhbGciOiJIUzI1NiIsInR5cCI6IkpXVCJ9.eyJzdWIiOiIxMjM0NTY3ODkwIn0=" +
            ".dBjftJeZ4CVPmB92K27uhbUJU1p1r_wW1gFWFOEjXk"
        assertEquals("auth=<jwt>", LogRedact.clean("auth=$jwt"))
    }

    /** F7b كاناري: معرّف بناء شكله UUID = بصمة تشخيص، مش سر. بيتمسح كان بيمسح دليل التتبع. */
    @Test fun aUuidLikeBuildIdStays() {
        val id = "550e8400-e29b-41d4-a716-446655440000"
        assertEquals("build=$id", LogRedact.clean("build=$id"))
    }

    /** F7b كاناري: نص عادي فيه نقط كتير مش توكن. */
    @Test fun aDottedSentenceIsNotAJwt() {
        val line = "failed in com.zadmuslim.app2 at 12.5.3"
        assertEquals(line, LogRedact.clean(line))
    }

    @Test fun aContentHashStaysForDiagnosis() {
        // بصمة سداسية صغيرة: مش سر، وتستات قائمة بتتأكد إنها مكتوبة فى السجل.
        val sha = "ab".repeat(32)
        assertEquals("removed $sha", LogRedact.clean("removed $sha"))
    }

    @Test fun aShortIdentifierIsUntouched() {
        assertEquals("search shard missing: also_absent", LogRedact.clean("search shard missing: also_absent"))
        assertEquals("REPAIR basmala.txt", LogRedact.clean("REPAIR basmala.txt"))
    }

    @Test fun aReasonWithANewlineStaysOneLine() {
        val out = LogRedact.clean("first line\nsecond line\r\nthird")
        assertEquals(1, out.split('\n').size)
        assertTrue(out.contains("first line") && out.contains("third"))
    }

    @Test fun aVeryLongLineIsCut() {
        assertTrue(LogRedact.clean("س".repeat(5000)).length <= LogRedact.MAX)
    }

    @Test fun anEmptyMessageStillLeavesAMark() =
        assertEquals("-", LogRedact.clean("   "))
}
