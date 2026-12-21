/* © زاد المسلم · 2026 */
package com.zadmuslim.app2

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/**
 * بطاقات الحديث — الملف المشحون نفسه هو المصدر: ٤٢ بطاقة، كل واحدة بمتنها ومصدرها.
 * التست بيقرا **الأصل اللي في الشجرة** (مش نسخة في الكود)، فأي تعديل في الملف بيتقاس هنا.
 */
class HadithCardsTest {

    private fun deck(): HadithCards.Deck {
        val f = File("src/main/assets/hadith_cards.json")
        assertTrue("ملف البطاقات مش موجود: " + f.absolutePath, f.exists())
        return HadithCards.parse(f.readText())
    }

    @Test fun theShippedFileHasFortyTwoCardsEachWithMatnAndSource() {
        val d = deck()
        assertEquals(42, d.cards.size)
        for (c in d.cards) {
            assertTrue("بطاقة " + c.id + " متنها فاضي", c.matn.isNotBlank())
            assertTrue("بطاقة " + c.id + " نصها فاضي", c.text.isNotBlank())
            assertTrue("بطاقة " + c.id + " بلا مصدر", c.source.contains("صحيح"))
            assertTrue("بطاقة " + c.id + " بلا مرجع", c.ref.isNotBlank())
        }
    }

    @Test fun matnIsTheProphetsWordsAndShorterThanTheFullText() {
        val d = deck()
        for (c in d.cards) {
            assertTrue("متن أطول من النص الكامل في " + c.id, c.matn.length <= c.text.length)
            // المتن من غير السند: ما يبدأش بـ«حدثنا» ولا «أخبرنا».
            assertTrue("بطاقة " + c.id + " متنها فيه سند", !c.matn.startsWith("حدثنا") && !c.matn.startsWith("أخبرنا"))
        }
    }

    @Test fun numberingIsDeclaredAsDigitalEdition() {
        // الملف نفسه بيقول إن الترقيم ترقيم النسخة الرقمية — والملاحظة بتتعرض للمستخدم.
        val d = deck()
        assertTrue(d.note.contains("النسخة الرقمية"))
        assertTrue(d.cards.all { it.ref.contains("النسخة الرقمية") })
    }

    @Test fun badJsonGivesAnEmptyDeckInsteadOfCrashing() {
        assertEquals(0, HadithCards.parse("{").cards.size)
        assertEquals(0, HadithCards.parse("{\"entries\": 5}").cards.size)
    }
}
