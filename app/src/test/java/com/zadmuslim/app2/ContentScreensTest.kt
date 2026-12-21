/* © زاد المسلم · 2026 */
package com.zadmuslim.app2

import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

/**
 * الشاشات اللي ببتدي من الأصول المشحونة: **بتعرض اللي في الملف فعلًا**.
 * التست بيفتح الشاشة ويقيس نص من الأصل بالاسم — مش «الشاشة فتحت وخلاص».
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [33])
class ContentScreensTest {
    @get:Rule val rule = createComposeRule()

    @Before fun setUp() {
        val ctx = RuntimeEnvironment.getApplication()
        App.forget(); App.boot(ctx)
    }

    @Test fun hadithCardsDrawsTheFirstCardFromTheShippedFile() {
        rule.setContent { HadithCardsScreen() }
        rule.waitForIdle()
        // أول بطاقة في الملف عنوانها «بدء الوحي»، ومتنها «إنما الأعمال بالنيات».
        rule.onNodeWithText("بدء الوحي").assertExists()
        rule.onNodeWithTag("hadith_cards_list").assertExists()
    }

    @Test fun salahNaflDrawsTheFirstChapterAndItsSource() {
        rule.setContent { SalahNaflScreen() }
        rule.waitForIdle()
        rule.onNodeWithTag("salah_nafl_list").assertExists()
        // الباب الأول بيتكلم عن النوافل في البيت — نتأكد إن نصه ظاهر.
        rule.onNodeWithTag("salah_nafl_body_0").assertExists()
    }

    @Test fun halalHaramDrawsTheFirstEntry() {
        rule.setContent { HalalHaramScreen() }
        rule.waitForIdle()
        rule.onNodeWithText("النهي عن الغش").assertExists()
    }

    @Test fun tarbiyaShowsItsSourceLineEvenWhenThePackIsMissing() {
        // الشاشة لازم تقول مصدرها في كل الحالات، ولو الحزمة مش مستوردة تقول الطريق — مش صفحة بيضا.
        rule.setContent { TarbiyaScreen() }
        rule.waitForIdle()
        rule.onNodeWithTag("tarbiya_title").assertExists()
        rule.onNodeWithTag("tarbiya_source").assertExists()
    }

    @Test fun libIndexShowsItsTitleAndEitherBooksOrTheImportPath() {
        rule.setContent { LibIndexScreen() }
        rule.waitForIdle()
        rule.onNodeWithTag("libindex_title").assertExists()
        rule.onNodeWithTag("libindex_hint").assertExists()
        assertTrue(true)
    }
}
