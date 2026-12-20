/* جميع الحقوق محفوظة — دار حمزة للنشر والتوزيع */
/* © زاد المسلم · 2026 */
package zadcore

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class SearchNormTest {
    @Test fun unifiesAlefHamzaAndAlefMaqsura() {
        assertEquals(SearchNorm.norm("أحمد"), SearchNorm.norm("احمد"))
        assertEquals(SearchNorm.norm("مصطفى"), SearchNorm.norm("مصطفي"))
    }

    @Test fun unifiesTaaMarbutaAndHaa() { assertEquals(SearchNorm.norm("صلاة"), SearchNorm.norm("صلاه")) }

    @Test fun removesDiacriticsAndTatweel() {
        assertEquals("كتاب", SearchNorm.norm("كِتَاب"))
        assertEquals("كتاب", SearchNorm.norm("كـــتاب"))
    }

    @Test fun expandsTheSallallahuGlyph() { assertTrue(SearchNorm.norm("ﷺ").contains(SearchNorm.norm("صلى الله عليه وسلم"))) }

    @Test fun digitsAndSpaces() { assertEquals("1 2", SearchNorm.norm("١   ٢")) }

    /** Canary: the normaliser must NOT merge two different words, otherwise search would return noise. */
    @Test fun keepsDifferentWordsApart() {
        assertTrue(SearchNorm.norm("بيت") != SearchNorm.norm("بنت"))
        assertEquals(SearchNorm.norm("الصلاة في المسجد").split(" "), SearchNorm.terms("الصلاة في المسجد"))
    }
}
