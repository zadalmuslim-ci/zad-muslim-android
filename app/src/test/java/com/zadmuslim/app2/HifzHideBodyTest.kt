/* © زاد المسلم · 2026 */
package com.zadmuslim.app2

import androidx.compose.ui.test.assertTextEquals
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * [HifzHideBody] — جسم الشاشة كدالة نقيّة (حالة داخلة · رسم خارج).
 *
 * `HifzHideScreenTest` بيقيس الشاشة الكاملة بستورها؛ ده بيقيس **الجسم** بحالة صريحة، فبيثبت
 * إن الإخفاء والكشف بيتحكموا في الحالة اللي بتوصله مش في أي حاجة تانية.
 *
 * **الفهرسة واحدة (1-based)** زي ما الشاشة بتشتغل: `memorized` و`revealed` بيستقبلوا أرقام الآيات
 * زي ما هي معروضة للمستخدم.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [33])
class HifzHideBodyTest {
    @get:Rule val rule = createComposeRule()

    private val verses = listOf("الآية الأولى", "الآية الثانية")

    private fun count(tag: String) = rule.onAllNodesWithTag(tag).fetchSemanticsNodes().size

    @Test fun memorizedAyahIsDrawnAndTheOtherIsABox() {
        rule.setContent {
            HifzHideBody(
                surahName = "سورة تجريبية",
                verses = verses,
                memorized = setOf(1),
                revealed = emptySet(),
                onReveal = {},
                onToggle = {},
            )
        }
        rule.waitForIdle()
        rule.onNodeWithTag("hifzhide_text_1").assertTextEquals("الآية الأولى")
        assertTrue("الآية ٢ لازم تفضل مخفية", count("hifzhide_text_2") == 0)
        assertTrue("الآية ٢ لازم يبان صندوقها", count("hifzhide_hidden_2") == 1)
    }

    @Test fun revealedStateOpensTheBoxWithoutTouchingTheMemorizedSet() {
        rule.setContent {
            HifzHideBody(
                surahName = "سورة تجريبية",
                verses = verses,
                memorized = setOf(1),
                revealed = setOf(2),
                onReveal = {},
                onToggle = {},
            )
        }
        rule.waitForIdle()
        rule.onNodeWithTag("hifzhide_text_2").assertTextEquals("الآية الثانية")
        assertTrue("الصندوق لازم يختفي بعد الكشف", count("hifzhide_hidden_2") == 0)
    }

    @Test fun tappingAHiddenBoxAsksTheCallerToRevealThatAyah() {
        var asked: Int? = null
        rule.setContent {
            HifzHideBody(
                surahName = "سورة تجريبية",
                verses = verses,
                memorized = setOf(1),
                revealed = emptySet(),
                onReveal = { asked = it },
                onToggle = {},
            )
        }
        rule.waitForIdle()
        rule.onNodeWithTag("hifzhide_hidden_2").performClick()
        rule.waitForIdle()
        assertTrue("الضغط على صندوق مخفي مابلّغش صاحبه بالآية", asked == 2)
    }
}
