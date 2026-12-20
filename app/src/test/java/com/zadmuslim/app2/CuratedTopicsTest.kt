/* © زاد المسلم · 2026 */
package com.zadmuslim.app2

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * الموضوعات المختارة بيد: البحث اللي شاشة «الفهرس الموضوعي» بتستعمله.
 *
 * المقيس هنا هو العقد اللي الشاشة مبنية عليه: **المختار بيتعرض قبل نتايج الكلمات المفتاحية**
 * (الشاشة بتحط `CuratedTopics.found(q)` في أول القائمة)، والفصل معلن مش مدموج بصمت.
 */
class CuratedTopicsTest {

    /** «الشرك»: فهرس الكلمات بيرجّعه «الشِرك في المال»؛ المختار بيرجّع تعريف/معنى الشرك بأقسامه. */
    @Test fun sharikFindsTheHandPickedSections() {
        val f = CuratedTopics.found("الشرك")
        assertFalse("مفيش صفوف مختارة لـ«الشرك»", f.rows.isEmpty())
        assertTrue("كل صف لازم يكون تحت موضوع «الشرك»", f.rows.all { it.topic.contains("الشرك") })
        assertTrue("الصف لازم يحمل كتاب وقسم", f.rows.all { it.book.isNotBlank() && it.sectionTitle.isNotBlank() })
        // التشكيل بيتشال بنفس مُطبِّع البحث: «الشِّرك» لازم يوصل لنفس الصفوف.
        assertEquals(f.rows.size, CuratedTopics.found("الشِّرك").rows.size)
    }

    /** «آمنة بنت وهب»: الحالة اللي الملف نفسه بيسميها كسبب وجوده (فهرس الكلمات بيرجّع الايمان/الطعام). */
    @Test fun aminaFindsTheBiographySections() {
        val f = CuratedTopics.found("آمنة بنت وهب")
        assertEquals("صفّين في الطبقات الكبرى", 2, f.rows.size)
        assertTrue(f.rows.all { it.book.contains("الطبقات") })
    }

    /** موضوع مفيش له قسم مقروء: بيتعرض بسببه، مش بيتشال ولا بيتحوّل لصفحة فاضية. */
    @Test fun aTopicWithoutASectionShowsItsReason() {
        val f = CuratedTopics.found("نواقض")
        assertTrue("ما ينفعش يطلع صفوف", f.rows.isEmpty())
        assertEquals(1, f.missing.size)
        assertTrue("السبب لازم يكون مكتوب", f.missing[0].why.length > 10)
        assertFalse("نتيجة فاضية تمامًا لازم تتعلّم", f.empty)
    }

    /** استعلام بره المختار: صفر صفوف وصفر مفقود، عشان الشاشة تكمّل على نتايج الكلمات زي ما هي. */
    @Test fun anUnknownQueryReturnsNothing() {
        val f = CuratedTopics.found("الصلاة على النبي")
        assertTrue(f.empty)
        assertTrue(CuratedTopics.found("").empty)
    }

    /** كل موضوع مختار له صف أو سبب مفقود — مفيش موضوع بيضيع بين الاتنين. */
    @Test fun everyCuratedTopicHasRowsOrAReason() {
        for (t in CuratedTopics.topics()) {
            val hasRows = CuratedTopics.of(t).isNotEmpty()
            val hasReason = CuratedTopics.missingOf(t) != null
            assertTrue("الموضوع «$t» مالوش صف ولا سبب", hasRows || hasReason)
        }
    }
}
