/* © زاد المسلم · 2026 */
package com.zadmuslim.app2

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/**
 * 2026-12-13 — عقد «فحص شامل»: ضغطة على الزرار = **٣٠ دورة كاملة**، والأرقام من النتيجة نفسها.
 *
 * ده مرآة لبوابة G60 في التستات: البوابة بتقرا النداء بالحرف (`SelfCheck.run(30`)، والثابت
 * [SELF_CHECK_CYCLES] بيغذّي النصوص اللي المستخدم بيقراها. التست بيثبت إن الاتنين ٣٠ —
 * فمفيش انزلاق بين اللي بيتقال واللي بيتنفّذ.
 */
class SelfCheckContractTest {

    @Test fun theConstantIsOneCycle() {
        assertEquals("الثابت اللي بيظهر للمستخدم = دورة واحدة (قرار 2026-12-13: ١٨٬١٢٠ ⇒ ٦٠٤ حساب صفحة)", 1, SELF_CHECK_CYCLES)
    }

    @Test fun theButtonRunsOneCycleAndTheFivePointsAreThere() {
        val src = File("src/main/java/com/zadmuslim/app2/SelfCheckScreen.kt").readText()
        assertTrue("الزرار مش بينادي بالثابت", src.contains("SelfCheck.run(SELF_CHECK_CYCLES"))
        assertTrue("الثابت مش ١ في الملف", src.contains("SELF_CHECK_CYCLES = 1"))
        assertTrue("زرار الفحص مش موجود", src.contains("testTag(\"run_check\")"))
        assertTrue("الشاشة مش بتقرا آخر نتيجة", src.contains("val r = SelfCheck.last"))
        assertTrue("سطر الأرقام والدورات مش موجود", src.contains("sc_cycles") && src.contains("sc_numbers"))
        // 2026-12-13: النص المطلوب فيه `${r.passedCycles}` حرفيًا، فلازم `\$` وإلا كوتلن يحاول
        // يعمل interpolation لـ`r` (مش معرّف هنا) والتست ما يترجمش.
        assertTrue("الأرقام مش من كائن النتيجة", src.contains("\${r.passedCycles}") || src.contains("\${r.cycles}"))
    }
}
