/* جميع الحقوق محفوظة — دار حمزة للنشر والتوزيع */
/* © زاد المسلم · 2026 */
package zpk

import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test
import org.tukaani.xz.FinishableWrapperOutputStream
import org.tukaani.xz.LZMA2Options
import java.io.ByteArrayOutputStream
import java.io.File
import java.security.MessageDigest
import java.util.zip.CRC32
import javax.crypto.Cipher
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.SecretKeySpec

/**
 * Ten refusals that must never come back. Three are the manifest's own door (a repeated name, a name that walks out
 * of the pack, a name carrying a NUL); seven are the pack container (magic, header crc, index crc, truncation, a
 * flipped payload byte, an entry range past the data, a v3 pack opened with the wrong key).
 *
 * Every case builds its own bytes here, so it fails on the guard it names and not on a fixture that drifted.
 */
class ManifestSafetyTest {

    // ---- manifest text ----

    private fun sha256(b: ByteArray): String =
        MessageDigest.getInstance("SHA-256").digest(b).joinToString("") { "%02x".format(it) }

    /** A manifest that is correct in every way except what the caller puts in [lines]: n and the fingerprint are real. */
    private fun manifest(count: Int, lines: List<String>): String {
        val body = "ZPKMANIFEST2 " + count + "\n" + lines.joinToString("\n") + "\n"
        return body + "ZPKMANIFEST2-END " + sha256(body.toByteArray(Charsets.US_ASCII))
    }

    private fun line(hash: String, name: String) = hash + " " + name

    private val h1 = "a".repeat(64)
    private val h2 = "b".repeat(64)

    private fun refused(text: String, what: String): String {
        try {
            ZpkReader.parseManifest(text)
        } catch (e: ZpkManifestException) {
            return e.message ?: ""
        } catch (e: Throwable) {
            fail("$what threw ${e.javaClass.simpleName} instead of ZpkManifestException: ${e.message}")
        }
        fail("$what was accepted")
        return ""
    }

    @Test
    fun duplicateNameInManifestIsRefused() {
        // n counts the unique names, so the old size check cannot be the thing that catches it.
        val text = manifest(1, listOf(line(h1, "data/one.txt"), line(h2, "data/one.txt")))
        assertTrue("the duplicate was not the reason", refused(text, "a manifest with a repeated name").contains("duplicate"))
    }

    @Test
    fun pathTraversalNameInManifestIsRefused() {
        val text = manifest(1, listOf(line(h1, "../outside.txt")))
        assertTrue("the path was not the reason", refused(text, "a manifest name with ../").contains("safe path"))
    }

    @Test
    fun nulByteInManifestNameIsRefused() {
        val text = manifest(1, listOf(line(h1, "data/one\u0000.txt")))
        assertTrue("the NUL was not the reason", refused(text, "a manifest name with a NUL").contains("safe path"))
    }

    // ---- pack container ----

    private fun crcOf(b: ByteArray, off: Int = 0, len: Int = b.size): Int {
        val c = CRC32(); c.update(b, off, len); return c.value.toInt()
    }

    private fun lzma2(raw: ByteArray): ByteArray {
        val bos = ByteArrayOutputStream()
        val out = LZMA2Options(1).getOutputStream(FinishableWrapperOutputStream(bos))
        out.write(raw); out.finish(); out.close()
        return bos.toByteArray()
    }

    private fun seal(comp: ByteArray, dek: ByteArray, packId: String, n: Int, rawCrc: Int): ByteArray {
        val nonce = ByteArray(12) { (it * 7 + n + 1).toByte() }
        val aad = ("v3|" + packId + "|" + n + "|" + "%08x".format(rawCrc)).toByteArray(Charsets.US_ASCII)
        val c = Cipher.getInstance("AES/GCM/NoPadding")
        c.init(Cipher.ENCRYPT_MODE, SecretKeySpec(dek, "AES"), GCMParameterSpec(128, nonce))
        c.updateAAD(aad)
        return nonce + c.doFinal(comp)
    }

