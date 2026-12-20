/* © زاد المسلم · 2026 */
package com.zadmuslim.app2

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 2026-12-12: حواشي المحقق بتتقصّ من العرض، والنص المشحون ما بيتغيّرش حرف. المواصفة: الإزاحة على
 * `obj[sec][1]` الخام · `[from,to)` · وحدة **code point** · `vol` معرّف الجزء · الـspan شامل العلامة.
 */
class FootnotesTest {

    private fun sec(t: String) = BookSection("باب الصبر", t)
    private fun span(from: Int, to: Int, key: String = "ojc", vol: Int = 1, sec: Int = 0) =
        Footnotes.Span(key, vol, sec, from, to)

    @Test fun aNoteIsCutFromTheBodyAndTheFullTextStaysForTheTap() {
        val text = "المتن هنا. __________ (1) حاشية المحقق الطويلة. وبعدين كلام المصنف."
        val s = sec(text)
        val from = text.indexOf("__________")
        val to = text.indexOf("وبعدين")
        val out = Footnotes.cutWith(listOf(span(from, to)), s)
        assertTrue("المتن اتأثر: " + out.text, out.text.contains("المتن هنا"))
        assertTrue("كلام المصنف اتأثر: " + out.text, out.text.contains("وبعدين كلام المصنف"))
        assertFalse("الحاشية لسه ظاهرة: " + out.text, out.text.contains("حاشية المحقق"))
        assertFalse("الشرطات لسه ظاهرة: " + out.text, out.text.contains("____"))
        assertEquals(1, out.notes)
        assertEquals("النص الكامل للدوسة", text, out.full)
    }

    /** كاناري سالب: قسم بلا مواضع ما بيتغيّرش ولا كائن جديد. */
    @Test fun aSectionWithoutSpansIsReturnedUntouched() {
        val s = sec("نص عادي بدون أي حاشية")
        assertSame(s, Footnotes.cutWith(emptyList(), s))
    }

    /** موضعان في قسم واحد: الاتنين بيتشالوا والإزاحات ما بتزحفش (حذف بمصفوفة مش substring متتابع). */
    @Test fun twoSpansInOneSectionBothGoWithoutShifting() {
        val text = "أول __________ (1) حاشية أولى. وسط __________ (2) حاشية تانية. آخر"
        val a1 = text.indexOf("__________")
        val b1 = text.indexOf("وسط")
        val a2 = text.indexOf("__________", a1 + 1)
        val b2 = text.indexOf("آخر")
        val out = Footnotes.cutWith(listOf(span(a1, b1), span(a2, b2)), sec(text))
        assertTrue(out.text, out.text.contains("أول"))
        assertTrue(out.text, out.text.contains("وسط"))
        assertTrue(out.text, out.text.contains("آخر"))
        assertFalse(out.text, out.text.contains("حاشية"))
        assertEquals(2, out.notes)
    }

    /** الوحدة code point مش UTF-16: محرف فوق U+FFFF قبل الحاشية ما يزحفش الإزاحة. */
    @Test fun theCutIsByCodePointNotUtf16() {
        val text = "😀 نص __________ (1) حاشية"
        val cp = text.codePoints().toArray()
        var from = -1
        for (i in cp.indices) if (cp[i] == '_'.code) { from = i; break }
        assertTrue("مفيش شرطة في النص", from > 0)
        val out = Footnotes.cutWith(listOf(span(from, cp.size)), sec(text))
        assertEquals("😀 نص", out.text)
        assertEquals(1, out.notes)
    }

    /** حد جوّه كلمة: بيتزحزح لحد الكلمة، والعدّاد بيسجّل إنه اتزحزح. */
    @Test fun aBoundaryInsideAWordSnapsToTheWordEdge() {
        val before = Footnotes.boundarySnaps
        val text = "المتن __________ حاشية مقصوصة"
        val from = text.indexOf("__________") + 4
        val out = Footnotes.cutWith(listOf(span(from, text.length)), sec(text))
        assertEquals("المتن", out.text)
        assertTrue("حد الكلمة ما اتسجّلش", Footnotes.boundarySnaps > before)
    }

    /** `to` واقف على بداية كلمة = الحالة العادية: ما يتاكلش من المتن ولا كلمة زيادة. */
    @Test fun aBoundaryAtAWordStartDoesNotEatTheNextWord() {
        val text = "المتن __________ (1) حاشية. وكلام بعدها"
        val from = text.indexOf("__________")
        val to = text.indexOf("وكلام")
        val out = Footnotes.cutWith(listOf(span(from, to)), sec(text))
        assertEquals("المتن وكلام بعدها", out.text)
    }

    @Test fun aBrokenSpanIsIgnored() {
        val s = sec("نص ما يتغيّرش")
        assertSame(s, Footnotes.cutWith(listOf(span(5, 5)), s))
        assertSame(s, Footnotes.cutWith(listOf(span(9, 3)), s))
    }

    @Test fun aSpanPastTheEndIsClamped() {
        val s = sec("نص __________ حاشية")
        val out = Footnotes.cutWith(listOf(span(s.text.indexOf("__________"), 9999)), s)
        assertEquals("نص", out.text)
    }

    @Test fun aHitInsideANoteIsDetected() {
        Footnotes.load("FNSP1\nsha256=x\ncount=1\nshifa\t2\t3\t10\t40\n")
        assertTrue(Footnotes.inNote("shifa", 2, 3, listOf(12..20)))
        assertFalse(Footnotes.inNote("shifa", 2, 3, listOf(0..5)))
        assertFalse(Footnotes.inNote("shifa", 2, 4, listOf(12..20)))
    }

    @Test fun aBadAssetLineIsRejectedNotGuessed() {
        Footnotes.load("FNSP1\nsha256=x\ncount=2\nshifa\t2\t3\t40\t10\nojc\t1\t0\t5\t9\n")
        assertEquals("الموضع المقلوب اتقبل", 0, Footnotes.count("shifa", 2, 3))
        assertEquals(1, Footnotes.count("ojc", 1, 0))
    }

    @Test fun theNoteLabelIsTheShippedOneAndTheDefault() {
        assertEquals("حواشي المحقق — شعيب الأرناؤوط", Footnotes.label("ojc"))
        assertEquals("حواشي المحقق", Footnotes.label("shifa"))
        assertEquals("حواشي المحقق", Footnotes.label("someotherbook"))
    }
}
