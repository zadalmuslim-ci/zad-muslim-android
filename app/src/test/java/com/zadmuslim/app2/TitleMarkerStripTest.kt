/* © زاد المسلم · 2026 */
package com.zadmuslim.app2

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/**
 * 2026-12-14: علامات المسح (`ms`+أرقام) كانت بتوصل للمستخدم **في عناوين الأقسام**.
 *
 * مقيس على المشحون (١٬٠٤٢ ملف · ٨٢٦٬٩٣١ عنوان): **7,198 عنوان فيه `ms`+أرقام (0.870%)** —
 * `سورة النجم ms10220` · `فصل في إحضار ms073 الأطباء` · `ما ms2817 جاء في حد الرجل أمته إذا زنت`.
 * وكلهم محاطين بمسافتين (٠ ملزوق بحرف) ⇒ شيل العلامة بمسافة آمن ومش بيخلط كلمتين.
 *
 * السبب: `OiLib.sectionsRaw` بتطبّق `stripAnchors` على **المتن** بس، والعنوان كان بيعدي زي ما هو.
 * الإصلاح: `OiLib.sections` بتمرّر العنوان على `OiLib.shownTitle`. **العرض بس — `oi_lz` ما بيتغيّرش.**
 */
class TitleMarkerStripTest {

    /** كاناري: النص الخام فيه العلامة فعلًا — لو اتشالت من المصدر، الاختبار ده بيبان. */
    @Test fun canaryTheRawTitleCarriesTheMarker() {
        assertTrue("كاناري: النص الخام لازم يحتوي ms10220", RAW.contains("ms10220"))
    }

    @Test fun shownTitleHasNoScanMarker() {
        val shown = OiLib.shownTitle(RAW)
        assertTrue("العنوان المعروض لسه فيه ms: $shown", !shown.contains("ms"))
        assertEquals("سورة النجم", shown.trim())
    }

    /** العلامة بين كلمتين بتتشال **بمسافة** — مش بتلزقهم: `ما ms2817 جاء` → `ما جاء`، مش `ماجاء`. */
    @Test fun markerBetweenTwoWordsKeepsThemApart() {
        val shown = OiLib.shownTitle("ما ms2817 جاء في حد الرجل أمته إذا زنت")
        assertTrue("العنوان لسه فيه ms: $shown", !shown.contains("ms"))
        assertTrue("الكلمتان التزقتا: $shown", shown.contains("ما جاء"))
    }

    /** كلمات العنوان ما بتتغيّرش: عدد الكلمات بعد التنظيف = عددها قبل ناقص العلامة. */
    @Test fun theWordsAreAllStillThere() {
        val raw = "فصل في إحضار ms073 الأطباء"
        val shown = OiLib.shownTitle(raw)
        assertEquals(raw.split(" ").count { it.isNotBlank() && !it.startsWith("ms") },
            shown.split(" ").count { it.isNotBlank() })
    }

    /**
     * تست ساكن على الكود نفسه: `OiLib.sections` لازم تمرّر العنوان على `shownTitle`.
     * الغرض منع **الرجوع** للسطر القديم (`BookSection(j.title, …)`) — وهو اللي حصل هنا بالمرض.
     */
    @Test fun sectionsFeedsTheTitleThroughShownTitle() {
        val src = File("src/main/java/com/zadmuslim/app2/OiLib.kt")
        assertTrue("ملف OiLib.kt مش موجود من مجلد التست", src.isFile)
        val text = src.readText()
        assertTrue("sections مش بتنادي shownTitle على العنوان",
            text.contains("BookSection(shownTitle(j.title)"))
        // `sectionsRaw` بتبني أقسامًا خامة (`BookSection(it.title, …)`) قبل فلتر العرض — مسموح.
        // الممنوع: القسم اللي بيروح للعرض (`j.title` بعد الضم) ياخد العنوان بلا فلتر.
        assertTrue("فيه BookSection بياخد عنوان المعروض (j.title) بلا فلتر",
            !text.contains("BookSection(j.title"))
    }

    private companion object {
        const val RAW = "سورة النجم ms10220"
    }
}
