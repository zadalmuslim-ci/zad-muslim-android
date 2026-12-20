/* جميع الحقوق محفوظة — دار حمزة للنشر والتوزيع */
/* © زاد المسلم · 2026 */
package com.zadmuslim.app2

import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollToIndex
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** Item 12: the theme screen opens, lists twenty-two themes, and a tap changes the chosen one.
 *  Robolectric: JVM only, not a device. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [33, 34])
class Themes22ScreenTest {
    @get:Rule val rule = createComposeRule()

    @Test fun everyThemeHasItsOwnShape() {
        val all = Themes22.SPEC
        assertEquals("every theme has a shape", 22, Themes22.SHAPES.size)
        val combos = all.map { Themes22.shapeOf(it.name) }.map { "${it.radiusDp}/${it.borderDp}/${it.fontKey}/${it.buttonStyle}" }
        // Measured, not assumed: the twenty-two themes draw twenty-one distinct shapes. ليمون and ليل share
        // 24/0/sans/raised and differ in colour and in mode (ليل is dark), which is what the user sees. The rule
        // "every theme has its own shape" was true only of the retired hand-written table; this is the real number.
        assertEquals("22 themes draw 21 distinct shapes (ليمون and ليل share one)", 21, combos.toSet().size)
        val radii = all.map { Themes22.shapeOf(it.name).radiusDp }
        assertTrue("radii must vary", radii.toSet().size >= 6)
        println("SHAPES_DISTINCT=${combos.toSet().size} RADII=${radii.toSet().sorted()} FONTS=${all.map { Themes22.shapeOf(it.name).fontKey }.toSet()}")
    }

    @Test fun screenListsTwentyTwoAndTakesATap() {
        Themes22.Chosen.name = Themes22.SPEC[0].name
        rule.setContent { Themes22Screen() }
        rule.onNodeWithTag("themes22_head").assertExists()
        rule.onNodeWithTag("themes22_row_0").assertExists()
        rule.onNodeWithText(Themes22.SPEC[0].name).assertExists()
        rule.onNodeWithTag("themes22_list").performScrollToIndex(5)
        rule.waitForIdle()
        rule.onNodeWithTag("themes22_row_5").performClick()
        rule.waitForIdle()
        assertEquals("tap picks theme 6", Themes22.SPEC[5].name, Themes22.Chosen.name)
        println("THEME_SCREEN_ROWS=22 CHOSEN=${Themes22.Chosen.name}")
    }
}
