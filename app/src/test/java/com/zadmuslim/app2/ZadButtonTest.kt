/* جميع الحقوق محفوظة — دار حمزة للنشر والتوزيع */
/* © زاد المسلم · 2026 */
package com.zadmuslim.app2

import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** Item 11: the design-language button — depth, a press state, a short press-down, and a theme-derived sheen.
 *  Robolectric: JVM only, not a device. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [33, 34])
class ZadButtonTest {
    @get:Rule val rule = createComposeRule()

    @Test fun pressIsShortAndVisible() {
        assertEquals("press depth", 2, ZadButtonSpec.PRESS_DP)
        assertTrue("press must finish inside 200 ms", ZadButtonSpec.PRESS_MS <= 200)
        assertEquals("resting sink", 0f, ZadButtonSpec.sink(false))
        assertEquals("pressed sink", 2f, ZadButtonSpec.sink(true))
        assertTrue("shadow must drop on press", ZadButtonSpec.elevation(true) < ZadButtonSpec.elevation(false))
        println("BUTTON_PRESS_DP=${ZadButtonSpec.PRESS_DP} PRESS_MS=${ZadButtonSpec.PRESS_MS} SHADOW_REST=${ZadButtonSpec.elevation(false)} SHADOW_DOWN=${ZadButtonSpec.elevation(true)}")
    }

    /** قرار 2026-12-07: radiusOk لازم يتنادى على الزر نفسه، مش على Themes22 بس.
     *  الزرار بياخد نصف القطر من توكن السمة، والاحتياطي ZadButtonSpec.RADIUS_DP — الاتنين لازم مسموحين. */
    @Test fun buttonRadiusIsInsideTheAllowedSet() {
        assertTrue("RADIUS_DP برّه المسموح: " + ZadButtonSpec.RADIUS_DP, DesignTokens.radiusOk(ZadButtonSpec.RADIUS_DP))
        for (t in Themes22.SPEC) {
            val r = t.cardRadiusDp.takeIf { it > 0 } ?: ZadButtonSpec.RADIUS_DP
            assertTrue("radius " + r + " على السمة " + t.name, DesignTokens.radiusOk(r))
        }
        println("BUTTON_RADIUS fallback=" + ZadButtonSpec.RADIUS_DP + " themes=" + Themes22.SPEC.size)
    }

    @Test fun sheenFollowsTheThemeColour() {
        val dark = Color(0.05f, 0.35f, 0.27f)
        val light = Color(0.85f, 0.85f, 0.85f)
        val s1 = ZadButtonSpec.sheen(dark)
        val s2 = ZadButtonSpec.sheen(light)
        assertTrue("sheen must lift the container", s1.green > dark.green && s1.blue > dark.blue)
        assertTrue("sheen must follow the theme, not be fixed", s1.red != s2.red)
        println("SHEEN_DARK=${s1.red},${s1.green},${s1.blue} SHEEN_LIGHT=${s2.red},${s2.green},${s2.blue}")
    }

    @Test fun buttonRendersAndTakesAClick() {
        var clicked = 0
        rule.setContent {
            androidx.compose.material3.MaterialTheme {
                ZadFilledButton(onClick = { clicked++ }, modifier = Modifier.testTag("b1")) {
                    androidx.compose.material3.Text("ابدأ")
                }
            }
        }
        rule.onNodeWithTag("b1").performClick()
        rule.waitForIdle()
        assertEquals("click reached the handler", 1, clicked)
        println("BUTTON_CLICKED=1")
    }
}
