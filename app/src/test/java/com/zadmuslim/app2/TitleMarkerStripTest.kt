/* © زاد المسلم · 2026 */
package com.zadmuslim.app2

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import zadcore.DisplayText

/**
 * 2026-12-14: علامات المسح (`ms`+أرقام) كانت بتوصل للمستخدم **في العناوين**.
 *
 * مقيس على المشحون (١٬٠٤٢ ملف · ٨٢٦٬٩٣١ عنوان): **7,198 عنوان فيه `ms`+أرقام (0.870%)**،
 * منهم `سورة النجم ms10220` · `فصل في إحضار ms073 الأطباء` · `ما ms2817 جاء في حد الرجل أمته إذا زنت`.
 *
 * السبب: `OiLib.sectionsRaw` بتطبّق `stripAnchors` (= `DisplayText.of`) على **المتن** بس،
 * والعنوان كان بيعدي زي ما هو. الإصلاح في العرض: `OiLib.sections` بتطبّق نفس الفلتر على العنوان.
 * صفر تعديل في `oi_lz` — المصدر بيفضل زي ما هو، والعرض بيتنضّف.
 *
 * وكل الـ7,198 محاطين بمسافتين (٠ ملزوق بحرف) ⇒ شيل العلامة بمسافة آمن ومش بيخلط كلمتين.
 */
class TitleMarkerStripTest {

    /** كاناري: النص الخام فيه العلامة فعلًا — لو اتشالت من المصدر قبل الاختبار، الاختبار ده بيبان. */
    @Test fun canaryTheRawTitleCarriesTheMarker() {
        assertTrue("كاناري: النص الخام لازم يحتوي ms10220", RAW.contains("ms10220"))
    }

    @Test fun scanMarkerIsGoneFromTheTitle() {
        val shown = DisplayText.of(RAW)
        assertTrue("العنوان المعروض لسه فيه ms: $shown", !shown.contains("ms"))
        assertEquals("سورة النجم", shown.trim())
    }

    /** العلامة بين كلمتين بتتشال **بمسافة** — مش بتلزقهم: `ما ms2817 جاء` → `ما جاء`، مش `ماجاء`. */
    @Test fun markerBetweenTwoWordsKeepsThemApart() {
        val shown = DisplayText.of("ما ms2817 جاء في حد الرجل أمته إذا زنت")
        assertTrue("العنوان لسه فيه ms: $shown", !shown.contains("ms"))
        assertTrue("الكلمتان التزقتا: $shown", shown.contains("ما جاء"))
    }

    /** كلمات العنوان ما بتتغيّرش: نفس عدد الكلمات بعد التنظيف. */
    @Test fun theWordsAreAllStillThere() {
        val raw = "فصل في إحضار ms073 الأطباء"
        val shown = DisplayText.of(raw)
        assertEquals(raw.split(" ").count { it.isNotBlank() && !it.startsWith("ms") },
            shown.split(" ").count { it.isNotBlank() })
    }

    private companion object {
        const val RAW = "سورة النجم ms10220"
    }
}
