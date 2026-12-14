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
