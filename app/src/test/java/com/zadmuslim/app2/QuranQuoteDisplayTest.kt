/* © زاد المسلم · 2026 */
package com.zadmuslim.app2

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * قاعدة عرض مقتطفات القرآن في نص التفسير — تست سلوك على النص، بلا أندرويد وبلا Compose.
 *
 * قرار المالك 2026-12-12: (١) القوس اللي كلماته كلمات المصحف يتعرض بـ﴿ ﴾ واللي لأ بلا قوسين.
 * (٢) المقتطف يتعرض بعلامة «…» **جوّه القوس** على الطرف اللي اتقطع فعلًا.
 *
 * **مفيش عدد ثابت هنا** (لا ٤٧٧ ولا ٥٠٣): العدد بيتغيّر مع المحتوى، والبوابة هي اللي بتحرسه.
 */
class QuranQuoteDisplayTest {

    private val o = QuranQuoteDisplay.OPEN
    private val c = QuranQuoteDisplay.CLOSE
    private val e = QuranQuoteDisplay.ELLIPSIS

    private fun b(s: String) = "$o$s$c"

    /** مصحف مصغّر للاختبار: ثلاث آيات بس، وبصمة كلماتها معروفة. */
    private val mushaf = listOf(
        "قُل هُوَ ٱللَّهُ أَحَدٌ",
        "ٱللَّهُ ٱلصَّمَدُ",
        "لَم يَلِد وَلَم يُولَد",
    )

    private fun show(span: String, set: Set<String> = emptySet()) =
        QuranQuoteDisplay.apply("قبل ${b(span)} بعد", set, mushaf).removePrefix("قبل ").removeSuffix(" بعد")

    // ───── (١) الأقواس ─────
    @Test fun aSpanThatIsNotTheMushafsWordsIsShownWithoutBrackets() {
        assertEquals("كلام المؤلف", show("كلام المؤلف", setOf("كلام المؤلف")))
    }

    @Test fun aSpanThatIsTheMushafsWordsKeepsItsBrackets() {
        assertEquals(b("قُل هُوَ ٱللَّهُ أَحَدٌ"), show("قُل هُوَ ٱللَّهُ أَحَدٌ"))
    }

    @Test fun everyShippedSpanLosesItsBrackets() {
        assertTrue("القايمة المشحونة فاضية", QuranQuoteDisplay.NO_BRACKETS.isNotEmpty())
        for (sp in QuranQuoteDisplay.NO_BRACKETS.take(25)) {
            assertEquals("قوس في القايمة المشحونة لازم يتعرض بلا قوسين: $sp", sp,
                show(sp, QuranQuoteDisplay.NO_BRACKETS))
        }
    }

    // ───── (٢) علامة القطع ─────
    @Test fun aWholeAyahCarriesNoEllipsis() {
        assertEquals(b("قُل هُوَ ٱللَّهُ أَحَدٌ"), show("قُل هُوَ ٱللَّهُ أَحَدٌ"))
    }

    @Test fun aSpanCutFromTheStartGetsALeadingEllipsisOnly() {
        // «الله أحد» = آخر كلمتين من الآية الأولى ⇒ مقطوع من الأول
        assertEquals("$o$e ٱللَّهُ أَحَدٌ$c", show("ٱللَّهُ أَحَدٌ"))
    }

    @Test fun aSpanCutFromTheEndGetsATrailingEllipsisOnly() {
        // «قل هو» = أول كلمتين ⇒ مقطوع من الآخر
        assertEquals("${o}قُل هُوَ $e$c", show("قُل هُوَ"))
    }

    @Test fun aSpanCutFromBothSidesGetsBothEllipses() {
        // «هو الله» = كلمتين من وسط الآية ⇒ مقطوع من الاتنين
        assertEquals("$o$e هُوَ ٱللَّهُ $e$c", show("هُوَ ٱللَّهُ"))
    }

    @Test fun aSpanThatIsNotInTheMushafKeepsItsBracketsAndGetsNoEllipsis() {
        assertEquals(b("نص مش من المصحف"), show("نص مش من المصحف"))
    }

