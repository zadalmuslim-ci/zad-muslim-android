/* © زاد المسلم · 2026 */
package com.zadmuslim.app2

import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.longClick
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.sp
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * مسبار الإيماءة: هل الضغط المطوّل بيوصّل إزاحة أصلًا؟
 *
 * **ده مش تست ميزة، ده مسبار.** لو عدّى ⇒ الإيماءة موصّلة، والسلوك (علّم/شيل) ليه أساس.
 * لو فشل ⇒ واحد من اتنين: إما الإيماءة مش موصّلة فعلًا (**عطل حقيقي**)، أو Robolectric مش بيدّي
 * `longClick` على Compose (**القياس محتاج جهاز**). الاتنين معلومة، والاتنين أحسن من «مش عارف».
 *
 * ولو فشل: **متحذفهوش** — الفشل نفسه هو الدليل.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [33])
class LongPressProbeTest {
    @get:Rule val rule = createComposeRule()

    @Test fun aLongPressReportsAnOffsetInsideTheText() {
        val seen = ArrayList<Int>()
        val text = "الجملة الأولى هنا. والثانية هناك."
        rule.setContent {
            WordTapText(
                text = text,
                color = Color.Black,
                fontSize = 16.sp,
                lineHeight = 24.sp,
                fontFamily = null,
                textAlign = TextAlign.Unspecified,
                modifier = Modifier.testTag("probe_line"),
                onWord = {},
                onLongPressOffset = { seen.add(it) },
            )
        }
        rule.waitForIdle()
        rule.onNodeWithTag("probe_line").performTouchInput { longClick(center) }
        rule.waitForIdle()
        assertTrue("الضغط المطوّل ما وصّلش ولا إزاحة: seen=$seen", seen.isNotEmpty())
        assertTrue(
            "الإزاحة برّه النص: $seen (طول النص ${text.length})",
            seen.all { it in 0..text.length },
        )
    }
}