    /** Builds a pack exactly as the reader parses it: 40-byte header, contiguous chunks, index, index crc. */
    private fun build(version: Int, files: List<Pair<String, ByteArray>>, chunkSize: Int,
                      dek: ByteArray?, packId: String): ByteArray {
        val total = files.sumOf { it.second.size.toLong() }
        val cc = ((total + chunkSize - 1) / chunkSize).toInt()
        val flat = ByteArray(total.toInt())
        var p = 0
        for ((_, b) in files) { System.arraycopy(b, 0, flat, p, b.size); p += b.size }

        val chunks = ArrayList<ByteArray>(cc)
        for (i in 0 until cc) {
            val from = i * chunkSize
            val to = minOf((i + 1) * chunkSize, total.toInt())
            val raw = flat.copyOfRange(from, to)
            val comp = lzma2(raw)
            chunks.add(if (version == 3) seal(comp, dek!!, packId, i, crcOf(raw)) else comp)
        }

        val header = java.nio.ByteBuffer.allocate(ZpkReader.HEADER).order(java.nio.ByteOrder.LITTLE_ENDIAN)
        var off = ZpkReader.HEADER.toLong()
        for (ch in chunks) off += ch.size
        val indexOffset = off
        header.putInt(0, 0x314B505A)
        header.putInt(4, version)
        header.putInt(8, chunkSize)
        header.putInt(12, cc)
        header.putInt(16, files.size)
        header.putLong(20, indexOffset)
        header.putLong(28, total)
        header.putInt(36, crcOf(header.array(), 0, 36))

        val paths = files.map { it.first }
        val pool = paths.joinToString("").toByteArray(Charsets.UTF_8)
        val index = java.nio.ByteBuffer.allocate(cc * 16 + files.size * 32 + pool.size + 4)
            .order(java.nio.ByteOrder.LITTLE_ENDIAN)
        var o = ZpkReader.HEADER.toLong()
        for (i in 0 until cc) {
            index.putLong(o); index.putInt(chunks[i].size)
            index.putInt(crcOf(flat, i * chunkSize, minOf(chunkSize, total.toInt() - i * chunkSize)))
            o += chunks[i].size
        }
        var pathOff = 0; var start = 0L
        for (i in files.indices) {
            val name = paths[i].toByteArray(Charsets.UTF_8)
            index.putInt(pathOff); index.putInt(name.size); index.putLong(start)
            index.putLong(files[i].second.size.toLong())
            index.putInt(crcOf(files[i].second)); index.putInt(0)
            pathOff += name.size; start += files[i].second.size
        }
        index.put(pool)
        val idx = index.array()
        index.putInt(idx.size - 4, crcOf(idx, 0, idx.size - 4))

        val out = ByteArrayOutputStream()
        out.write(header.array()); for (ch in chunks) out.write(ch); out.write(index.array())
        return out.toByteArray()
    }

    private val files = listOf(
        "data/one.txt" to "الصلاة في المسجد".toByteArray(Charsets.UTF_8),
        "data/two.txt" to ByteArray(5000) { (it % 251).toByte() },
    )

    private fun tmp(bytes: ByteArray): File {
        val f = File.createTempFile("zpk_safety", ".pack")
        f.writeBytes(bytes)
        f.deleteOnExit()
        return f
    }

    /** Opens the bytes and reads every entry: a pack that is refused at open, or at the first read, passes. */
    private fun refusedPack(bytes: ByteArray, what: String): String {
        val f = tmp(bytes)
        try {
            ZpkReader.open(f).use { r ->
                for (name in r.paths) r.readAll(name)
            }
        } catch (e: ZpkCorruptException) {
            return e.message ?: ""
        } catch (e: Throwable) {
            fail("$what threw ${e.javaClass.simpleName} instead of ZpkCorruptException: ${e.message}")
        }
        fail("$what was accepted")
        return ""
    }