    @Test fun theEllipsisGoesInsideTheBracketsNeverOutside() {
        val out = show("ٱللَّهُ أَحَدٌ")
        assertTrue("علامة القطع لازم تبقى جوّه القوس", out.startsWith(o.toString()) && out.endsWith(c.toString()))
        assertTrue("القوس الأول لازم ييجي قبل علامة القطع", out.indexOf(o) < out.indexOf(e))
    }

    // ───── سلوك عام ─────
    @Test fun textWithNoBracketIsReturnedUnchanged() {
        val t = "نص تفسير بلا أي قوس مصحف، وفيه قوس عادي (كده) وقوس مربع [كده]."
        assertEquals(t, QuranQuoteDisplay.apply(t))
    }

    @Test fun anUnclosedBracketDoesNotSwallowTheRestOfTheText() {
        val out = QuranQuoteDisplay.apply("قبل ${o}بلا قافل وبعده كلام", emptySet(), mushaf)
        assertTrue("النص اللي بعد القوس المفتوح ضاع", out.endsWith("وبعده كلام"))
    }

    @Test fun twoSpansInOneTextAreHandledSeparately() {
        val raw = "${b("كلام المؤلف")} و ${b("قُل هُوَ ٱللَّهُ أَحَدٌ")}"
        assertEquals("كلام المؤلف و ${b("قُل هُوَ ٱللَّهُ أَحَدٌ")}",
            QuranQuoteDisplay.apply(raw, setOf("كلام المؤلف"), mushaf))
    }

    // ───── (٣) النفي والاستفهام ─────
    @Test fun aNegationWordBeforeTheQuoteMovesInsideTheBrackets() {
        val out = QuranQuoteDisplay.apply("قال: ما ${b("قُل هُوَ ٱللَّهُ أَحَدٌ")}", emptySet(), mushaf)
        assertEquals("قال: ${o}ما قُل هُوَ ٱللَّهُ أَحَدٌ$c", out)
    }

    @Test fun theNegationWordComesAfterTheCutMark() {
        val out = QuranQuoteDisplay.apply("قال: هل ${b("ٱللَّهُ أَحَدٌ")}", emptySet(), mushaf)
        assertEquals("قال: $o$e هل ٱللَّهُ أَحَدٌ$c", out)
    }

    @Test fun aQuoteWithNoNegationWordIsLeftAlone() {
        val out = QuranQuoteDisplay.apply("قال: ${b("قُل هُوَ ٱللَّهُ أَحَدٌ")}", emptySet(), mushaf)
        assertEquals("قال: ${b("قُل هُوَ ٱللَّهُ أَحَدٌ")}", out)
    }

    @Test fun anOrdinaryWordBeforeTheQuoteIsNotMoved() {
        val out = QuranQuoteDisplay.apply("قال: ثم ${b("قُل هُوَ ٱللَّهُ أَحَدٌ")}", emptySet(), mushaf)
        assertEquals("قال: ثم ${b("قُل هُوَ ٱللَّهُ أَحَدٌ")}", out)
    }

    @Test fun aBracketRenderedBeforeTheMushafLoadsIsCountedAndTheCountIsZeroNormally() {
        // كاناري: العدّاد بيعض لما المصحف مش محمّل.
        QuranQuoteDisplay.resetCountersForTest()
        QuranQuoteDisplay.apply("قبل ${b("آية")} بعد", emptySet(), emptyList())
        assertEquals("العدّاد ما حصلش", 1, QuranQuoteDisplay.unprocessedNoMushaf)

        // وفي التشغيل العادي (المصحف محمّل) لازم يفضل صفر.
        QuranQuoteDisplay.resetCountersForTest()
        QuranQuoteDisplay.apply("قبل ${b("قُل هُوَ ٱللَّهُ أَحَدٌ")} بعد", emptySet(), mushaf)
        assertEquals("في التشغيل العادي العدّاد لازم يبقى صفر", 0, QuranQuoteDisplay.unprocessedNoMushaf)
    }

    @Test fun theShippedListIsARealSetOfDistinctSpans() {
        assertTrue(QuranQuoteDisplay.NO_BRACKETS.none { it.isBlank() })
        assertEquals(QuranQuoteDisplay.NO_BRACKETS.size, QuranQuoteDisplay.NO_BRACKETS.toSet().size)
    }
}
