/* © زاد المسلم · 2026 */
package com.zadmuslim.app2

import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.hasScrollAction
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollToNode
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import org.junit.Assert.assertTrue
import org.junit.Assume
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/**
 * زمن «فحص شامل» الحقيقي على جهاز — ٣٠ دورة × ٦٠٤ فحص = ١٨٬١٢٠ حساب.
 *
 * **ليه:** الزرار بقى ظاهر للمستخدم في نسخة التسليم (قرار محمد ١٣ ديسمبر ٢٠٢٦)، فلازم نعرف الرقم
 * على جهاز حقيقي مش على الـJVM. لو الرقم بقى دقايق، الزرار محتاج شريط تقدّم واضح وإلا المستخدم
 * هيفتكره علّق. التقدّم الحي موجود (`sc_progress`)، لكن الرقم نفسه ماكانش مقيس على جهاز.
 *
 * **الرقمين اللي بيطلعهم:**
 *  - `ZAD_SELFCHECK_MS=<n>` — الزمن اللي المحرّك نفسه بيقوله (`SelfCheck.Result.ms`)، ظاهر في
 *    `sc_numbers` («الزمن: n مللي ثانية»).
 *  - `ZAD_SELFCHECK_WALL_S=<n>` — الزمن من الضغط لحد ظهور التقرير، بالثانية. ده اللي المستخدم بيحسّه.
 *
 * **بيتخطّى افتراضيًا** لأن الـsuite الكامل على الجهاز مش مكان قياس زمن: بيتشغّل لما الـrunner يبعت
 * `-e zad.selfcheck.timing 1` (الخطوة اللي في `matrix.sh` بتبعتُه). من غير الشرط ده بيتخطّى
 * (`Assume`) ومش بيسقّط حد.
 */
@RunWith(AndroidJUnit4::class)
class SelfCheckDeviceTimingTest {

    @get:Rule val rule = createAndroidComposeRule<MainActivity>()

    private fun textOf(tag: String): String =
        rule.onNodeWithTag(tag).fetchSemanticsNode().config.getOrNull(SemanticsProperties.Text)
            ?.joinToString(" ") { it.text } ?: ""

    @Test
    fun thirtyCyclesReportASecondsNumberOnDevice() {
        val args = InstrumentationRegistry.getArguments()
        Assume.assumeTrue(
            "مش قياس زمن — بيتخطّى. شغّله بـ -e zad.selfcheck.timing 1",
            args.getString("zad.selfcheck.timing") == "1",
        )

        // نفس مسار المستخدم: من الرئيسية للشاشة، وبعدها ضغطة الزرار.
        rule.onNode(hasScrollAction()).performScrollToNode(hasTestTag("home_selfcheck"))
        rule.onNodeWithTag("home_selfcheck").performClick()

        val t0 = System.nanoTime()
        rule.onNodeWithTag("run_check").performClick()

        rule.waitUntil(timeoutMillis = 300_000) {
            rule.onAllNodesWithTag("sc_numbers").fetchSemanticsNodes().isNotEmpty()
        }
        val wallS = (System.nanoTime() - t0) / 1_000_000_000.0

        val numbers = textOf("sc_numbers")
        val cycles = textOf("sc_cycles")
        val ms = Regex("الزمن:\\s*(\\d+)\\s*مللي").find(numbers)?.groupValues?.get(1)?.toLongOrNull()

        println("ZAD_SELFCHECK_CYCLES=$cycles")
        println("ZAD_SELFCHECK_NUMBERS=$numbers")
        println("ZAD_SELFCHECK_MS=${ms ?: -1}")
        println("ZAD_SELFCHECK_WALL_S=%.1f".format(wallS))

        assertTrue("التقرير مافيهوش رقم زمن — مفيش قياس: «$numbers»", ms != null && ms > 0)
        assertTrue("الدورات مش ٣٠ من ٣٠: «$cycles»", cycles.contains("30 من 30"))
        assertTrue("الزمن الداخلي مش معقول: $ms مللي", ms!! in 1L..900_000L)
    }
}
