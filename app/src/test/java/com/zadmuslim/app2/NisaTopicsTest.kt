/* © زاد المسلم · 2026 */
package com.zadmuslim.app2

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 2026-12-21 (طلب محمد: «قولى الفلتر بيمسك إيه بالظبط»).
 *
 * الفلتر على **حقل الباب/الموضوع** في فهرس الفتاوى، ومش على عنوان الفتوى ولا نصّها.
 * التست بيقيس السلوك نفسه على أبواب حقيقية من الفهرس، وبيمنع إن حد يوسّع الفلتر بكلمة
 * عامة زي «الصلاة» فتبلع المجموعة كلها.
 */
class NisaTopicsTest {

    @Test fun womenTopicsAreCaught() {
        assertTrue(Nisa.isWomenCat("الحيض والنفاس"))
        assertTrue(Nisa.isWomenCat("الطلاق"))
        assertTrue(Nisa.isWomenCat("الحجاب والسفور"))
        assertTrue(Nisa.isWomenCat("أحكام النساء"))
        assertTrue(Nisa.isWomenCat("الرضاع"))
    }

    @Test fun generalTopicsAreNotCaught() {
        assertFalse(Nisa.isWomenCat("العبادات"))
        assertFalse(Nisa.isWomenCat("الزفاف ووليمة العرس"))
        assertFalse(Nisa.isWomenCat("الصلاة"))
        assertFalse(Nisa.isWomenCat("البيوع"))
        assertFalse(Nisa.isWomenCat(""))
    }

    @Test fun theMatchedWordIsReportedSoTheNumberCanBeAudited() {
        assertEquals("الحيض", Nisa.matchedKey("الحيض والنفاس"))
        assertEquals("الطلاق", Nisa.matchedKey("الطلاق"))
        assertNull(Nisa.matchedKey("البيوع"))
    }

    @Test fun theKeyListHasNoCatchAllWord() {
        // كلمة عامة واحدة هنا معناها إن الرقم «نساء» بيبقى كذب. ممنوع.
        for (bad in listOf("الصلاة", "العبادات", "الفتاوى", "الكتاب", "باب", "الأحكام")) {
            assertFalse("كلمة عامة في الفلتر: $bad", Nisa.TOPIC_KEYS.contains(bad))
        }
        assertTrue(Nisa.TOPIC_KEYS.isNotEmpty())
    }

    @Test fun everyCollectionIsDeclaredWithItsOwnIndex() {
        assertEquals(4, Nisa.COLLECTIONS.size)
        val tags = Nisa.COLLECTIONS.map { it.tag }
        assertEquals(tags.size, tags.toSet().size)
        for (c in Nisa.COLLECTIONS) {
            assertTrue(c.idx.endsWith("Index"))
            assertTrue(c.js.isNotBlank())
        }
    }
}
