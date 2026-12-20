/* جميع الحقوق محفوظة — دار حمزة للنشر والتوزيع */
/* © زاد المسلم · 2026 */
package zpk

import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test
import java.io.File
import java.security.MessageDigest

/**
 * 2026-12-11: الشجرة كان فيها قارئ بس، وأي تحديث محتوى كان بيتبنى بالإيد. `tools/zpk_write.py` هو الكاتب،
 * والملف ده بيثبت إن الباك اللي بيطلعه **القارئ نفسه** (`ZpkReader`) بيفتحه ويرجّع كل مدخل بايت-ببايت،
 * وإن البصمة اللي الكاتب بيثبتها في المانيفست هي اللي القارئ بيقارن بها (`setManifest`).
 *
 * العينة متولّدة بالأمر ده (مش مكتوبة بالإيد — أعِد توليدها بدل ما تعدّل البايتات):
 *
 *   python3 tools/zpk_write.py --from-dir zpk/src/test/resources/zpk_writer_src \
 *       --out zpk/src/test/resources/zpk_writer.pack \
 *       --manifest-out zpk/src/test/resources/zpk_writer.manifest \
 *       --chunk-size 4096 --preset 1 --verify --repro
 *   base64 -w0 zpk/src/test/resources/zpk_writer.pack > zpk/src/test/resources/zpk_writer.pack.b64
 *
 * الباك نفسه محفوظ base64 (‏`.pack.b64`) مش ثنائي: الباتش لازم يفضل نصي ويتطبّق بـ`patch -p1`،
 * وملف ثنائي في الشجرة بيكسر المراجعة. الفك في التست بـ`java.util.Base64`.
 *
 * البصمة تحت بتقفل الحتمية: نفس المدخلات ⇒ نفس البايتات. أي تغيير في الكاتب أو في liblzma بيغيّر البصمة،
 * فالتست بيسقط ويقول إن العينة بقت قديمة — بدل ما تفضل شهادة على نسخة مش موجودة.
 */
class ZpkWriterRoundTripTest {
    private val packSha256 = "88c14c4087ce05c221825fdfff4fdf0583ea3d622f300607c8cfb2afb16b70b5"
    private val entries = listOf(
        "data/arabic.txt",
        "data/big.txt",              // 9000 حرف: بيقطع أكتر من شريحة عند chunkSize=4096
        "data/deep/nested/x.js",
        "data/hello.txt"
    )

    private fun resource(name: String): ByteArray =
        javaClass.classLoader!!.getResourceAsStream(name)?.use { it.readBytes() }
            ?: throw AssertionError("missing test resource: $name")

    private fun sha256(b: ByteArray) = MessageDigest.getInstance("SHA-256").digest(b)
        .joinToString("") { "%02x".format(it) }

    /** ZpkReader بيقرا من FileChannel، فالـresource بيتنسخ لملف مؤقت مرة واحدة. */
    private fun packBytes(): ByteArray =
        java.util.Base64.getMimeDecoder().decode(String(resource("zpk_writer.pack.b64"), Charsets.US_ASCII))

    private fun packFile(): File {
        val f = File.createTempFile("zpk-writer-", ".pack")
        f.deleteOnExit()
        f.outputStream().use { o -> o.write(packBytes()) }
        return f
    }

    @Test
    fun packIsByteForByteTheOneTheWriterBuilt() {
        assertEquals("the committed fixture is not what tools/zpk_write.py builds today",
            packSha256, sha256(packBytes()))
    }

    @Test
    fun readerReturnsEveryEntryByteIdenticalToItsSource() {
        ZpkReader.open(packFile()).use { r ->
            assertEquals("entry set", entries.toSet(), r.paths)
            for (name in entries) {
                val want = resource("zpk_writer_src/$name")
                assertEquals("index length of $name", want.size.toLong(), r.length(name))
                assertArrayEquals("bytes of $name", want, r.readAll(name))
            }
        }
    }

    @Test
    fun manifestFromTheWriterIsWhatTheReaderParses() {
        val text = String(resource("zpk_writer.manifest"), Charsets.US_ASCII)
        val m = ZpkReader.parseManifest(text)
        assertEquals("manifest entry count", entries.size, m.size)
        ZpkReader.open(packFile()).use { r ->
            r.setManifest(m)
            for (name in entries) r.readAll(name)      // كل مدخل لازم يطابق بصمته
        }
        // كاناري: بصمة واحدة متلاعب فيها لازم ترفض، مش تعدي بصمت
        val bad = HashMap(m)
        val k = entries.first()
        bad[k] = (if (m[k]!!.startsWith("0")) "1" else "0") + m[k]!!.substring(1)
        ZpkReader.open(packFile()).use { r ->
            r.setManifest(bad)
            try {
                r.readAll(k)
                fail("a flipped manifest hash was accepted for $k")
            } catch (e: ZpkManifestException) {
                assertTrue(e.message!!.contains("sha256"))
            }
        }
    }
}
