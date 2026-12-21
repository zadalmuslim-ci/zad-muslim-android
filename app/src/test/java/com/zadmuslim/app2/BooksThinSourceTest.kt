/* © زاد المسلم · 2026 */
package com.zadmuslim.app2

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 2026-12-21 (قرار main): «سطر الأبواب المخفية» بيتفرّق بين كتاب مصدره ناقص في الشجرة
 * وكتاب عنده عنوان بلا نص. الفرق مش تجميلي: الأول معناه «النص مش موجود أصلًا»،
 * والتاني معناه «العنوان فاضي في المصدر» — ولو الاتنين اتكتبوا بنفس الكلام، الشاشة بتكذب.
 *
 * المفاتيح **سوابق** مش أسماء كاملة: المفتاح بييجي `ojx` مرة و`ojx01` مرة.
 * المقيس على `oi_books.json` (٩٤١ مفتاحًا): السوابق الخمسة بتمسك ٦ مفاتيح
 * (`x059` · `ojx` · `ojx01` · `x05901` · `x05902` · `x05903`)، والاسم الكامل بيمسك ٢ بس.
 */
class BooksThinSourceTest {

    @Test fun thinSourceIsMatchedByPrefixNotByFullName() {
        // المفتاح اللي بييجي مرقّم (ojx01) لازم يتمسك — ده اللي المقارنة الحرفية كانت بتفوّته.
        assertTrue(Books.isThinSource("ojx01"))
        assertTrue(Books.isThinSource("x05902"))
        // والمفتاح المجرّد نفسه كمان.
        assertTrue(Books.isThinSource("ojx"))
        assertTrue(Books.isThinSource("x059"))
    }

    @Test fun aNormalBookIsNotThin() {
        for (k in listOf("bukhari", "bzd", "riyad", "oi_lz_ibnqysalat1")) {
            assertFalse("كتاب عادي اتحسب ناقص المصدر: $k", Books.isThinSource(k))
        }
    }

    @Test fun thinBookSaysTheSourceIsMissing() {
        assertEquals("٧ بابًا مخفيًا — النص مش موجود في المصدر", Books.hiddenLine(7, "ojx01"))
    }

    @Test fun normalBookKeepsTheOldWordingExactly() {
        // النص القديم بالحرف — مفيش تغيير في كلام الشاشة لغير الكتب الناقصة.
        assertEquals("٧ عنوانًا بلا نص — مخفي", Books.hiddenLine(7, "bukhari"))
    }

    @Test fun theTestTagSeparatesTheTwoStates() {
        assertEquals("lib_thin", Books.hiddenTag("lib", "x05901"))
        assertEquals("lib_hidden_count", Books.hiddenTag("lib", "bukhari"))
    }
}
