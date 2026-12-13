/* © زاد المسلم · 2026 */
package com.zadmuslim.app2

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

/**
 * بطاقة الكلمة في المصحف (`DEC-2033`): النوع والجذر من MAQAM كما هما في الملف.
 *
 * اللي بيتقاس هنا **الملف المشحون نفسه**، مش عيّنة مكتوبة في التست:
 *  - خمس كلمات معروفة بوسمها (منها الضمير والكلمة اللي نوعها فاضي).
 *  - صفر «مرفوع/مجرور/منصوب» على أي ضمير في الـ٧٧٬٤٢٩ صف.
 *  - تغطية الوسم المعروض ٩٩٫٦٩١٪ بالعدّ.
 *  - **نص الآية بايت-ببايت** قبل البطاقة وبعدها.
 *  - تغطية اللمس على نص المصحف كله ٩٩٫٩٩٪.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [33])
class MaqamWordCardTest {

    private val ctx get() = RuntimeEnvironment.getApplication()

    private fun decoded(): String {
        val bytes = AssetIo.open(ctx, MaqamWords.ASSET).use { it.readBytes() }
        val r = LazyData.decode(bytes)
        assertTrue("الأصل مش بيتفك: " + (r as? LazyData.Result.Bad)?.reason, r is LazyData.Result.Ok)
        return String((r as LazyData.Result.Ok).bytes, Charsets.UTF_8)
    }

    private fun loaded() {
        if (!MaqamWords.isLoaded()) MaqamWords.loader = { AssetIo.open(ctx, MaqamWords.ASSET).use { it.readBytes() } }
        assertNotNull("أصل MAQAM مش محمّل: " + MaqamWords.failureReason(), MaqamWords.tag(1, 1, "الله"))
    }

    private fun quran() {
        if (Data.quran.isEmpty()) {
            Data.quran = zadcore.Quran.parse(AssetIo.open(ctx, "quran.js").bufferedReader().use { it.readText() })
        }
        assertTrue("quran.js ما اتحمّلش", Data.quran.isNotEmpty())
    }

    @Test fun fiveKnownWordsCarryTheSourceTag() {
        loaded()
        val minhum = MaqamWords.tag(2, 75, "مِنْهُمْ")
        assertNotNull("«منهم» مش موجودة في ٢:٧٥", minhum)
        assertEquals("نوع «منهم»", "حرف جر", minhum!!.posShown)
        assertEquals("تفصيل «منهم»", "ضمير متصل — الغائبين", minhum.noteShown)
        assertEquals("جذر «منهم» كود مش جذر ⇒ «—»", MaqamWords.NONE, minhum.rootShown)

        val allah = MaqamWords.tag(1, 1, "ٱللَّهِ")
        assertNotNull("«الله» مش موجودة في ١:١", allah)
        assertEquals("نوع «الله»", "علم", allah!!.posShown)
        assertEquals("جذر «الله»", "أ.ل.ه", allah.rootShown)

        val ayyuha = MaqamWords.tag(2, 21, "يَٰٓأَيُّهَا")
        assertNotNull("«يأيها» مش موجودة في ٢:٢١", ayyuha)
        assertEquals("«يأيها» نوعها فاضي في المصدر ⇒ «—»", MaqamWords.NONE, ayyuha!!.posShown)

        val wahd = MaqamWords.tag(2, 61, "وَحْدَهُۥ")
        assertNotNull("«وحد» مش موجودة في ٢:٦١", wahd)
        assertEquals("«وحد» نوعها فاضي في المصدر ⇒ «—»", MaqamWords.NONE, wahd!!.posShown)

        val hum = MaqamWords.tag(2, 4, "هُم")
        assertNotNull("«هم» مش موجودة في ٢:٤", hum)
        assertEquals("نوع «هم»", "ضمير", hum!!.posShown)
        assertNull("كلمة مش في الآية ⇒ مفيش وسم", MaqamWords.tag(2, 4, "ززززز"))
    }

    @Test fun noCaseLabelOnAnyPronoun() {
        val bad = mutableListOf<String>()
        for (line in decoded().lineSequence()) {
            if (line.isEmpty()) continue
            val f = line.split('\t')
            if (f.size < 4) continue
            val text = f[2] + " " + (if (f.size > 4) f[4] else "")
            if (!f[2].contains("ضمير")) continue
            for (c in listOf("مرفوع", "مجرور", "منصوب")) if (text.contains(c)) bad.add(f[1] + " " + f[0] + " " + text)
        }
        assertTrue("ضمائر بحالة إعراب (إضافة من الوكيل مش من المصدر): " + bad.take(5), bad.isEmpty())
    }

    @Test fun displayedTagCoverageIsMeasuredNotEstimated() {
        var total = 0
        var blank = 0
        for (line in decoded().lineSequence()) {
            if (line.isEmpty()) continue
            val f = line.split('\t')
            if (f.size < 4) continue
            total++
            if (f[2].isBlank()) blank++
        }
        assertEquals("عدد كلمات المصحف في الملف", 77429, total)
        assertEquals("الكلمات اللي نوعها فاضي في المصدر", 239, blank)
        val shown = total - blank
        assertEquals("المعروض", 77190, shown)
        assertEquals("النسبة", "99.691", String.format("%.3f", 100.0 * shown / total))
    }

    @Test fun verseTextIsByteIdenticalBeforeAndAfterTheCard() {
        loaded(); quran()
        val verse = Data.quran[1].verses[254]                 // ٢:٢٥٥
        val before = sha256Hex(verse.toByteArray(Charsets.UTF_8))
        assertEquals("نص ٢:٢٥٥ مش هو المصدر المثبَّت", "a4c0b64e4757305fd2f9fe920e6fc5db1639572864456d1c23be5d686010b7ca", before)
        var looked = 0
        for (w in verse.split(" ")) {
            if (!MaqamWords.isWord(w)) continue
            MaqamWords.tag(2, 255, w)
            looked++
        }
        assertTrue("البطاقة ما سألتش على ولا كلمة", looked > 50)
        val after = sha256Hex(Data.quran[1].verses[254].toByteArray(Charsets.UTF_8))
        assertEquals("نص الآية اتغيّر بعد فتح البطاقة", before, after)
    }

    @Test fun everyRealWordInTheMushafFindsItsTag() {
        loaded(); quran()
        var words = 0
        var hit = 0
        val misses = mutableListOf<String>()
        for ((si, s) in Data.quran.withIndex()) {
            for ((ai, v) in s.verses.withIndex()) {
                for (w in v.split(" ")) {
                    if (!MaqamWords.isWord(w)) continue
                    words++
                    if (MaqamWords.tag(si + 1, ai + 1, w) != null) hit++ else if (misses.size < 12) misses.add("${si + 1}:${ai + 1} $w")
                }
            }
        }
        assertEquals("كلمات المصحف القابلة للضغط", 77432, words)
        assertEquals("اللي لقت وسمها — الباقي $misses", 77424, hit)
    }

    @Test fun theLineIsTheSourceTextAndNothingElse() {
        loaded()
        val t = MaqamWords.tag(1, 1, "ٱللَّهِ")!!
        assertEquals("النوع: علم · الجذر: أ.ل.ه", t.line())
    }
}
