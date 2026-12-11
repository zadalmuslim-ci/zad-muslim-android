package com.zadmuslim.app2

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File

class KeyRingRecoveryTest {
    @get:Rule val tmp = TemporaryFolder()
    private val pin = "PIN"

    private fun hex(b: ByteArray) = b.joinToString("") { "%02x".format(it) }

    /** keys.bin exactly as KeyRing.open() expects it: four 32-byte shares XORed into one DEK. */
    private fun bin(): String {
        val kek = KeyRing.kekCert(pin)
        val sb = StringBuilder("ZADKEYS1\n")
        for (id in listOf("p1", "p2")) {
            val dek = ByteArray(32).also { java.security.SecureRandom().nextBytes(it) }
            val q = Array(4) { ByteArray(32).also { a -> java.security.SecureRandom().nextBytes(a) } }
            for (i in 0 until 32) q[3][i] = (q[0][i].toInt() xor q[1][i].toInt() xor q[2][i].toInt() xor dek[i].toInt()).toByte()
            val shares = ByteArray(128)
            for (k in 0 until 4) System.arraycopy(q[k], 0, shares, k * 32, 32)
            val nonce = ByteArray(12).also { java.security.SecureRandom().nextBytes(it) }
            val c = javax.crypto.Cipher.getInstance("AES/GCM/NoPadding")
            c.init(javax.crypto.Cipher.ENCRYPT_MODE, javax.crypto.spec.SecretKeySpec(kek, "AES"), javax.crypto.spec.GCMParameterSpec(128, nonce))
            c.updateAAD("keys.bin".toByteArray(Charsets.US_ASCII))
            sb.append(id).append(' ').append(hex(nonce)).append(' ').append(hex(c.doFinal(shares))).append('\n')
        }
        return sb.toString()
    }

    @Test fun a_keys_file_that_will_not_open_falls_back_to_keys_bin() {
        val dir = tmp.root
        KeyRing.forget(); KeyHolder.persistentForTest()
        assertTrue(KeyRing.loadFrom(dir, pin) { bin() })
        assertEquals(2, KeyRing.count)
        assertTrue("first run must persist the re-wrapped keys", File(dir, "keys.enc").isFile)
        KeyRing.forget(); KeyHolder.persistentForTest()
        assertTrue("must re-open from keys.bin", KeyRing.loadFrom(dir, pin) { bin() })
        assertEquals(2, KeyRing.count)
    }

    @Test fun keys_file_is_not_written_without_a_persistent_device_key() {
        KeyRing.forget(); KeyHolder.simulateKeystoreFailure()
        assertTrue("the content must still open from keys.bin", KeyRing.loadFrom(tmp.root, pin) { bin() })
        assertEquals(2, KeyRing.count)
        assertFalse("no file the next launch can never decrypt", File(tmp.root, "keys.enc").isFile)
    }

    @Test fun keys_file_is_not_written_in_safe_mode() {
        KeyRing.forget(); KeyHolder.resetAfterTest(); SafeMode.reset(); SafeMode.on = true
        try {
            assertTrue(KeyRing.loadFrom(tmp.root, pin) { bin() })
            assertFalse(File(tmp.root, "keys.enc").isFile)
        } finally { SafeMode.reset() }
    }

    @Test fun hmac_cache_is_not_written_without_a_persistent_device_key() {
        KeyHolder.simulateKeystoreFailure()
        val f = File(tmp.root, "data.sums")
        HmacManifest.save(f, mapOf("a.js" to HmacManifest.Entry(10, 1, "aa")))
        assertFalse("a cache the next launch cannot verify is worse than none", f.isFile)
    }

    @Test fun hmac_cache_round_trips_when_the_key_is_stable() {
        KeyHolder.resetAfterTest()
        val f = File(tmp.root, "data.sums")
        HmacManifest.save(f, mapOf("a.js" to HmacManifest.Entry(10, 1, "aa"), "b.js" to HmacManifest.Entry(20, 2, "bb")))
        assertEquals(2, HmacManifest.load(f).size)
    }

    @Test fun keys_file_is_not_written_with_an_in_memory_key() {
        KeyRing.forget(); KeyHolder.resetAfterTest()
        assertTrue("the content must still open from keys.bin", KeyRing.loadFrom(tmp.root, pin) { bin() })
        assertEquals(2, KeyRing.count)
        assertFalse("an in-memory key must never seal a file", File(tmp.root, "keys.enc").isFile)
        assertTrue("the state line must not claim a device key: " + KeyRing.state,
            KeyRing.state.contains("software") && !KeyRing.state.contains("device key"))
    }

    @Test fun the_state_line_names_the_device_key_only_when_the_key_is_persistent() {
        KeyRing.forget(); KeyHolder.persistentForTest()
        assertTrue(KeyRing.loadFrom(tmp.root, pin) { bin() })
        assertTrue("state must say device key: " + KeyRing.state, KeyRing.state.contains("device key"))
        assertTrue(File(tmp.root, "keys.enc").isFile)
    }
}
