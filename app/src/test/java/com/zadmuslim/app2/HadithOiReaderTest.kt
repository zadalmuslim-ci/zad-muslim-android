/* جميع الحقوق محفوظة — دار حمزة للنشر والتوزيع */
/* © زاد المسلم · 2026 */
package com.zadmuslim.app2

import java.io.File
import java.util.Base64
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import zpk.ZpkReader

/**
 * 2026-12-11: شاشات الحديث كانت بتقرا `data/had_*.js` (فورمات `window.HAD_X` القديم) وهو مش في الشجرة،
 * فبقت على قارئ المكتبة بمفاتيح الكتالوج. التست ده بيثبت الشرط اللي طلبه صاحب القرار:
 * **الشاشة بتقرا السجل الصح من المفتاح الصح** — بباك تجريبي صغير (مدخلين) مبني بـ`tools/zpk_write.py`:
 *
 *   python3 tools/zpk_write.py --from-dir /tmp/oi_small --out had_oi_small.pack \
 *       --manifest-out had_oi_small.manifest --chunk-size 4096 --preset 1 --verify
 *
 * النصوص في الباك علامات (`نص-معروف-١` …) مش محتوى حقيقي: التست بيقيس المسار، مش الكتاب.
 * البصمة تحت بتقفل العينة: لو الباك اتغيّر، التست بيسقط ويقول إن العينة بقت قديمة.
 */
class HadithOiReaderTest {
    private val packSha256 = "3a383cb2454d86a5f839667e737d5d12658d7645a1e2bfdbe86532dafa1ffa26"

    private fun resource(name: String): ByteArray =
        javaClass.classLoader!!.getResourceAsStream(name)?.use { it.readBytes() }
            ?: throw AssertionError("missing test resource: $name")

    private fun sha256(b: ByteArray) = java.security.MessageDigest.getInstance("SHA-256").digest(b)
        .joinToString("") { "%02x".format(it) }

    /** كتالوج مصغّر بنفس شكل `oi_books.json`: كتابان، بمفاتيح الكتالوج الحقيقية. */
    private val catalogue = """
        {"cats":{"sunna":["الحديث","الحديث"]},"tibbStrip":"","books":[
          {"key":"bk110","cat":"sunna","name":"صحيح البخاري","n":6},
          {"key":"ms109","cat":"sunna","name":"صحيح مسلم","n":4}]}
    """.trimIndent()

    @Test fun libraryReaderReturnsTheRecordOfItsOwnKey() {
        val pack = Base64.getMimeDecoder().decode(String(resource("had_oi_small.pack.b64"), Charsets.US_ASCII))
        assertEquals("العينة مش هي اللي التست اتبنى عليها — أعِد توليدها بالأمر اللي فوق", packSha256, sha256(pack))
        val f = File.createTempFile("had_oi_small", ".pack")
        f.deleteOnExit(); f.writeBytes(pack)
        val prev = BookPack.reader
        try {
            ZpkReader.open(f).use { r ->
                r.setManifest(ZpkReader.parseManifest(String(resource("had_oi_small.manifest"), Charsets.US_ASCII)))
                BookPack.reader = r

                val lib = Oi.load(catalogue)
                assertNotNull("الكتالوج المصغّر لازم يتقرأ", lib)
                val bk = lib!!.book("bk110"); val ms = lib.book("ms109")
                assertNotNull("مفتاح bk110 لازم يلاقي كتابه", bk)
                assertNotNull("مفتاح ms109 لازم يلاقي كتابه", ms)
                assertEquals("مسار مجلد bk110", "data/oi_lz/bk11001.lzma", Oi.volumePath(bk!!, 1))
                assertEquals("مسار مجلد ms109", "data/oi_lz/ms10901.lzma", Oi.volumePath(ms!!, 1))

                val bkSecs = Oi.sections(bk, 1)
                val msSecs = Oi.sections(ms, 1)
                assertNotNull("bk110 مجلد ١ لازم يفتح", bkSecs)
                assertNotNull("ms109 مجلد ١ لازم يفتح", msSecs)
                assertEquals("عدد سجلات bk110", 2, bkSecs!!.size)
                assertEquals("سجل bk110 الأول", "نص-معروف-١", bkSecs[0].text)
                assertEquals("عنوان سجل bk110 التاني", "باب تجريبي ب", bkSecs[1].title)
                assertEquals("سجل ms109", "نص-معروف-٣", msSecs!![0].text)
                assertTrue("مفتاح مايردّش بسجل مفتاح تاني", bkSecs[0].text != msSecs[0].text)
            }
        } finally {
            BookPack.reader = prev
        }
    }
}
