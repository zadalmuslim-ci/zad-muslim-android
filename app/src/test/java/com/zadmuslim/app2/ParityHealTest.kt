package com.zadmuslim.app2

import org.junit.After
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.File
import java.nio.file.Files
import java.security.MessageDigest

/**
 * تكافؤ الـAPK — الإصلاح التيارى والحالات الـ١٢ اللى المالك طلبها.
 *
 * كل رقم/بايت هنا بيتولّد جوه التست، مفيش أى اعتماد على أصول مشحونة.
 * **الحالات ١١ (صلاحيات مقفولة) و١٢ (قرص ممتلئ) مش مقيسة هنا** — محتاجة جهاز/صلاحيات،
 * واللى بيتقاس هو إن الفشل بيرجّع false بهدوء مش استثناء.
 */
class ParityHealTest {
    private lateinit var root: File
    /** اسم أساسى حقيقى — `Parity.write` بيرفض أى اسم مش فى `DataStore.ESSENTIAL`. */
    private val name = "basmala.txt"

    @Before fun setUp() { root = Files.createTempDirectory("parity").toFile() }
    @After fun tearDown() { root.deleteRecursively() }

    private fun bytes(size: Int, seed: Int = 7): ByteArray {
        val b = ByteArray(size)
        var x = seed
        for (i in b.indices) { x = x * 1103515245 + 12345; b[i] = (x ushr 16).toByte() }
        return b
    }

    private fun sha(b: ByteArray): String =
        MessageDigest.getInstance("SHA-256").digest(b).joinToString("") { String.format("%02x", it) }

    private fun src(size: Int, seed: Int = 7): File =
        File(root, name).apply { writeBytes(bytes(size, seed)) }

    private fun p8(): File = File(File(root, "parity"), name + ".p8")

    private fun heal(srcBytes: ByteArray, want: String): Pair<Boolean, ByteArray> {
        val out = ByteArrayOutputStream()
        val ok = Parity.healStream({ ByteArrayInputStream(srcBytes) }, p8().inputStream(), want, out)
        return ok to out.toByteArray()
    }

    @Test fun oneBadChunkIsHealed() {
        val f = src(300_000)
        assertTrue("التكافؤ اتكتب", Parity.write(root, name, f))
        val original = f.readBytes()
        val corrupt = original.copyOf()
        corrupt[1000] = (corrupt[1000].toInt() xor 0xFF).toByte()
        val (ok, out) = heal(corrupt, sha(original))
        assertTrue("شريحة واحدة تالفة ⇒ بتتصلح", ok)
        assertArrayEquals("الناتج = الأصل بالبايت", original, out)
    }

    @Test fun twoBadChunksInTheSameGroupAreRefused() {
        val f = src(300_000)
        assertTrue(Parity.write(root, name, f))
        val original = f.readBytes()
        val corrupt = original.copyOf()
        // الشريحة ٠ والشريحة ١ فى نفس المجموعة (GROUP = 8)
        corrupt[10] = (corrupt[10].toInt() xor 0xFF).toByte()
        corrupt[300_000 / 2] = (corrupt[300_000 / 2].toInt() xor 0xFF).toByte()
        val (ok, _) = heal(corrupt, sha(original))
        assertFalse("اتنين تالفين ⇒ مرفوض", ok)
    }

    @Test fun twoBadChunksInDifferentGroupsAreRefusedToo() {
        val f = src(300_000)
        assertTrue(Parity.write(root, name, f))
        val original = f.readBytes()
        val corrupt = original.copyOf()
        corrupt[10] = (corrupt[10].toInt() xor 0xFF).toByte()
        corrupt[290_000] = (corrupt[290_000].toInt() xor 0xFF).toByte()
        val (ok, _) = heal(corrupt, sha(original))
        assertFalse("سلسلة واحدة لكل مجموعة ⇒ شريحتين مرفوضتين", ok)
    }

    @Test fun truncatedAssetIsRefused() {
        val f = src(300_000)
        assertTrue(Parity.write(root, name, f))
        val original = f.readBytes()
        val (ok, _) = heal(original.copyOf(200_000), sha(original))
        assertFalse("أصل مقصوص ⇒ مرفوض", ok)
    }

    @Test fun wrongSizeFromAnOldVersionIsRefused() {
        val f = src(300_000)
        assertTrue(Parity.write(root, name, f))
        val other = bytes(120_000, seed = 9)
        val (ok, _) = heal(other, sha(bytes(120_000, seed = 9)))
        assertFalse("أصل من إصدار قديم ⇒ مرفوض", ok)
    }

    @Test fun unreadableSourceIsRefusedQuietly() {
        val f = src(300_000)
        assertTrue(Parity.write(root, name, f))
        val out = ByteArrayOutputStream()
        val ok = Parity.healStream({ throw java.io.IOException("مقفول") }, p8().inputStream(), sha(f.readBytes()), out)
        assertFalse("مصدر مقفول ⇒ false مش استثناء", ok)
    }

    @Test fun corruptParityHeaderIsRefused() {
        val f = src(300_000)
        assertTrue(Parity.write(root, name, f))
        val original = f.readBytes()
        val corrupt = original.copyOf()
        corrupt[10] = (corrupt[10].toInt() xor 0xFF).toByte()
        p8().writeText("مش صيغة تكافؤ\n")
        val (ok, _) = heal(corrupt, sha(original))
        assertFalse("تكافؤ تالف ⇒ مرفوض", ok)
    }

    @Test fun missingParityIsRefused() {
        val f = src(300_000)
        val original = f.readBytes()
        assertFalse("مفيش تكافؤ", p8().isFile)
        assertFalse("ملف قرص ناقص ⇒ heal بيتجاهل بهدوء", Parity.heal(root, name, f, sha(original), original.size.toLong()))
    }

    @Test fun diskFileWithOneBadChunkIsHealedFromDiskParity() {
        val f = src(300_000)
        assertTrue(Parity.write(root, name, f))
        val original = f.readBytes()
        val corrupt = original.copyOf()
        corrupt[123_456] = (corrupt[123_456].toInt() xor 0x55).toByte()
        f.writeBytes(corrupt)
        assertTrue("تكافؤ القرص بيصلح الملف", Parity.heal(root, name, f, sha(original), original.size.toLong()))
        assertArrayEquals(original, f.readBytes())
    }

    @Test fun adaptiveChunkKeepsSmallFilesSmall() {
        // ٧٣ بايت (basmala.txt الحقيقى): قبل القرار كان بيدفع ٢٦٢,١٤٤ بايت.
        val small = File(root, "basmala.txt").apply { writeBytes(bytes(73)) }
        assertTrue(Parity.write(root, name, small))
        val size = p8().length()
        assertTrue("تكافؤ ٧٣ بايت صغير: " + size, size < 200)
        assertEquals("الشريحة فى الرأس = حجم الملف", 73, p8().readLines()[0].split(' ')[2].toInt())
    }
}
