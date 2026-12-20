/* جميع الحقوق محفوظة — دار حمزة للنشر والتوزيع */
/* © زاد المسلم · 2026 */
package com.zadmuslim.app2

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 2026-12-11 (G107): قاعدة العنوان المقطوع.
 * كل حالة هنا مأخوذة من الملفات المشحونة أو من عنوان سليم حقيقي — مفيش حالة مخترعة.
 */
class CutTitleTest {

    @Test fun danglingParticleIsCut() {
        // dalayl01.lzma القسم ١ — العنوان الفعلي المشحون (اتقصّ عند سقف، وبينتهي بحرف جر بلا معمول)
        assertTrue(CutTitle.isCut("وصلى الله على سيدنا محمد وآله وصحبه وسلم تسليما كثيرا دائما أبدا إلى"))
        assertTrue(CutTitle.isCut("باب ما جاء في الصلاة على"))
        assertTrue(CutTitle.isCut("ذكر ما ورد في"))
    }

    @Test fun truncatedNameIsCut() {
        assertTrue(CutTitle.isCut("حدثنا عبد الله بن"))
        assertTrue(CutTitle.isCut("محمد بن إسماعيل ابن"))
    }

    @Test fun bodyLineIsCut() {
        assertTrue(CutTitle.isCut("قال:"))
        assertTrue(CutTitle.isCut("قال"))
        assertTrue(CutTitle.isCut("حدثنا فلان قال"))
    }

    @Test fun leakedMarkerIsCut() {
        assertTrue(CutTitle.isCut("# باب كذا"))
        assertTrue(CutTitle.isCut("باب في الصلاة #"))
    }

    @Test fun realTitlesAreKept() {
        assertFalse(CutTitle.isCut("باب ما جاء في الصلاة"))
        assertFalse(CutTitle.isCut("عبد الله بن المبارك"))
        assertFalse(CutTitle.isCut("سورة الفاتحة"))
        assertFalse(CutTitle.isCut("كتاب الإيمان"))
        assertFalse(CutTitle.isCut(""))
        assertFalse(CutTitle.isCut("   "))
    }

    @Test fun cutTitleFallsBackToBodyAndKeepsText() {
        val s = BookSection("حدثنا عبد الله بن", "بسم الله الرحمن الرحيم\nيوم الدين")
        assertEquals("", s.shownTitle)
        assertEquals("بسم الله الرحمن الرحيم", s.label)
        assertEquals("بسم الله الرحمن الرحيم\nيوم الدين", s.text) // المتن كامل، صفر تغيير
    }

    @Test fun goodTitleIsShownAndTextUntouched() {
        val s = BookSection("كتاب الإيمان", "المتن")
        assertEquals("كتاب الإيمان", s.shownTitle)
        assertEquals("كتاب الإيمان", s.label)
        assertEquals("المتن", s.text)
    }
}
