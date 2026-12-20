/* جميع الحقوق محفوظة — دار حمزة للنشر والتوزيع */
/* © زاد المسلم · 2026 */
package com.zadmuslim.app2

import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import zadcore.Surah

/**
 * 2026-12-11: شاشة «اسأل بموقفك» بترجّع آية من المصحف المشحون، مش نص مولَّد. التست بيقيس الدالة اللي
 * الشاشة بتنادي عليها ([zadAnswerSituation]) على مصحف مصنوع جوّه التست، فالتأكيدات حتمية ومش محتاجة أصول.
 *
 * ثلاث حالات مقصودة، زي قاعدة التستات اللي بتقيس نص شرعي:
 *  ١) تطابق معروف ⇒ الآية المعلنة للموقف، ونصها هو نص المصحف نفسه.
 *  ٢) **مفيش تطابق** ⇒ `null`، مش آية مخترعة ولا أقرب آية.
 *  ٣) **تطابق مضلّل** ⇒ الكلمة لو ظهرت جوّه كلمة أطول مش دليل. ده العيب القائم: المطابقة `in` على النص
 *     كله، فـ«دينار» فيها «دين» فبتفتح آية الدين. التست ده **بيفشل بالقصد** لحد ما المطابقة تبقى على حدود
 *     الكلمة — مسجّل في التقرير، مش مخفي.
 */
class SituationAnswerTest {

    private lateinit var original: List<Surah>

    /** مصحف مصنوع: ١١٤ سورة × ٣٠٠ آية بنصوص موسومة، فكل آية تعرف مكانها بالظبط. */
    @Before fun seed() {
        original = Data.quran
        Data.quran = (1..114).map { n ->
            Surah(n, "سورة $n", "مكية", 300, (1..300).map { v -> "نص الآية $n:$v" })
        }
    }

    @After fun restore() { Data.quran = original }

    @Test fun aKnownSituationReturnsItsDeclaredVerseAndTheShippedText() {
        val a = zadAnswerSituation("أنا خايف من بكرة")
        assertNotNull("موقف الخوف له مدخل معلن", a)
        assertEquals("أول آية معلنة لموقف الخوف", 3, a!!.surah)
        assertEquals(173, a.ayah)
        assertEquals("النص من المصحف نفسه، مش مكتوب في الشاشة", "نص الآية 3:173", a.text)
        assertEquals("اسم السورة من المصحف", "سورة 3", a.surahName)
        assertTrue("لازم يقول ليه دي الآية", a.why.isNotBlank())
    }

    @Test fun everyAnswerTextIsTheVerseFromTheQuranNotAWrittenOne() {
        for (input in listOf("خايف", "زعلان", "محتاج فلوس", "مريض", "غلطت")) {
            val a = zadAnswerSituation(input)
            assertNotNull("موقف «$input» لازم يلاقي آية", a)
            val sr = Data.quran[a!!.surah - 1]
            assertEquals("نص «$input» لازم يكون آية ${a.surah}:${a.ayah} زي ما هي", sr.verses[a.ayah - 1], a.text)
            assertEquals("اسم السورة لازم يطابق المصحف", sr.name, a.surahName)
        }
    }

    @Test fun anUnrelatedInputReturnsNothingInsteadOfInventingAVerse() {
        assertNull("كلام مالوش علاقة مش بيتحوّل لآية", zadAnswerSituation("براكين"))
        assertNull("سطر فاضي مش سؤال", zadAnswerSituation("  "))
        assertNull("حرف واحد مش سؤال", zadAnswerSituation("خ"))
    }

    /**
     * تطابق مضلّل: «دينار» فيها «دين». المطلوب إن الموقف ما يتفتحش بكلمة جوّه كلمة تانية — يا إما `null`
     * يا إما نتيجة بحث بكلامه هو، بس **مش** آية الدين (٦٥:٣) على إنها إجابة عن الدينار.
     * المطابقة الحالية `key in q` على النص كله، فالتست ده هيفشل لحد ما تبقى على حدود الكلمة.
     */
    @Test fun aKeyInsideALongerWordDoesNotOpenTheSituation() {
        val a = zadAnswerSituation("اشتريت دينار الدهب")
        val openedDebtVerse = a != null && a.surah == 65 && a.ayah == 3
        assertTrue(
            "«دينار» مش «دين» — المطابقة لازم تكون على حدود الكلمة. رجع: " +
                (a?.let { "${it.surah}:${it.ayah} — ${it.why}" } ?: "null"),
            !openedDebtVerse
        )
    }
}
