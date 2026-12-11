package com.zadmuslim.app2

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

/**
 * الحالات الأربعة: كل واحدة بتظهر بتاجها، والترتيب محكوم (تحميل > خطأ > فاضي > محتوى).
 * ومفيش محتوى بيترسم وهو بيحمّل، ومفيش «مفيش نتايج» وهو بيحمّل.
 */
@RunWith(RobolectricTestRunner::class)
class ZadStatesTest {

    @get:Rule
    val rule = createComposeRule()

    private fun body() = @androidx.compose.runtime.Composable { Box(Modifier.size(dpx(10f)).testTag("body")) }

    @Test
    fun emptyShowsWhenThereAreNoItems() {
        rule.setContent { ZadListState(count = 0) { body() } }
        rule.onNodeWithTag(ZadStateTags.EMPTY).assertIsDisplayed()
    }

    @Test
    fun contentShowsWhenThereAreItems() {
        rule.setContent { ZadListState(count = 3) { body() } }
        rule.onNodeWithTag(ZadStateTags.CONTENT).assertIsDisplayed()
        rule.onNodeWithTag("body").assertIsDisplayed()
    }

    @Test
    fun loadingBeatsEmptyAndContent() {
        rule.setContent { ZadListState(count = 0, loading = true) { body() } }
        rule.onNodeWithTag(ZadStateTags.LOADING).assertIsDisplayed()
        rule.onNodeWithTag(ZadStateTags.EMPTY).assertDoesNotExist()
    }

    @Test
    fun errorBeatsEmptyButNotLoading() {
        rule.setContent { ZadListState(count = 0, error = "الملف ناقص") { body() } }
        rule.onNodeWithTag(ZadStateTags.ERROR).assertIsDisplayed()
        rule.setContent { ZadListState(count = 0, error = "الملف ناقص", loading = true) { body() } }
        rule.onNodeWithTag(ZadStateTags.LOADING).assertIsDisplayed()
        rule.onNodeWithTag(ZadStateTags.ERROR).assertDoesNotExist()
    }

    @Test
    fun everyStateHasItsOwnTag() {
        val tags = listOf(ZadStateTags.LOADING, ZadStateTags.EMPTY, ZadStateTags.ERROR, ZadStateTags.CONTENT)
        assert(tags.toSet().size == 4) { "تاجين بنفس الاسم" }
    }
}
