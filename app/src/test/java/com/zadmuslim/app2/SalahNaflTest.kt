/* © زاد المسلم · 2026 */
package com.zadmuslim.app2

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/**
 * «الصلوات غير المفروضة» — ٥ أبواب من الأصل المشحون، بلا تعليق ولا حكم.
 * التست بيقرا الملف اللي في الشجرة، فالأرقام اللي بتتعرض هي اللي في `s` بالحرف.
 */
class SalahNaflTest {

    private fun deck(): SalahNafl.Deck {
        val f = File("src/main/assets/salah_nafl.json")
        assertTrue("ملف الأبواب مش موجود", f.exists())
        return SalahNafl.parse(f.readText())
    }

    @Test fun theShippedFileHasFiveChaptersEachWithTextAndSource() {
        val d = deck()
        assertEquals(5, d.chapters.size)
        for (c in d.chapters) {
            assertTrue(c.t.isNotBlank())
            assertTrue(c.b.length > 80)
            assertTrue("مصدر ناقص: " + c.t, c.s.contains("رياض الصالحين"))
        }
    }

    @Test fun hadithNumbersComeFromTheFileNotFromAMessage() {
        // الأرقام اللي في الملف: ١١٢٨ · ١١٣٢ · ١١٣٩ · ١١٤٣ · ١١٨٧ — بالترتيب.
        val d = deck()
        val numbers = listOf("١١٢٨", "١١٣٢", "١١٣٩", "١١٤٣", "١١٨٧")
        for (n in numbers) {
            assertTrue("الرقم " + n + " مش في أي مصدر", d.chapters.any { it.s.contains(n) })
        }
    }

    @Test fun nothingIsAuthoredBeyondTheSourceFields() {
        // الشاشة بتعرض ت وبس — مفيش حقل تالت فيه تعليق أو حكم.
        val d = deck()
        for (c in d.chapters) {
            assertTrue(c.b.isNotBlank())
            assertTrue(!c.b.contains("قال الإمام") && !c.b.contains("والحكم"))
        }
    }

    @Test fun badJsonGivesAnEmptyDeck() {
        assertEquals(0, SalahNafl.parse("{").chapters.size)
        assertEquals(0, SalahNafl.parse("{\"entries\": 1}").chapters.size)
    }
}
