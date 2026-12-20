/* جميع الحقوق محفوظة — دار حمزة للنشر والتوزيع */
/* © زاد المسلم · 2026 */
package zadcore.search

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * التطبيع العربي: كل حالة مكتوبة بالحرف اللي بيتكتب بيه فعلًا، والمقارنة على خرج [ArabicNorm].
 * الحالات دي هي عقد الفهرس: لو واحدة اتغيّرت، كل فهرس مبني قبل التغيير بيبطّل يلاقي كلماته.
 */
class ArabicNormTest {

    @Test fun hamzaFormsMeetTheBareAlef() {
        assertEquals("احمد", ArabicNorm.normalize("أحمد"))
        assertEquals("احمد", ArabicNorm.normalize("إحمد"))
        assertEquals("احمد", ArabicNorm.normalize("آحمد"))
        assertEquals("احمد", ArabicNorm.normalize("ٱحمد"))
        assertEquals(ArabicNorm.normalize("أ"), ArabicNorm.normalize("ا"))
    }

    @Test fun taaMarbutaAndHaaAreOneLetter() {
        assertEquals("صلاه", ArabicNorm.normalize("صلاة"))
        assertEquals(ArabicNorm.normalize("صلاة"), ArabicNorm.normalize("صلاه"))
        assertEquals(ArabicNorm.normalize("مدرسة"), ArabicNorm.normalize("مدرسه"))
    }

    @Test fun alefMaqsuraAndYaaAreOneLetter() {
        assertEquals("مصطفي", ArabicNorm.normalize("مصطفى"))
        assertEquals(ArabicNorm.normalize("هدى"), ArabicNorm.normalize("هدي"))
        assertEquals(ArabicNorm.normalize("مسئلة"), ArabicNorm.normalize("مسيله"))
    }

    @Test fun wawHamzaBecomesWaw() {
        assertEquals(ArabicNorm.normalize("مؤمن"), ArabicNorm.normalize("مومن"))
        assertEquals("مومن", ArabicNorm.normalize("مؤمن"))
    }

    @Test fun diacriticsAndTatweelAreRemoved() {
        assertEquals("كتاب", ArabicNorm.normalize("كِتَابٌ"))
        assertEquals("كتاب", ArabicNorm.normalize("كـــتاب"))
        assertEquals("صلي الله عليه وسلم", ArabicNorm.normalize("صَلَّى اللَّهُ عَلَيْهِ وَسَلَّمَ"))
    }

    @Test fun honorificGlyphExpandsToItsPhrase() {
        // ﷺ في NFKC بتفك لـ«صلى الله عليه وسلم»، فنفس المفتاح بيتطلع من الرمز ومن الجملة المكتوبة.
        assertEquals(ArabicNorm.normalize("صلى الله عليه وسلم"), ArabicNorm.normalize("\uFDFA"))
        assertTrue(ArabicNorm.normalize("\uFDFA").isNotEmpty())
    }

    @Test fun arabicIndicDigitsBecomeLatin() {
        assertEquals("1 2 3", ArabicNorm.normalize("١   ٢ ٣"))
        assertEquals("1234", ArabicNorm.normalize("۱۲۳۴"))
        assertEquals("114", ArabicNorm.normalize("١١٤"))
    }

    @Test fun punctuationAndWhitespaceCollapse() {
        assertEquals("الصلاه في المسجد", ArabicNorm.normalize("  الصلاة،   في… المسجد!  "))
        assertEquals("ا ب", ArabicNorm.normalize("ا\t\nب"))
        assertEquals("", ArabicNorm.normalize("   \n\t "))
        assertEquals("", ArabicNorm.normalize(null))
    }

    @Test fun latinIsLowercasedAndKept() {
        assertEquals("kitab allah", ArabicNorm.normalize("Kitab  ALLAH"))
    }

        @Test fun rangeNormalizationMatchesWholeString() {
        val text = "قال رسول الله ﷺ: الصلاة في المسجد"
        val from = text.indexOf("الصلاة")
        val to = text.length
        assertEquals(ArabicNorm.normalize("الصلاة في المسجد"), ArabicNorm.normalize(text, from, to))
    }

    @Test fun termsAreDedupedInOrder() {
        assertEquals(listOf("الصلاه", "في", "المسجد"), ArabicNorm.terms("الصلاة في المسجد الصلاة"))
        assertEquals(emptyList<String>(), ArabicNorm.terms("   "))
    }

    @Test fun differentWordsStayApart() {
        // كاناري: التطبيع ما بيدمجش كلمتين مختلفتين، وإلا البحث بيرجّع ضجيج.
        assertTrue(ArabicNorm.normalize("بيت") != ArabicNorm.normalize("بنت"))
        assertTrue(ArabicNorm.normalize("علم") != ArabicNorm.normalize("عمل"))
    }

    @Test fun wordCountCountsWordsNotSpaces() {
        assertEquals(0, ArabicNorm.wordCount(""))
        assertEquals(1, ArabicNorm.wordCount("الصلاة"))
        assertEquals(3, ArabicNorm.wordCount("الصلاة في المسجد"))
    }

    /** التطبيع متماثل: تطبيعه مرتين = تطبيعه مرة. بوابة G74 بتقيس السطر ده. */
    @Test fun normalizeIsIdempotent() {
        val samples = listOf(
            "أَحْمَد", "صلاة", "مدرسة", "مُصْطَفَى", "مسئلة", "ﷺ", "ٱلْحَمْدُ", "زيدٌ  بن   ثابت",
            "الصَّلَاةُ", "الْكِتَاب", "مسؤولية", "إبراهيم", "آدم", "ؤُءِ", "ىٰ"
        )
        for (s in samples) {
            val once = ArabicNorm.normalize(s)
            assertEquals("not idempotent for: " + s, once, ArabicNorm.normalize(ArabicNorm.normalize(s)))
        }
    }
}
