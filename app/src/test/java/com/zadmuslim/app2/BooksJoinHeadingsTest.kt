/* © زاد المسلم · 2026 */
package com.zadmuslim.app2

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * ضم العنوان اللي متنه فاضي للقسم اللي بعده — القاعدة المقيسة على أصل «البداية والنهاية»
 * (٧٦١ قسمًا فاضيًا من ٣٬٨٦٩، و٧٥٨ منهم متنهم في القسم اللي بعده).
 *
 * الشرط الحاكم: مجموع حروف المتن قبل الضم = بعده بالحرف، وعدد الأقسام ينزل بعدد الضمّات بس.
 */
class BooksJoinHeadingsTest {

    private fun s(t: String, x: String) = BookSection(t, x)

    @Test fun emptyHeadingJoinsTheNextSectionAndKeepsItsText() {
        val before = listOf(s("قصة نوح عليه السلام", ""), s("قصته مع قومه والطوفان", "نص المتن"))
        val after = Books.joinHeadings(before)
        assertEquals(1, after.size)
        assertEquals("نص المتن", after[0].text)
        assertTrue(after[0].title.contains("قصة نوح عليه السلام"))
        assertEquals(before.sumOf { it.text.length }, after.sumOf { it.text.length })
    }

    @Test fun twoHeadingsInARowKeepBothTitlesAsOneHeadingWithSubheading() {
        val before = listOf(s("سنة سبع من الهجرة النبوية", ""), s("غزوة خيبر", ""), s("", "متن الغزوة"))
        val after = Books.joinHeadings(before)
        assertEquals(1, after.size)
        assertEquals("متن الغزوة", after[0].text)
        assertTrue(after[0].title.contains("سنة سبع من الهجرة النبوية"))
        assertTrue(after[0].title.contains("غزوة خيبر"))
        assertEquals(before.sumOf { it.text.length }, after.sumOf { it.text.length })
    }

    @Test fun noEmptySectionSurvivesWhenABodyFollows() {
        val before = listOf(s("أ", ""), s("ب", "١"), s("ج", ""), s("د", "٢٢"))
        val after = Books.joinHeadings(before)
        assertEquals(2, after.size)
        assertEquals(0, after.count { it.text.isBlank() })
        assertEquals(before.sumOf { it.text.length }, after.sumOf { it.text.length })
    }

    @Test fun trailingHeadingsAreKeptNotDeleted() {
        val before = listOf(s("باب", "متن"), s("عنوان أخير", ""))
        val after = Books.joinHeadings(before)
        assertEquals(2, after.size)
        assertEquals("عنوان أخير", after[1].title)
    }

    @Test fun sectionsWithTextAreUntouched() {
        val before = listOf(s("أ", "١"), s("ب", "٢"))
        val after = Books.joinHeadings(before)
        assertEquals(before, after)
    }
}
