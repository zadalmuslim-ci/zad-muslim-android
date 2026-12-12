/* © زاد المسلم · 2026 */
package com.zadmuslim.app2

import androidx.compose.ui.test.assertTextEquals
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithTag
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * «مصحف يتكيّف مع حفظك»: اللي اتحفظ بيظهر، واللي لسه بيتخفي، والضغطة بتفتح.
 * الشاشة بتتقاس بحالة مصنوعة — من غير مخزن مشفّر ومن غير جهاز.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [33])
class HifzHideScreenTest {
    @get:Rule val rule = createComposeRule()

    private val verses = listOf("الآية الأولى", "الآية الثانية", "الآية الثالثة")

    private fun body(memorized: Set<Int>, revealed: Set<Int> = emptySet(), v: List<String> = verses) {
        rule.setContent {
            HifzHideBody(
                surahName = "سورة الملك",
                verses = v,
                memorized = memorized,
                revealed = revealed,
                onReveal = {},
                onToggle = {},
            )
        }
        rule.waitForIdle()
    }

    private fun count(tag: String) = rule.onAllNodesWithTag(tag).fetchSemanticsNodes().size

    @Test fun theTitleIsDrawnAndTheCountIsArabic() {
        body(setOf(1))
        rule.onNodeWithTag("hifzhide_title").assertTextEquals(HIFZ_HIDE_TITLE)
        rule.onNodeWithTag("hifzhide_summary").assertTextEquals("سورة الملك · محفوظ ١ من ٣")
        // الشاشة بتقول إن التعليم يدوي — مش بتوحي بمتابعة تلقائية.
        rule.onNodeWithTag("hifzhide_how").assertTextEquals(HIFZ_HIDE_HOW)
        // ومش هيفتكرها عطل: المخفي بيتفتح بالضغط، والسطر ده بيقول كده.
        rule.onNodeWithTag("hifzhide_lost").assertTextEquals(HIFZ_HIDE_IF_LOST)
    }

    @Test fun memorizedAyahIsShownAndTheOthersAreHidden() {
        body(setOf(1))
        rule.onNodeWithTag("hifzhide_text_1").assertTextEquals("الآية الأولى")
        assertTrue("آية ٢ لازم تكون مخفية", count("hifzhide_text_2") == 0)
        assertTrue("آية ٢ لازم يبان صندوقها", count("hifzhide_hidden_2") == 1)
        assertTrue("آية ٣ لازم تكون مخفية", count("hifzhide_text_3") == 0)
    }

    @Test fun revealingAnAyahShowsItsText() {
        body(setOf(1), revealed = setOf(2))
        rule.onNodeWithTag("hifzhide_text_2").assertTextEquals("الآية الثانية")
        assertTrue(count("hifzhide_hidden_2") == 0)
    }

    @Test fun withNothingMemorizedNothingIsHiddenAndTheScreenSaysWhy() {
        body(emptySet())
        rule.onNodeWithTag("hifzhide_note").assertTextEquals(HIFZ_HIDE_EMPTY)
        rule.onNodeWithTag("hifzhide_text_1").assertTextEquals("الآية الأولى")
        rule.onNodeWithTag("hifzhide_text_3").assertTextEquals("الآية الثالثة")
        assertTrue(count("hifzhide_hidden_1") == 0)
    }

    @Test fun aSurahWithNoTextSaysSoInsteadOfDrawingAnEmptyList() {
        body(setOf(1), v = emptyList())
        rule.onNodeWithTag("hifzhide_empty_surah").assertTextEquals(HIFZ_HIDE_NO_SURAH)
        assertTrue(count("hifzhide_ayah_1") == 0)
    }
}