    private fun indexOffsetOf(b: ByteArray): Int =
        java.nio.ByteBuffer.wrap(b, 20, 8).order(java.nio.ByteOrder.LITTLE_ENDIAN).long.toInt()

    private fun fixIndexCrc(b: ByteArray) {
        val io = indexOffsetOf(b)
        val v = crcOf(b, io, b.size - io - 4)
        java.nio.ByteBuffer.wrap(b, b.size - 4, 4).order(java.nio.ByteOrder.LITTLE_ENDIAN).putInt(v)
    }

    @Test
    fun brokenMagicIsRefused() {
        val b = build(2, files, 4096, null, "p")
        b[0] = 0
        refusedPack(b, "a pack with a broken magic")
    }

    @Test
    fun brokenHeaderCrcIsRefused() {
        val b = build(2, files, 4096, null, "p")
        b[37] = (b[37] + 1).toByte()
        assertTrue("the header crc was not the reason", refusedPack(b, "a pack with a broken header crc").contains("header"))
    }

    @Test
    fun brokenIndexCrcIsRefused() {
        val b = build(2, files, 4096, null, "p")
        b[b.size - 1] = (b[b.size - 1] + 1).toByte()
        assertTrue("the index crc was not the reason", refusedPack(b, "a pack with a broken index crc").contains("index crc"))
    }

    @Test
    fun truncatedPackIsRefused() {
        val b = build(2, files, 4096, null, "p")
        refusedPack(b.copyOfRange(0, b.size - 40), "a truncated pack")
    }

    @Test
    fun flippedPayloadByteFailsOnRead() {
        val b = build(2, files, 4096, null, "p")
        b[ZpkReader.HEADER + 12] = (b[ZpkReader.HEADER + 12] + 1).toByte()
        refusedPack(b, "a pack with a flipped payload byte")
    }

    @Test
    fun entryRangeBeyondTotalIsRefused() {
        val b = build(2, files, 4096, null, "p")
        val io = indexOffsetOf(b)
        // index: chunkCount*16 header rows, then per file: pathOff, pathLen, start, len, crc, pad
        val cc = java.nio.ByteBuffer.wrap(b, 12, 4).order(java.nio.ByteOrder.LITTLE_ENDIAN).int
        val lenAt = io + cc * 16 + 16
        java.nio.ByteBuffer.wrap(b, lenAt, 8).order(java.nio.ByteOrder.LITTLE_ENDIAN).putLong(Long.MAX_VALUE / 4)
        fixIndexCrc(b)
        assertTrue("the range was not the reason", refusedPack(b, "a pack with an entry past the data").contains("range"))
    }

    @Test
    fun v3PackWithTheWrongKeyIsRefused() {
        val dek = ByteArray(32) { it.toByte() }
        val b = build(3, files, 4096, dek, "p")
        val f = tmp(b)
        try {
            ZpkReader.open(f, 8L shl 20, "p", ByteArray(32) { (it + 99).toByte() }).use { r ->
                for (name in r.paths) r.readAll(name)
            }
            fail("a v3 pack opened with the wrong key read its entries")
        } catch (e: ZpkCorruptException) {
            assertTrue("seal refusal", e is ZpkSealException || e.message!!.contains("seal") || e.message!!.contains("tag"))
        }
    }

    @Test
    fun theCorrectKeyStillReadsEveryEntry() {
        // The canary for the seven above: the same bytes with the right key must open and read clean.
        val dek = ByteArray(32) { it.toByte() }
        val b = build(3, files, 4096, dek, "p")
        ZpkReader.open(tmp(b), 8L shl 20, "p", dek).use { r ->
            assertEquals("entry set", files.map { it.first }.toSet(), r.paths)
            for ((name, want) in files) assertArrayEquals("bytes of $name", want, r.readAll(name))
        }
    }
}
