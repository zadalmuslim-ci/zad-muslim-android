package com.zadmuslim.app2

import com.zadmuslim.app2.Seal
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import javax.crypto.spec.SecretKeySpec

class SealS1Test {
    private val key = SecretKeySpec(ByteArray(32) { (it + 1).toByte() }, "AES")
    private val other = SecretKeySpec(ByteArray(32) { (it + 9).toByte() }, "AES")
    private val iv = ByteArray(12) { it.toByte() }
    private val plain = "مرحبا بالعالم".toByteArray(Charsets.UTF_8)

    @Test fun roundTripOk() {
        val blob = Seal.encrypt(key, plain, "enc/lock.reader", iv)
        val r = Seal.open(key, blob, "enc/lock.reader")
        assertTrue(r.ok)
        assertEquals(Seal.Fault.NONE, r.fault)
        assertArrayEquals(plain, r.plain)
    }

    @Test fun truncatedBlobSaysTooShort() {
        val blob = Seal.encrypt(key, plain, "a", iv).copyOf(20)
        val r = Seal.open(key, blob, "a")
        assertFalse(r.ok)
        assertEquals(Seal.Fault.TOO_SHORT, r.fault)
        assertTrue(r.why.contains("20"))
    }

    @Test fun flippedByteSaysTagMismatch() {
        val blob = Seal.encrypt(key, plain, "a", iv)
        blob[blob.size - 1] = (blob[blob.size - 1].toInt() xor 1).toByte()
        val r = Seal.open(key, blob, "a")
        assertFalse(r.ok)
        assertEquals(Seal.Fault.TAG_MISMATCH, r.fault)
    }

    @Test fun wrongAadSaysTagMismatch() {
        val blob = Seal.encrypt(key, plain, "enc/lock.reader", iv)
        assertEquals(Seal.Fault.TAG_MISMATCH, Seal.open(key, blob, "enc/viewmode").fault)
    }

    @Test fun wrongKeySaysTagMismatch() {
        val blob = Seal.encrypt(key, plain, "a", iv)
        assertEquals(Seal.Fault.TAG_MISMATCH, Seal.open(other, blob, "a").fault)
    }

    @Test fun legacyDecryptStillNull() {
        val blob = Seal.encrypt(key, plain, "a", iv)
        assertNull(Seal.decrypt(key, blob.copyOf(10), "a"))
        assertArrayEquals(plain, Seal.decrypt(key, blob, "a"))
    }
}
