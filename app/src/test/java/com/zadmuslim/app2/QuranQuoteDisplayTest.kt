/* © زاد المسلم · 2026 */
package com.zadmuslim.app2

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * قاعدة أقواس القرآن في عرض التفسير — تست سلوك على النص، بلا أندرويد وبلا Compose.
 *
 * القاعدة (قرار المالك 2026-12-12): القوس اللي **كلماته كلمات المصحف** يتعرض بـ﴿ ﴾، واللي كلماته مش
 * كلمات المصحف يتعرض **بلا قوسين**. القايمة مولَّدة بالحساب في `tools/quran_brackets.py --emit`.
 *
 * **مفيش عدد ثابت هنا** (لا ٤٧٧ ولا غيره): العدد بيتغيّر مع المحتوى، والبوابة هي اللي بتحرسه.
 */
class QuranQuoteDisplayTest {

    private val o = QuranQuoteDisplay.OPEN
    private val c = QuranQuoteDisplay.CLOSE

    private fun bracketed(s: String) = "$o$s$c"

    @Test fun aSpanThatIsNotTheMushafsWordsIsShownWithoutBrackets() {
        val set = setOf("كلام المؤلف")
        val raw = "قال: ${bracketed("كلام المؤلف")} هنا."
        assertEquals("قال: كلام المؤلف هنا.", QuranQuoteDisplay.apply(raw, set))
    }

    @Test fun aSpanThatIsTheMushafsWordsKeepsItsBrackets() {
        val set = setOf("كلام المؤلف")
        val raw = "قال: ${bracketed("إنّما نحن مستهزئون")} هنا."
        assertEquals(raw, QuranQuoteDisplay.apply(raw, set))
    }

    @Test fun everyShippedSpanLosesItsBrackets() {
        assertTrue("القايمة المشحونة فاضية", QuranQuoteDisplay.NO_BRACKETS.isNotEmpty())
        for (sp in QuranQuoteDisplay.NO_BRACKETS.take(25)) {
            val raw = "x ${bracketed(sp)} y"
            assertEquals("قوس في القايمة المشحونة لازم يتعرض بلا قوسين: $sp", "x $sp y",
                QuranQuoteDisplay.apply(raw))
        }
    }

    @Test fun textWithNoBracketIsReturnedUnchanged() {
        val t = "نص تفسير بلا أي قوس مصحف، وفيه قوس عادي (كده) وقوس مربع [كده]."
        assertEquals(t, QuranQuoteDisplay.apply(t))
    }

    @Test fun anUnclosedBracketDoesNotSwallowTheRestOfTheText() {
        val raw = "قبل ${o}بلا قافل وبعده كلام"
        val out = QuranQuoteDisplay.apply(raw, setOf("x"))
        assertTrue("النص اللي بعد القوس المفتوح ضاع", out.endsWith("وبعده كلام"))
    }

    @Test fun twoSpansInOneTextAreHandledSeparately() {
        val set = setOf("مش قرآن")
        val raw = "${bracketed("مش قرآن")} و ${bracketed("آية كاملة")}"
        assertEquals("مش قرآن و ${bracketed("آية كاملة")}", QuranQuoteDisplay.apply(raw, set))
    }

    @Test fun theShippedListIsARealSetOfDistinctSpans() {
        // لو القايمة فيها فراغات أو أسطر مكرّرة، العدّ بيكبر من غير معنى.
        assertTrue(QuranQuoteDisplay.NO_BRACKETS.none { it.isBlank() })
        assertEquals(QuranQuoteDisplay.NO_BRACKETS.size, QuranQuoteDisplay.NO_BRACKETS.toSet().size)
    }
}
