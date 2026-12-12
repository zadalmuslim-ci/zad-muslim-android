/* © زاد المسلم · 2026 */
package com.zadmuslim.app2

import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * ترتيب أسماء الله: شريط الترتيب فوق القايمة، والدوسة بتعيد الترتيب وبتعيد الترقيم.
 *
 * كل تست هنا **بيدوس** ويقيس أثر الدوسة على الشاشة. وجود الزرار مش دليل.
 * الترتيب نفسه (الحركات و«ال» التعريف) متقاس في `zadcore.AsmaOrderTest`؛ هنا بيتقاس
 * إن الشاشة موصولة بيه وإن الترقيم بيتحسب بعد الترتيب.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [33])
class AsmaSortTest {
    @get:Rule val rule = createComposeRule()

    /** شاشة مصنوعة بنفس القالب: ترتيبها معروف، فالتست ما بيتوقّفش على محتوى `Data`. */
    private val canary = ScreenSpec(
        id = "canarySort",
        title = "ترتيب",
        probe = { "ب" },
        coverage = "canarySortChipsReorderAndRenumber",
        layout = SpecLayout.Template,
        blocks = listOf(
            SpecBlock.Rows(
                sorts = listOf(
                    SpecSort("الأصل", "canary_sort_raw") { it },
                    SpecSort("معكوس", "canary_sort_rev") { it.reversed() },
                ),
            ) { listOf(SpecRow("ب"), SpecRow("أ"), SpecRow("ج")) },
        ),
    )

    @Test fun canarySortChipsReorderAndRenumber() {
        rule.setContent { SpecScreen(canary) }
        rule.waitForIdle()
        rule.onNodeWithText("1. ب").assertExists()
        rule.onNodeWithTag("canary_sort_rev").performClick()
        rule.waitForIdle()
        rule.onNodeWithText("1. ج").assertExists()
        rule.onNodeWithText("3. ب").assertExists()
        rule.onNodeWithTag("canary_sort_raw").performClick()
        rule.waitForIdle()
        rule.onNodeWithText("1. ب").assertExists()
    }

    private fun asmaRows(): SpecBlock.Rows =
        SpecRegistry.byId("asma")!!.blocks.first() as SpecBlock.Rows

    @Test fun asmaScreenWiresTheThreeSorts() {
        assertEquals(
            listOf("asma_sort_mushaf", "asma_sort_letters", "asma_sort_meaning"),
            asmaRows().sorts.map { it.tag },
        )
    }

    @Test fun asmaSortsArePermutationsNotFilters() {
        // الترتيب ممنوع يبلع اسم أو يكرره — التلات ترتيبات تبديل على نفس الصفوف.
        val sample = listOf(
            SpecRow("الرَّحْمَنُ", "رحمة"),
            SpecRow("الْمَلِكُ", "ملك"),
            SpecRow("الْأَحَدُ", "أحد"),
        )
        val names = sample.map { it.title }.toSet()
        asmaRows().sorts.forEach { s ->
            val out = s.of(sample)
            assertEquals("الترتيب ${s.tag} غيّر العدد", sample.size, out.size)
            assertEquals("الترتيب ${s.tag} مش تبديل", names, out.map { it.title }.toSet())
        }
    }

    @Test fun lettersSortReallyChangesTheFirstRow() {
        val sample = listOf(
            SpecRow("الرَّحْمَنُ", "رحمة"),
            SpecRow("الْأَحَدُ", "أحد"),
        )
        val out = asmaRows().sorts.first { it.tag == "asma_sort_letters" }.of(sample)
        assertEquals("الألف قبل الراء", "الْأَحَدُ", out.first().title)
    }
}
