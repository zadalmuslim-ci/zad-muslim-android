/* © زاد المسلم · 2026 */
package com.zadmuslim.app2

import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.assertIsDisplayed
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * مدخل «معاينات التصميم»: أربع معاينات، كل واحدة ليها id مختلف، وظاهرة من قايمة السجل
 * **برّه** Registry.all() (قرار الأب: مش شاشات مسجّلة) لكن موصولة بمدخل الإعدادات.
 * الصدق: الشاشة بتقول للمالك إنها تصميم مقترح مش شاشة شغّالة.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [33, 34])
class SkinCPreviewsTest {

    @get:Rule
    val compose = createComposeRule()

    @Test
    fun skinPreviewsListsTheFourDesignPreviews() {
        assertEquals(4, SkinCPreviews.size)
        assertEquals(4, SkinCPreviews.map { it.id }.distinct().size)
        assertTrue(SkinCPreviews.all { it.id.startsWith("skinC") })

        val all = Registry.all()
        assertTrue("المعاينات رجعت لسجل الشاشات", all.none { it.id.startsWith("skinC") })
        assertTrue("مدخل المعاينات مش في السجل", all.any { it.id == "skinPreviews" })

        compose.setContent { SkinCPreviewsList() }
        compose.onNodeWithTag("skin_previews_list").assertIsDisplayed()
        compose.onAllNodesWithText("معاينة (ج)", substring = true).assertCountEquals(4)
        assertTrue(SkinCPreviews.all { p -> runCatching { p.probe() }.isSuccess })
    }
}
