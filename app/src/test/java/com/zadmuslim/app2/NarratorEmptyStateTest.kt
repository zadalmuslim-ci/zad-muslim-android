/* © زاد المسلم · 2026 */
package com.zadmuslim.app2

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertDoesNotExist
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import org.junit.After
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * 2026-12-14 (أمر المالك): «`lastFailure` مخزّن ومحدش بيقراه = نفس غلطة `ErrLog` بالحرف».
 * القايمة الفاضية لسبب معلن لازم تعلن السبب على الشاشة، مش تسيبه في السجل.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [33, 34])
class NarratorEmptyStateTest {

    @get:Rule val rule = createComposeRule()

    @After fun tearDown() { NarratorCardsApp.lastFailure = null }

    @Test
    fun unreadableIndex_showsTheReasonAboveTheEmptyList() {
        NarratorCardsApp.lastFailure = "فهرس الرواة مش مقروء — القايمة فاضية لسبب، مش لأن الراوي بلا أحاديث"
        rule.setContent { NarratorScreen("راوٍ", {}, rowsSource = { emptyList() }) }
        rule.onNodeWithTag("narrator_empty_reason").assertIsDisplayed()
    }

    @Test
    fun readableIndex_showsNoReason() {
        NarratorCardsApp.lastFailure = null
        rule.setContent { NarratorScreen("راوٍ", {}, rowsSource = { emptyList() }) }
        rule.onNodeWithTag("narrator_empty_reason").assertDoesNotExist()
    }
}
