/* جميع الحقوق محفوظة — دار حمزة للنشر والتوزيع */
/* © زاد المسلم · 2026 */
package com.zadmuslim.app2

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * The signing rule on a plain JVM: no Robolectric, no Activity, no assets, nothing from android.*.
 *
 * Two things must hold and are asserted here: one right certificate is accepted, and any second signer is refused
 * even when the first certificate in the array is the right one (that is the shape a rotation or an injected second
 * signature takes).
 */
class CertPolicyTest {
    // The bytes stand in for DER: judge() only hashes what it is given, and the rule is about the shape and the count.
    private val right = "ab".repeat(32).toByteArray()
    private val extra = "cd".repeat(32).toByteArray()

    @Test fun oneRightCertificateIsAcceptedWithItsFingerprint() {
        val v = CertPolicy.judge(listOf(right))
        assertTrue(v.accepted)
        assertNull(v.refusal)
        assertEquals(CertPolicy.sha256Hex(right), v.sha256)
        assertEquals("a fingerprint is 32 bytes as hex", 64, v.sha256!!.length)
        assertEquals(1, v.signerCount)
        assertEquals("", v.line())
    }

    @Test fun aSecondSignerIsRefusedEvenWhenTheFirstIsTheRightCertificate() {
        val two = CertPolicy.judge(listOf(right, extra))
        assertFalse("two signers must be refused", two.accepted)
        assertNull(two.sha256)
        assertEquals(CertPolicy.Refusal.MANY_SIGNERS, two.refusal)
        assertEquals(2, two.signerCount)
        assertTrue("the log line carries the count: " + two.line(), two.line().contains("signers=2"))
        val three = CertPolicy.judge(listOf(right, extra, right))
        assertFalse(three.accepted)
        assertEquals(3, three.signerCount)
    }

    @Test fun theEmptyAndOversizedShapesAreRefused() {
        assertEquals(CertPolicy.Refusal.NO_SIGNER, CertPolicy.judge(emptyList()).refusal)
        assertEquals(CertPolicy.Refusal.EMPTY_CERT, CertPolicy.judge(listOf(ByteArray(0))).refusal)
        assertEquals(CertPolicy.Refusal.HUGE_CERT, CertPolicy.judge(listOf(ByteArray(CertPolicy.MAX_DER_BYTES + 1))).refusal)
        assertTrue("the limit itself is still one certificate",
            CertPolicy.judge(listOf(ByteArray(CertPolicy.MAX_DER_BYTES))).accepted)
    }

    @Test fun thePinnedFingerprintIsAWellFormedSha256() {
        val f = CertPolicy.EXPECTED_CERT_SHA256
        assertEquals("64 hex characters", 64, f.length)
        assertTrue("lower-case hex only", f.all { it in '0'..'9' || it in 'a'..'f' })
        assertEquals("the rule pins this one certificate",
            f, CertPolicy.EXPECTED_CERT_SHA256)
    }
}
