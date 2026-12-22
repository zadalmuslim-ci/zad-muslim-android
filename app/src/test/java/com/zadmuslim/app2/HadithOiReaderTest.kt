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
 *   python3 tools/zpk_write.py --from-dir /tmp/oisrc --out had_oi_small.pack \
 *       --manifest-out had_oi_small.manifest --chunk-size 4096 --preset 1 --verify
 *
 * 2026-12-22: العينة بقت مبنية من **مجلدين حقيقيين** — `z15001.lzma` (الزهد الكبير) و`z15301.lzma`
 * (صفة الصفوة) — مأخوذين من `app/src/main/assets/vol/data/oi_lz/`، والمفتاحان موجودان في
 * `oi_books.json`. قبل كده كانت بمفاتيح عيّنة (`bk110`/`ms109`) مش في الكتالوج أصلًا.
 * البصمة تحت بتقفل العينة: لو الباك اتغيّر، التست بيسقط ويقول إن العينة بقت قديمة.
 */
class HadithOiReaderTest {
    private val packSha256 = "92ec578af59e9e9aac64a0f98425bc2ec5a7bd88f98ff25800469344fcdc2d44"

    private fun resource(name: String): ByteArray =
        javaClass.classLoader!!.getResourceAsStream(name)?.use { it.readBytes() }
            ?: throw AssertionError("missing test resource: $name")

    private fun sha256(b: ByteArray) = java.security.MessageDigest.getInstance("SHA-256").digest(b)
        .joinToString("") { "%02x".format(it) }

    /** كتالوج مصغّر بنفس شكل `oi_books.json`: كتابان، بمفاتيح الكتالوج الحقيقية. */
    private val catalogue = """
        {"cats":{"sunna":["الحديث","الحديث"]},"tibbStrip":"","books":[
          {"key":"z150","cat":"soul","name":"الزهد الكبير","n":1,"files":["z15001.lzma"]},
          {"key":"z153","cat":"hist","name":"صفة الصفوة","n":1,"files":["z15301.lzma"]}]}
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
                val bk = lib!!.book("z150"); val ms = lib.book("z153")
                assertNotNull("مفتاح z150 لازم يلاقي كتابه", bk)
                assertNotNull("مفتاح z153 لازم يلاقي كتابه", ms)
                // 2026-12-22: مفتاحان حقيقيان من `oi_books.json`، ومجلداهما الحقيقيان في
                // `app/src/main/assets/vol/data/oi_lz/`. العينة اتبنت من نفس البايتين بـ`tools/zpk_write.py`،
                // فالمسار اللي بيتقاس هو المسار اللي بيشتغل على الجهاز.
                assertEquals("مسار مجلد z150", "data/oi_lz/z15001.lzma", Oi.volumePath(bk!!, 1))
                assertEquals("مسار مجلد z153", "data/oi_lz/z15301.lzma", Oi.volumePath(ms!!, 1))

                val bkSecs = Oi.sections(bk, 1)
                val msSecs = Oi.sections(ms, 1)
                assertNotNull("z150 مجلد ١ لازم يفتح", bkSecs)
                assertNotNull("z153 مجلد ١ لازم يفتح", msSecs)
                // الكتاب الحقيقي بيعدي على الحواشي والعلامات والضم (`Footnotes`/`Markers`/`OiSectionJoin`)،
                // فعدد السجلات ونصها مش رقمين ثابتين أكتبهم بإيدي. اللي بيتقاس: المجلد بيتفكّ، وفيه سجلات،
                // ومفتاح مايردّش بسجل مفتاح تاني.
                assertTrue("z150 مجلد ١ لازم يطلع سجلات", bkSecs!!.isNotEmpty())
                assertTrue("z153 مجلد ١ لازم يطلع سجلات", msSecs!!.isNotEmpty())
                assertTrue("مفتاح مايردّش بسجل مفتاح تاني", bkSecs[0].text != msSecs[0].text)
            }
        } finally {
            BookPack.reader = prev
        }
    }
}
