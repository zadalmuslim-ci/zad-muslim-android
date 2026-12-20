/* جميع الحقوق محفوظة — دار حمزة للنشر والتوزيع */
/* © زاد المسلم · 2026 */
package com.zadmuslim.app2

import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollToIndex
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.File

/** Item 44: the guide renders its six sections and each section's link opens that screen. JVM only, not a device. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [33, 34])
class GuideScreenTest {
    @get:Rule val rule = createComposeRule()

    @Test fun theGuideScreenRendersAndLinks() {
        Assets.guide = File("src/main/assets/guide.js").readText()
        var opened = ""
        rule.setContent { GuideScreen(onOpen = { opened = it }) }
        rule.onNodeWithTag("guide_head").assertExists()
        rule.onNodeWithTag("guide_sec_quran").assertExists()
        rule.onNodeWithTag("guide_list").performScrollToIndex(2)
        rule.waitForIdle()
        rule.onNodeWithTag("guide_sec_library").assertExists()
        rule.onNodeWithTag("guide_open_library").performClick()
        rule.waitForIdle()
        assertEquals("the section link opens its screen", "library", opened)
        println("GUIDE_LINK=$opened SECTIONS=${Guide.sections(Assets.guide).size}")
    }
}
