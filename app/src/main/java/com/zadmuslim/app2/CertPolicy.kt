/* جميع الحقوق محفوظة — دار حمزة للنشر والتوزيع */
/* © زاد المسلم · 2026 */
package com.zadmuslim.app2

import java.security.MessageDigest

/**
 * The signing-certificate rule on its own: no Android, no logging, no side effects.
 *
 * It lives here so the same rule runs in the app and in a plain JVM test (the Robolectric suite is too heavy for
 * the machine that builds this). This app ships with exactly one signature, so anything that is not exactly one
 * sane certificate is "not our build": no signer, a second signer, an empty DER blob, an oversized one.
 */
object CertPolicy {
    /** The release signing certificate the app is pinned to. */
    const val EXPECTED_CERT_SHA256 = "0bb9dec6d28a69d2bd2db165cf4e4997b14ffd1b853d5c9a614b6a986113aad4"

    /** No certificate this app was ever signed with is larger than this. */
    const val MAX_DER_BYTES = 8192

    /** Why a signer set was refused. */
    enum class Refusal { NO_SIGNER, MANY_SIGNERS, EMPTY_CERT, HUGE_CERT }

    /** The verdict for one signer set: the fingerprint when accepted, or the reason it was refused. */
    class Verdict(val sha256: String?, val refusal: Refusal?, val signerCount: Int) {
        val accepted: Boolean get() = sha256 != null
        /** The line the app logs for a refusal; empty when accepted. */
        fun line(): String = when (refusal) {
            null -> ""
            Refusal.NO_SIGNER -> "signers=0 — not this build"
            Refusal.MANY_SIGNERS -> "signers=" + signerCount + " — not this build"
            Refusal.EMPTY_CERT -> "certificate bytes=0 — refused"
            Refusal.HUGE_CERT -> "certificate bytes above " + MAX_DER_BYTES + " — refused"
        }
    }

    /** Exactly one signer with a sane DER certificate, or a refusal. */
    fun judge(signers: List<ByteArray>): Verdict {
        if (signers.isEmpty()) return Verdict(null, Refusal.NO_SIGNER, 0)
        if (signers.size > 1) return Verdict(null, Refusal.MANY_SIGNERS, signers.size)
        val der = signers[0]
        if (der.isEmpty()) return Verdict(null, Refusal.EMPTY_CERT, 1)
        if (der.size > MAX_DER_BYTES) return Verdict(null, Refusal.HUGE_CERT, 1)
        return Verdict(sha256Hex(der), null, 1)
    }

    /** Lower-case hex SHA-256 of the certificate bytes, the same form as [EXPECTED_CERT_SHA256]. */
    /** Test-facing alias. The one implementation is the top-level sha256Hex in Guard.kt. */
    fun sha256Hex(b: ByteArray): String = com.zadmuslim.app2.sha256Hex(b)
}
