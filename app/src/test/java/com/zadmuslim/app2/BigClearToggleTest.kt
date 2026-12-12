/* © زاد المسلم · 2026 */
package com.zadmuslim.app2

import android.content.Context
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.test.assertTextContains
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.unit.LayoutDirection
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

/**
 * مفتاح «كبير وواضح» في الإعدادات: الضغط لازم **يبان في نفس اللحظة**.
 *
 * العيب اللي بيمسكه (2026-12-12): الحالة كانت بتتقرا من [CryptoStore] مش من حالة، فالسطر كان بيفضل
 * «مقفول — اضغط عشان تفتحه» بعد الضغط، والمستخدم مش عارف إذا الضغط وصل ولا لأ. والوضع نفسه ما كانش
 * يتطبّق غير في التشغيل الجاي.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [33, 34])
class BigClearToggleTest {

    @get:Rule val rule = createComposeRule()

    @Before fun setUp() {
        val app: Context = RuntimeEnvironment.getApplication()
        App.forget(); App.boot(app)
        BigClearPrefs.set(false)
    }

    private fun mount() {
        rule.setContent {
            CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl) {
                MaterialTheme(colorScheme = Theme22Material.scheme(Theme22Material.active())) {
                    Box(Modifier.fillMaxSize()) { ZadSettingsScreen(ZadIdentity.A) }
                }
            }
        }
    }

    @Test fun pressingTheToggleFlipsTheStateLineRightAway() {
        mount()
        rule.onNodeWithTag("settings_hub").performScrollToNode(hasTestTag("settings_big_clear"))
        rule.onNodeWithTag("settings_big_clear_state").assertTextContains("مقفول", substring = true)
        assertFalse("المفتاح بدأ مقفول", BigClearPrefs.isOn())

        rule.onNodeWithTag("settings_big_clear").performClick()
        rule.waitForIdle()
        rule.onNodeWithTag("settings_big_clear_state").assertTextContains("مفتوح", substring = true)
        assertTrue("الضغط لازم يغيّر الحالة نفسها", BigClearPrefs.isOn())

        rule.onNodeWithTag("settings_big_clear").performClick()
        rule.waitForIdle()
        rule.onNodeWithTag("settings_big_clear_state").assertTextContains("مقفول", substring = true)
        assertFalse(BigClearPrefs.isOn())
    }
}
