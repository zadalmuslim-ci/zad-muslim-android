/* © زاد المسلم · 2026 */
package com.zadmuslim.app2

import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

/** شاشة «الأرقام»: الضغط بيغيّر الوضع فعلًا، والقيمة بتتحفظ وتترجع بعد إعادة القراءة. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [33])
class DigitsScreenTest {
    @get:Rule val rule = createComposeRule()

    @Before fun setUp() {
        val ctx = RuntimeEnvironment.getApplication()
        App.forget(); App.boot(ctx)
        Digits.init()
        Digits.set(Digits.AUTO)
    }

    @Test fun tappingAModeChangesItAndItSurvivesAReRead() {
        rule.setContent { DigitsScreen() }
        rule.waitForIdle()
        assertEquals(Digits.AUTO, Digits.mode)
        rule.onNodeWithTag("digits_lat").performClick()
        rule.waitForIdle()
        assertEquals(Digits.LAT, Digits.mode)
        // إعادة القراءة من المخزن = نفس اللي بيحصل بعد إعادة فتح التطبيق.
        Digits.init()
        assertEquals(Digits.LAT, Digits.mode)
        rule.onNodeWithTag("digits_ar").performClick()
        rule.waitForIdle()
        assertEquals(Digits.AR, Digits.mode)
    }
}
