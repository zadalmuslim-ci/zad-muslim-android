/* © زاد المسلم · 2026 */
package com.zadmuslim.app2

import androidx.compose.ui.test.assertTextEquals
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * [SpecTemplate] — القالب اللي بيرسم شاشات المواصفات (`SpecLayout.Template`)، والفرع اللي فيه
 * **شريط ترتيب**: الصفوف نفسها بتتعاد ترتيبها من غير ما البيانات تتغيّر، والترقيم بيتحسب بعد الترتيب.
 *
 * [SpecTemplate] خاصة (`private`)، فبتتقاس من بابها الوحيد: [SpecScreen] بوصف مكتوب هنا.
 * مفيش اعتماد على `SpecRegistry` ولا على بيانات مشحونة — الوصف جوّه التست.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [33])
class SpecTemplateTest {
    @get:Rule val rule = createComposeRule()

    private fun spec() = ScreenSpec(
        id = "specTemplateProbe",
        title = "قالب",
        probe = { "قالب" },
        layout = SpecLayout.Template,
        coverage = "SpecTemplateTest",
        blocks = listOf(
            SpecBlock.Rows(
                sorts = listOf(
                    SpecSort("الأول", "srt_first") { it },
                    SpecSort("التاني", "srt_second") { it.reversed() },
                ),
                rows = { listOf(SpecRow("صف أ"), SpecRow("صف ب")) },
            )
        ),
    )

    @Test fun theFirstSortIsSelectedAndTheOtherSortIsNot() {
        rule.setContent { SpecScreen(spec()) }
        rule.waitForIdle()
        rule.onNodeWithTag("srt_first").assertTextEquals("[الأول]")
        rule.onNodeWithTag("srt_second").assertTextEquals("التاني")
    }

    @Test fun tappingTheOtherSortMovesTheSelectionAndKeepsBothSortsOnScreen() {
        rule.setContent { SpecScreen(spec()) }
        rule.waitForIdle()
        rule.onNodeWithTag("srt_second").performClick()
        rule.waitForIdle()
        rule.onNodeWithTag("srt_second").assertTextEquals("[التاني]")
        rule.onNodeWithTag("srt_first").assertTextEquals("الأول")
    }
}
