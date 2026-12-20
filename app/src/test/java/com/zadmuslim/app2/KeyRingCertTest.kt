/* جميع الحقوق محفوظة — دار حمزة للنشر والتوزيع */
/* © زاد المسلم · 2026 */
package com.zadmuslim.app2

import java.security.SecureRandom
import javax.crypto.Cipher
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.SecretKeySpec
import org.junit.Assert.*
import org.junit.Test

/**
 * The property that makes the sealed content safe: the pack DEKs are wrapped under a key derived from the release
 * certificate, so the release certificate unwraps them and any other certificate unwraps nothing. Measured against
 * KeyRing's own unwrap path, with a keys.bin built here by the same format tools/zpk_encrypt.py writes.
 */
class KeyRingCertTest {
    private val releasePin = SignatureGuard.EXPECTED_CERT_SHA256
    private val wrongPin = "11".repeat(32)
    private val rnd = SecureRandom()

    private fun wrap(kek: ByteArray, dek: ByteArray): String {
        val shares = Array(3) { ByteArray(32).also { rnd.nextBytes(it) } }
        val last = ByteArray(32) { i -> (dek[i].toInt() xor shares[0][i].toInt() xor shares[1][i].toInt() xor shares[2][i].toInt()).toByte() }
        val packed = shares[0] + shares[1] + shares[2] + last
        val nonce = ByteArray(12).also { rnd.nextBytes(it) }
        val c = Cipher.getInstance("AES/GCM/NoPadding")
        c.init(Cipher.ENCRYPT_MODE, SecretKeySpec(kek, "AES"), GCMParameterSpec(128, nonce))
        c.updateAAD("keys.bin".toByteArray(Charsets.US_ASCII))
        return nonce.joinToString("") { "%02x".format(it) } + " " + c.doFinal(packed).joinToString("") { "%02x".format(it) }
    }

    private fun keysBin(pin: String, ids: List<String>): Pair<String, Map<String, ByteArray>> {
        val kek = KeyRing.kekCert(pin)
        val deks = ids.associateWith { ByteArray(32).also { b -> rnd.nextBytes(b) } }
        val sb = StringBuilder("ZADKEYS1\n")
        for ((id, dek) in deks) sb.append(id).append(' ').append(wrap(kek, dek)).append('\n')
        return sb.toString() to deks
    }

    @Test fun theReleaseCertificateUnwrapsThePackKeys() {
        val ids = listOf("zadlib_apk", "zadlib_vol2", "gap252")
        val (text, deks) = keysBin(releasePin, ids)
        assertEquals("the release certificate unwraps all three DEKs", 3, KeyRing.openWith(text, releasePin))
        assertEquals("all three are in the ring", 3, KeyRing.count)
        for ((id, dek) in deks) assertArrayEquals("$id DEK round-trips", dek, KeyRing.dek(id))
    }

    @Test fun anotherCertificateUnwrapsNothing() {
        val (text, _) = keysBin(releasePin, listOf("w1", "w2", "w3"))
        assertEquals("a wrong certificate opens no DEK", 0, KeyRing.openWith(text, wrongPin))
        for (id in listOf("w1", "w2", "w3")) assertNull("$id stays closed", KeyRing.dek(id))
    }

    @Test fun aTamperedEntryIsSkippedNotThrown() {
        val (text, _) = keysBin(releasePin, listOf("t1"))
        val lines = text.trim().split('\n').toMutableList()
        val parts = lines[1].split(' ')
        val blob = parts[2].toCharArray(); blob[10] = if (blob[10] == 'a') 'b' else 'a'
        lines[1] = parts[0] + " " + parts[1] + " " + String(blob)
        assertEquals("a flipped byte opens no DEK and does not throw", 0, KeyRing.openWith(lines.joinToString("\n") + "\n", releasePin))
    }

    @Test fun anUnknownHeaderOpensNothing() {
        assertEquals("a file that is not keys.bin opens nothing", 0, KeyRing.openWith("ZADKEYS2\nx 00 00\n", releasePin))
    }
}
