/* جميع الحقوق محفوظة — دار حمزة للنشر والتوزيع */
/* © زاد المسلم · 2026 */
package zadcore

import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class SearchNormTest {
    @Test fun unifiesAlefHamzaAndAlefMaqsura() {
        assertEquals(SearchNorm.norm("أحمد"), SearchNorm.norm("احمد"))
        assertEquals(SearchNorm.norm("مصطفى"), SearchNorm.norm("مصطفي"))
    }

    @Test fun unifiesTaaMarbutaAndHaa() {
        assertEquals(SearchNorm.norm("صلاة"), SearchNorm.norm("صلاه"))
    }

    @Test fun removesDiacriticsAndTatweel() {
        assertEquals("كتاب", SearchNorm.norm("كِتَاب"))
        assertEquals("كتاب", SearchNorm.norm("كـــتاب"))
    }

    /**
     * Layer 1: the glyph expansion itself, before any normalisation. U+FDFA must expand to the phrase written with
     * a final alef maqsura (U+0649) in "\u0635\u0644\u0649", because that is the text as it is written.
     */
    @Test fun expandsTheSallallahuGlyphRaw() {
        val expanded = java.text.Normalizer.normalize("\uFDFA", java.text.Normalizer.Form.NFKC)
        assertEquals("\u0635\u0644\u0649 \u0627\u0644\u0644\u0647 \u0639\u0644\u064A\u0647 \u0648\u0633\u0644\u0645", expanded)
        assertEquals('\u0649', expanded[2])
        assertEquals("صلى الله عليه وسلم", expanded)
    }

    /** Layer 2: what matters for search — the glyph and the phrase must produce the same search key. */
    @Test fun searchKeyOfGlyphMatchesPhrase() {
        assertEquals(SearchNorm.norm("\uFDFA"), SearchNorm.norm("صلى الله عليه وسلم"))
        assertTrue(SearchNorm.terms("\uFDFA").isNotEmpty())
    }

    @Test fun digitsAndSpaces() {
        assertEquals("1 2", SearchNorm.norm("١   ٢"))
    }

    /** Canary: the normaliser must NOT merge two different words, otherwise search would return noise. */
    @Test fun keepsDifferentWordsApart() {
        assertTrue(SearchNorm.norm("بيت") != SearchNorm.norm("بنت"))
        // terms() is the SEARCH KEY, not display text: it carries the unification (ة→ه, ى→ي) on purpose,
        // because the shipped index was built with exactly this normalisation.
        assertEquals(listOf("الصلاه", "في", "المسجد"), SearchNorm.terms("الصلاة في المسجد"))
    }

    /**
     * The display text is the source text: SearchNorm is applied to the QUERY only (KBank.kt:113), never to what a
     * screen renders. Changing one letter of what is shown would be changing the religious text itself.
     */
    @Test fun displayTextKeepsOriginalLetters() {
        val shown = "الصلاة في المسجد"
        val key = SearchNorm.terms(shown)
        assertEquals("الصلاة في المسجد", shown)
        assertEquals("الصلاه", key[0])
        assertTrue(shown[0] == 'ا' && shown[4] == 'ا' && shown[5] == 'ة')
        assertTrue(key[0] != shown.split(" ")[0])
    }


    @Test fun daggerAlefIsAlefNotDiacritic() {
        assertEquals("ابراهيم", SearchNorm.norm("\u0625\u0650\u0628\u06E1\u0631\u064E\u0670\u0647\u0650\u064A\u0645\u064E"))
        assertEquals(7, SearchNorm.norm("\u0625\u0650\u0628\u06E1\u0631\u064E\u0670\u0647\u0650\u064A\u0645\u064E").length)
        // الإملاء الحديث ما اتغيرش
        assertEquals("ابراهيم", SearchNorm.norm("إبراهيم"))
    }

    @Test fun uthmaniAndModernSpellingsMeet() {
        // الرسم العثماني والحديث لنفس الكلمة لازم يتطابقوا بعد التطبيع
        assertEquals(SearchNorm.norm("إبراهيم"), SearchNorm.norm("\u0625\u0650\u0628\u06E1\u0631\u064E\u0670\u0647\u0650\u064A\u0645\u064E"))
        // التشكيل العادي لسه بيتشال
        assertEquals("الصبر", SearchNorm.norm("الصَّبْرُ"))
    }

    @Test fun searchFindsUthmaniWordFromModernQuery() {
        // بحث حقيقي: فهرس فيه آية بالرسم العثماني، والسؤال بالإملاء الحديث
        val uthmani = "\u0625\u0650\u0628\u06E1\u0631\u064E\u0670\u0647\u0650\u064A\u0645\u064E \u0643\u0627\u0646 \u0627\u0645\u0629"
        val docs = listOf(
            DocText("b", "كتاب", 0, "آية إبراهيم", uthmani),
            DocText("b", "كتاب", 1, "آية أخرى", "قال الله تعالى في الصبر")
        )
        val out = File.createTempFile("normsidx", ".bin")
        val tmp = File.createTempFile("normsidxtmp", ""); tmp.delete(); tmp.mkdirs()
        try {
            SearchIndex.build(docs.iterator(), out, tmp, buckets = 4, sparseStep = 8)
            val idx = SearchIndex.open(out)
            val hits = BookSearch.search(idx, "إبراهيم", limit = 3) { _, ord -> docs[ord].text }
            assertTrue("البحث ما لاقاش الآية: ${hits.size}", hits.isNotEmpty())
            assertEquals("آية إبراهيم", hits[0].title)
            idx.close()
        } finally { out.delete(); tmp.deleteRecursively() }
    }
}
