/* © زاد المسلم · 2026 */
package com.zadmuslim.app2

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * إثبات «الواجهة تقول الحقيقة» على الـJVM: النتيجة القوية، القريبة، واقتراح الكلمات.
 * الكاناري جوّه نفس الملف: مدخلات فاضية ⇒ مفيش كراش ومفيش اقتراح مخترع.
 */
class SearchHonestyTest {

    @Test fun كل_النتايج_قوية_مفيش_رسالة() {
        val v = SearchHonesty.judge("صلاة الجماعة", listOf(2, 2, 2), 2, listOf("الصلاة في الجماعة", "الجماعة"))
        assertEquals(3, v.strong)
        assertEquals(0, v.weak)
        assertNull("رسالة على نتايج قوية = إنذار كاذب", v.message)
        assertTrue(v.suggestions.isEmpty())
    }

    @Test fun مفيش_قوية_بيطلع_رسالة_واقتراحات_من_النص() {
        val texts = listOf(
            "الصلاة في الجماعة أفضل من صلاة الفذ بسبع وعشرين درجة",
            "الجماعة رحمة والفرقة عذاب",
            "من صلى الجماعة كتبت له براءة",
        )
        val v = SearchHonesty.judge("صلاة الجماعة", listOf(1, 1, 1), 2, texts)
        assertEquals(0, v.strong)
        assertEquals(3, v.weak)
        assertEquals(SearchHonesty.NO_STRONG, v.message)
        assertTrue("لازم ٣ اقتراحات على الأقل", v.suggestions.isNotEmpty())
        assertTrue("الاقتراح من نص النتايج مش من السؤال", v.suggestions.none { it == "صلاة" || it == "الجماعة" })
        assertTrue("أطول من حرفين", v.suggestions.all { it.length >= 3 })
    }

    @Test fun صفر_نتايج_بيطلع_نفس_الرسالة_مش_مفيش_نتايج() {
        val v = SearchHonesty.judge("شيء غير موجود", emptyList(), 2, emptyList())
        assertEquals(SearchHonesty.NO_STRONG, v.message)
        assertTrue("مفيش نص ⇒ مفيش اقتراح مخترع", v.suggestions.isEmpty())
    }

    // 2026-12-13 (كومبايل أحمر): الاسم كان فيه شدّة (ّ) — مش حرف تعريف في Kotlin، فالكومبايلر
    // قراه «دالة بلا جسم». الاسم بقى ASCII، والتست نفسه ما اتغيّرش.
    @Test fun mixedStrongAndWeakPassesWithoutMessage() {
        val v = SearchHonesty.judge("صلاة الجماعة", listOf(2, 1), 2, listOf("الصلاة", "الجماعة"))
        assertEquals(1, v.strong)
        assertEquals(1, v.weak)
        assertNull(v.message)
    }

    @Test fun كاناري_مدخلات_فاضية_بلا_كراش() {
        val v = SearchHonesty.judge("", emptyList(), 0, listOf(""))
        assertEquals(0, v.strong)
        assertEquals(0, v.weak)
        assertTrue(v.suggestions.isEmpty())
    }
}
