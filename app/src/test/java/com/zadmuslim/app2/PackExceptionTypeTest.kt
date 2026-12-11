package com.zadmuslim.app2

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.util.zip.CRC32

/**
 * The four pack failures the reader has to tell apart, each carrying its own type and its own user line.
 * No assets and no keys.bin: the pack is built here, and the sealed chunk is never decompressed (every case
 * below fails in the seal or in the manifest, before any LZMA2 work).
 */
class PackExceptionTypeTest {
    @get:Rule val tmp = TemporaryFolder()
    private val id = "t1"
    private val dek = ByteArray(32) { 3 }
    private val payload = ByteArray(64) { 0x5A }

    private fun crc(b: ByteArray, o: Int = 0, n: Int = b.size) = CRC32().also { it.update(b, o, n) }.value.toInt()

    /** A v3 pack with one sealed chunk and one file entry, laid out exactly as ZpkReader parses it. */
    private fun v3(flipAt: Int = -1): File {
        val cs = 4096
        val aad = ("v3|" + id + "|0|" + "%08x".format(crc(payload))).toByteArray(Charsets.US_ASCII)
        val nonce = ByteArray(12) { (it + 1).toByte() }
        val c = javax.crypto.Cipher.getInstance("AES/GCM/NoPadding")
        c.init(javax.crypto.Cipher.ENCRYPT_MODE, javax.crypto.spec.SecretKeySpec(dek, "AES"), javax.crypto.spec.GCMParameterSpec(128, nonce))
        c.updateAAD(aad)
        val sealed = nonce + c.doFinal(payload)
        if (flipAt >= 0) sealed[flipAt] = (sealed[flipAt].toInt() xor 1).toByte()
        val name = "a.txt".toByteArray(Charsets.US_ASCII)
        val io = 40 + sealed.size
        val ib = ByteBuffer.allocate(16 + 32 + name.size).order(ByteOrder.LITTLE_ENDIAN)
        ib.putLong(40L); ib.putInt(sealed.size); ib.putInt(crc(payload))
        ib.putInt(0); ib.putInt(name.size); ib.putLong(0L); ib.putLong(payload.size.toLong()); ib.putInt(crc(payload)); ib.putInt(0)
        ib.put(name)
        val idxBody = ib.array()
        val idx = idxBody + ByteBuffer.allocate(4).order(ByteOrder.LITTLE_ENDIAN).putInt(crc(idxBody)).array()
        val h = ByteBuffer.allocate(40).order(ByteOrder.LITTLE_ENDIAN)
        h.putInt(0x314B505A); h.putInt(3); h.putInt(cs); h.putInt(1); h.putInt(1)
        h.putLong(io.toLong()); h.putLong(payload.size.toLong()); h.putInt(crc(h.array(), 0, 36))
        val f = File(tmp.root, "t.pack"); f.writeBytes(h.array() + sealed + idx)
        return f
    }

    private fun thrown(f: File, key: ByteArray?): Throwable? = runCatching {
        val r = zpk.ZpkReader.open(f, 8L shl 20)
        try { key?.let { r.setKey(id, it) }; r.readAll("a.txt") } finally { r.close() }
    }.exceptionOrNull()

    @Test fun a_missing_key_is_not_damage() {
        val e = thrown(v3(), null)
        assertTrue("null key -> " + e, e is zpk.ZpkNoKeyException)
        assertEquals(PackFault.NO_KEY, PackFault.of(e!!))
        assertEquals("no-key", PackFault.tag(e))
    }

    @Test fun a_wrong_key_and_a_flipped_byte_are_the_same_type() {
        val wrong = thrown(v3(), ByteArray(32) { 9 })
        assertTrue("wrong key -> " + wrong, wrong is zpk.ZpkSealException)
        val flipped = thrown(v3(flipAt = 13), dek)   // one bit inside the sealed chunk
        assertTrue("flipped byte -> " + flipped, flipped is zpk.ZpkSealException)
        assertEquals("AES-GCM cannot tell them apart, so the type must not pretend it can",
            wrong!!.message, flipped!!.message)
        assertEquals(PackFault.SEALED, PackFault.of(flipped))
        assertEquals("seal", PackFault.tag(flipped))
    }

    /** body + its own fingerprint, so a shape can be broken in exactly one place. */
    private fun sealed(body: String): String = body + "ZPKMANIFEST2-END " +
        java.security.MessageDigest.getInstance("SHA-256").digest(body.toByteArray(Charsets.US_ASCII))
            .joinToString("") { "%02x".format(it) } + "\n"

    @Test fun every_broken_manifest_shape_has_its_own_type() {
        val good = "ZPKMANIFEST2 1\n" + "ab".repeat(32) + " a.txt\n"
        val fp = java.security.MessageDigest.getInstance("SHA-256")
            .digest(good.toByteArray(Charsets.US_ASCII)).joinToString("") { "%02x".format(it) }
        val valid = good + "ZPKMANIFEST2-END " + fp + "\n"
        assertEquals(1, zpk.ZpkReader.parseManifest(valid).size)
        val broken = listOf(
            "manifest empty" to "",
            "manifest header" to valid.replaceFirst("ZPKMANIFEST2 1", "ZPKMANIFEST3 1"),
            "manifest end" to valid.replaceFirst("ZPKMANIFEST2-END", "ZPKMANIFEST2-STOP"),
            "manifest fingerprint" to valid.replaceFirst(Regex("ZPKMANIFEST2-END [0-9a-f]+"), "ZPKMANIFEST2-END " + "00".repeat(32)),
            // these two carry a correct fingerprint, so the only thing wrong is the line itself
            "manifest line without name or hash" to sealed("ZPKMANIFEST2 1\nnohash\n"),
            "manifest count" to sealed("ZPKMANIFEST2 2\n" + "ab".repeat(32) + " a.txt\n")
        )
        for ((want, text) in broken) {
            val e = runCatching { zpk.ZpkReader.parseManifest(text) }.exceptionOrNull()
            assertTrue(want + " -> " + e, e is zpk.ZpkManifestException)
            assertEquals(want, want, e!!.message)
            assertEquals(PackFault.MANIFEST, PackFault.of(e))
        }
    }

    @Test fun a_range_type_is_a_request_error_not_damage() {
        val e = zpk.ZpkRangeException("file too large")
        assertEquals(PackFault.OUT_OF_RANGE, PackFault.of(e))
        assertEquals("range", PackFault.tag(e))
        assertNull("a plain exception is not a pack fault", PackFault.of(RuntimeException("x")))
    }

    @Test fun a_pack_above_two_gibibytes_never_reaches_a_file_entry() {
        // The header cap is what makes the two "file too large" checks unreachable: no entry can exceed `total`.
        val h = ByteBuffer.allocate(40).order(ByteOrder.LITTLE_ENDIAN)
        h.putInt(0x314B505A); h.putInt(2); h.putInt(8 shl 20); h.putInt(320); h.putInt(1)
        h.putLong(40L); h.putLong(2_684_354_560L); h.putInt(crc(h.array(), 0, 36))
        val f = File(tmp.root, "big.pack"); f.writeBytes(h.array() + ByteArray(64))
        val e = runCatching { zpk.ZpkReader.open(f, 8L shl 20) }.exceptionOrNull()
        assertTrue("2.5 GiB header -> " + e, e is zpk.ZpkCorruptException)
        assertTrue("must not be reported as a range request: " + e, e !is zpk.ZpkRangeException)
    }
}
