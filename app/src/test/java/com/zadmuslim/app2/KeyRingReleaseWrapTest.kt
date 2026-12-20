/* جميع الحقوق محفوظة — دار حمزة للنشر والتوزيع */
/* © زاد المسلم · 2026 */
package com.zadmuslim.app2

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 2026-12-11: مسار الإصدار مقيس من غير شهادة.
 *
 * `KeyRing.dekFor(text, id, pin)` بياخد الـpin كوسيط، فالتست ده بيشتغل على أى ماكينة: مفيش كيستور، مفيش توقيع،
 * مفيش جهاز. وده مهم لأن أسوأ عطل ممكن يحصل هو إن `keys.bin` يتلفّف بمفتاح مش مشتق من الـpin الثابت: الإصدار
 * بيطلع والمحتوى مقفول، ومفيش حاجة بتقول — إلا التست ده.
 *
 * مش بيسكت: `keys.bin` غايب = فشل (TestPaths.asset بيرمي)، وكل باك مشحون لازم يكون له DEK بيفتح، وكل DEK لازم
 * يبقى ٣٢ بايت، وأى pin تانى ما بيفتحش.
 */
class KeyRingReleaseWrapTest {
    private val pin = CertPolicy.EXPECTED_CERT_SHA256

    private fun keysText(): String {
        val f = TestPaths.asset("keys.bin")
        val t = f.readText(Charsets.US_ASCII)
        assertTrue("keys.bin header must be ZADKEYS1 (" + f.path + ")", t.startsWith("ZADKEYS1"))
        return t
    }

    /** أسماء الباكات اللى فى الملف، من أول خانة فى كل سطر. */
    private fun ids(t: String): List<String> =
        t.lines().drop(1).map { it.trim() }.filter { it.isNotEmpty() }
            .map { it.substringBefore(' ') }.filter { it.isNotBlank() }.distinct()

    @Test fun theReleasePinIsARealFingerprintNotAPlaceholder() {
        assertTrue("pin must be 64 lower-case hex chars: " + pin, Regex("^[0-9a-f]{64}$").matches(pin))
        assertTrue("pin must not be a placeholder", pin != "0".repeat(64) && pin != "00".repeat(32))
    }

    @Test fun everyShippedPackHasADekTheReleasePinUnwraps() {
        val t = keysText()
        val ids = ids(t)
        assertTrue("keys.bin lists no packs", ids.isNotEmpty())
        for (pack in Integrity.CORPUS_PACKS) {
            val id = pack.removeSuffix(".pack")
            assertTrue("keys.bin has no entry for the shipped pack " + id + " (entries: " + ids + ")", id in ids)
        }
        for (id in ids) {
            val dek = KeyRing.dekFor(t, id, pin)
            assertNotNull("the release pin unwraps nothing for '" + id + "'", dek)
            assertEquals("a DEK must be 32 bytes for '" + id + "'", 32, dek!!.size)
        }
    }

    @Test fun anotherPinUnwrapsNothing() {
        val t = keysText()
        for (id in ids(t)) {
            assertNull("'" + id + "' opened under a pin that is not the release one", KeyRing.dekFor(t, id, "ab".repeat(32)))
        }
    }
}
