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
import java.io.RandomAccessFile
import java.util.zip.CRC32
import javax.crypto.Cipher
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.SecretKeySpec

/**
 * The reader is the door to the sealed content model: a pack must open when it is whole and hold the right key, and it
 * must refuse when it is not. This test builds its own v2 and v3 packs byte by byte from the format the reader parses,
 * so it fails if the writer side of the format and the reader drift apart.
 *
 * Six checks: v2 direct, v3 direct, v2 embedded, v3 embedded, missing key refused, wrong key refused.
 */
class ReaderRegressionTest {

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
        val ct = c.doFinal(comp)
        return nonce + ct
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
            index.putLong(o); index.putInt(chunks[i].size); index.putInt(crcOf(flat, i * chunkSize, minOf(chunkSize, total.toInt() - i * chunkSize)))
            o += chunks[i].size
        }
        var pathOff = 0; var start = 0L
        for (i in files.indices) {
            val name = paths[i].toByteArray(Charsets.UTF_8)
            index.putInt(pathOff); index.putInt(name.size); index.putLong(start); index.putLong(files[i].second.size.toLong())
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

    private fun writeTemp(bytes: ByteArray, base: Int = 0): Pair<File, Long> {
        val f = File.createTempFile("zpk-regression", ".pack")
        f.deleteOnExit()
        RandomAccessFile(f, "rw").use { raf ->
            raf.setLength((base + bytes.size).toLong())
            raf.seek(base.toLong()); raf.write(bytes)
        }
        return f to base.toLong()
    }

    private fun readAllDirect(f: File, version: Int, dek: ByteArray?) : Map<String, ByteArray> {
        RandomAccessFile(f, "r").use { raf ->
            ZpkReader(raf.channel, f.length(), 8L shl 20).use { r ->
                if (r.encrypted) { if (dek == null) fail("v3 pack opened without a key"); r.setKey("packA", dek!!) }
                assertEquals(version == 3, r.encrypted)
                return files.associate { it.first to r.readAll(it.first) }
            }
        }
    }

    private fun readAllEmbedded(f: File, base: Long, length: Long, version: Int, dek: ByteArray?): Map<String, ByteArray> {
        RandomAccessFile(f, "r").use { raf ->
            ZpkReader(raf.channel, length, 8L shl 20, base).use { r ->
                if (r.encrypted) { if (dek == null) fail("v3 pack opened without a key"); r.setKey("packA", dek!!) }
                assertEquals(version == 3, r.encrypted)
                return files.associate { it.first to r.readAll(it.first) }
            }
        }
    }

    @Test fun readerRegression() {
        val dek = ByteArray(32) { (it + 1).toByte() }
        val wrong = ByteArray(32) { (it + 99).toByte() }
        val v2 = build(2, files, 4096, null, "packA")
        val v3 = build(3, files, 4096, dek, "packA")
        var passed = 0

        // 1 + 2: direct
        val (f2, _) = writeTemp(v2)
        val got2 = readAllDirect(f2, 2, null)
        assertArrayEquals(files[0].second, got2[files[0].first]); assertArrayEquals(files[1].second, got2[files[1].first])
        passed++
        val (f3, _) = writeTemp(v3)
        val got3 = readAllDirect(f3, 3, dek)
        assertArrayEquals(files[0].second, got3[files[0].first]); assertArrayEquals(files[1].second, got3[files[1].first])
        passed++

        // 3 + 4: embedded at an offset, the way a pack inside the APK is read
        val base = 512
        val (fe2, _) = writeTemp(v2, base)
        val ge2 = readAllEmbedded(fe2, base.toLong(), v2.size.toLong(), 2, null)
        assertArrayEquals(files[0].second, ge2[files[0].first]); passed++
        val (fe3, _) = writeTemp(v3, base)
        val ge3 = readAllEmbedded(fe3, base.toLong(), v3.size.toLong(), 3, dek)
        assertArrayEquals(files[0].second, ge3[files[0].first]); passed++

        // 5: a v3 pack with no key must not open
        try { ZpkReader.open(f3, 8L shl 20, "packA", null); fail("v3 opened without a key") }
        catch (e: ZpkCorruptException) { assertTrue(e.message!!.contains("no key")); passed++ }

        // 6: a v3 pack with the wrong key must not open
        try { ZpkReader.open(f3, 8L shl 20, "packA", wrong); fail("v3 opened with the wrong key") }
        catch (e: ZpkCorruptException) { passed++ }

        println("ZPK_REGRESSION_PASS=" + passed + " v2/v3 direct+embedded, missing/wrong key refused")
        assertEquals(6, passed)
    }

    /** A pack header that claims more than 2 GiB must be refused at open, by name, before any chunk arithmetic. */
    @Test fun packAboveTwoGiBIsRefusedCleanlyAtTheHeader() {
        val total = 3L shl 30                       // 3 GiB: the last chunk length would overflow Int
        val cs = 4096
        val cc = ((total + cs - 1) / cs).toInt()
        val hb = java.nio.ByteBuffer.allocate(ZpkReader.HEADER + 4).order(java.nio.ByteOrder.LITTLE_ENDIAN)
        hb.putInt(0, 0x314B505A); hb.putInt(4, 2); hb.putInt(8, cs); hb.putInt(12, cc)
        hb.putInt(16, 1); hb.putLong(20, ZpkReader.HEADER.toLong()); hb.putLong(28, total)
        hb.putInt(36, crcOf(hb.array(), 0, 36))
        val (f, _) = writeTemp(hb.array())
        try { ZpkReader.open(f, 8L shl 20, "packA", null); fail("a 3 GiB pack opened") }
        catch (e: ZpkCorruptException) {
            assertTrue("the refusal names the limit, not a decode error: " + e.message, e.message!!.contains("2 GiB"))
            println("ZPK_TOTAL_GUARD " + e.message)
        }
        // the same header one byte under the limit must not be refused by this check
        val ok = hb.array()
        val fit = java.nio.ByteBuffer.wrap(ok).order(java.nio.ByteOrder.LITTLE_ENDIAN)
        fit.putLong(28, Int.MAX_VALUE.toLong()); fit.putInt(12, ((Int.MAX_VALUE.toLong() + cs - 1) / cs).toInt())
        fit.putInt(36, crcOf(ok, 0, 36))
        val (f2, _) = writeTemp(ok)
        try { ZpkReader.open(f2, 8L shl 20, "packA", null); fail("a 2 GiB pack with no body opened") }
        catch (e: ZpkCorruptException) { assertTrue("a 2 GiB header must fail later, not at the size check: " + e.message, !e.message!!.contains("2 GiB")) }
    }

}
