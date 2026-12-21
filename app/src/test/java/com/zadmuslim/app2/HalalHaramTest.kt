/* © زاد المسلم · 2026 */
package com.zadmuslim.app2

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/** «حلال وحرام» — ٤٠ مدخل من الأصل المشحون: عنوان · دليل · مصدر. مفيش حقل حكم مؤلّف. */
class HalalHaramTest {

    private fun deck(): HalalHaram.Deck {
        val f = File("src/main/assets/halal_haram.json")
        assertTrue("ملف المداخل مش موجود", f.exists())
        return HalalHaram.parse(f.readText())
    }

    @Test fun theShippedFileHasFortyEntriesEachWithTitleTextAndSource() {
        val d = deck()
        assertEquals(40, d.entries.size)
        for (e in d.entries) {
            assertTrue("عنوان فاضي", e.t.isNotBlank())
            assertTrue("دليل فاضي في: " + e.t, e.b.isNotBlank())
            assertTrue("مصدر فاضي في: " + e.t, e.s.isNotBlank())
        }
    }

    @Test fun theDeckHasNoAuthoredRulingField() {
        // الشكل عقد: t/b/s وبس. أي حقل رابع (حكم/سبب/تعليق) يبقى محتوى مؤلّف — مش مسموح.
        val raw = File("src/main/assets/halal_haram.json").readText()
        val d = HalalHaram.parse(raw)
        assertEquals(40, d.entries.size)
        assertTrue(!raw.contains("\"حكم\"") && !raw.contains("\"سبب\""))
    }

    @Test fun badJsonGivesAnEmptyDeck() {
        assertEquals(0, HalalHaram.parse("{").entries.size)
        assertEquals(0, HalalHaram.parse("{\"entries\": 3}").entries.size)
    }
}
