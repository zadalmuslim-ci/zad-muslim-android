/* © زاد المسلم · 2026 */
package com.zadmuslim.app2

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.unit.LayoutDirection
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * «التفاسير»: صف الإعدادات كان بيفتح تفسير السعدي وحده ويوعد بخمسة. الشاشة دي بتعرض الخمسة كلهم،
 * وكل صف بيفتح شاشة التفسير المسجّلة بتاعته.
 *
 * مفيش رقم ثابت في التست: العدد والعناوين من [TAFSIR_ROWS] و[Tafsir.title] — نفس المصدر اللي
 * الشاشة بتقرا منه.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [33, 34])
class TafsirListScreenTest {

    @get:Rule val rule = createComposeRule()

    private fun mount() {
        rule.setContent {
            CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl) {
                MaterialTheme(colorScheme = Theme22Material.scheme(Theme22Material.active())) {
                    Box(Modifier.fillMaxSize()) { TafsirListScreen() }
                }
            }
        }
    }

    @Test fun listsEveryShippedTafsirAndEachRowOpensItsRegisteredScreen() {
        Nav.target = null
        mount()
        rule.onNodeWithTag("tafsirList_title").assertIsDisplayed()
        for (i in TAFSIR_ROWS.indices) {
            val tag = "tafsirList_row_$i"
            rule.scrollToAndAssert(rule.onNodeWithTag("tafsirList_list"), hasTestTag(tag), scrollCapFor(TAFSIR_ROWS.size))
            rule.onNodeWithTag(tag).assertExists()
            val title = Tafsir.title(TAFSIR_ROWS[i].key)
            assertTrue(
                "عنوان التفسير مش ظاهر في الشاشة: " + title,
                rule.onAllNodesWithText(title, substring = true).fetchSemanticsNodes().isNotEmpty(),
            )
        }
        // نفس التركيب (setContent بيتنادى مرة واحدة): كل ضغطة بتغيّر Nav.target لشاشة التفسير بتاعتها.
        for (i in TAFSIR_ROWS.indices) {
            Nav.target = null
            val tag = "tafsirList_row_$i"
            rule.scrollToAndAssert(rule.onNodeWithTag("tafsirList_list"), hasTestTag(tag), scrollCapFor(TAFSIR_ROWS.size))
            rule.onNodeWithTag(tag).performClick()
            assertEquals(
                "الصف " + TAFSIR_ROWS[i].key + " لازم يفتح " + TAFSIR_ROWS[i].go,
                TAFSIR_ROWS[i].go, Nav.target,
            )
        }
        Nav.target = null
    }
}
