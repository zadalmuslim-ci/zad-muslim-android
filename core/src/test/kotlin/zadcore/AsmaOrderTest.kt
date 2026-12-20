/* © زاد المسلم · 2026 */
package zadcore

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * ترتيب الأسماء: الحركات و«ال» التعريف ما يغيّروش الترتيب، والفهارس ترجع على القايمة الأصلية.
 */
class AsmaOrderTest {

    private val names = listOf("الرَّحْمَنُ", "الرَّحِيمُ", "الْمَلِكُ", "الْقُدُّوسُ", "السَّلاَمُ", "الْأَحَدُ")

    @Test fun keyStripsMarksAndTheDefiniteArticle() {
        assertEquals("رحمن", AsmaOrder.key("الرَّحْمَنُ"))
        assertEquals("قدوس", AsmaOrder.key("الْقُدُّوسُ"))
        assertEquals("أحد", AsmaOrder.key("الْأَحَدُ"))
    }

    @Test fun keyKeepsTheWordWhenAlIsPartOfIt() {
        // «الله» مش «ال» + «له» — لازم تفضل زي ما هي عشان الترتيب ما يبقاش غلط
        assertEquals("الله", AsmaOrder.key("اللَّهُ"))
    }

    @Test fun byLettersIgnoresDiacritics() {
        // الألف قبل الحاء قبل السين قبل القاف قبل الميم قبل الراء
        val got = AsmaOrder.byLetters(names).map { AsmaOrder.key(names[it]) }
        assertEquals(listOf("أحد", "رحمن", "رحيم", "سلام", "قدوس", "ملك").sorted(), got.sorted())
        assertTrue("الترتيب لازم يكون تصاعدي", got == got.sorted())
    }

    @Test fun byLettersReturnsIndicesNotCopies() {
        val ix = AsmaOrder.byLetters(names)
        assertEquals("كل اسم مرة واحدة", names.size, ix.toSet().size)
        assertEquals(names.size, ix.size)
        assertEquals("الأول في الترتيب هو الأحد", 5, ix.first())
    }

    @Test fun byMeaningPutsBlankMeaningsLast() {
        val m = listOf("رحمة", "رحمة", "ملك", "", "سلام", "أول")
        val ix = AsmaOrder.byMeaning(names, m)
        assertEquals("الفاضي آخر واحد", 3, ix.last())
        assertEquals("كل اسم مرة واحدة", names.size, ix.toSet().size)
    }

    @Test fun orderIsStableForEqualKeys() {
        val same = listOf("الْأَوَّلُ", "الأول")
        assertEquals(listOf(0, 1), AsmaOrder.byLetters(same))
    }
}
