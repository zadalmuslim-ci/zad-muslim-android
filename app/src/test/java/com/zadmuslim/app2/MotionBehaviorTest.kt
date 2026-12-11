package com.zadmuslim.app2

import androidx.compose.animation.core.Animatable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

/**
 * سلوك الأنيميشن مش شكله: كل انتقال لازم (١) يبدأ، (٢) يوصل لحالته النهائية، (٣) مايتعلقش.
 *
 * «بيبدأ» = الحالة الأولية مختلفة عن الهدف. «بيوصل» = بعد ما الساعة تتقدّم كفاية الهدف ظاهر.
 * «مايتعلقش» = بعد مدة أطول بكتير من مدة الانتقال مفيش شغل معلّق. مفيش PASS من غير التلاتة.
 */
@RunWith(RobolectricTestRunner::class)
class MotionBehaviorTest {

    @get:Rule
    val rule = createComposeRule()

    @Test
    fun everyDeclaredTransitionHasABudgetAndZeroDroppedFramesAllowed() {
        assertEquals("عدد الانتقالات المعلنة", 7, MotionSpec.ALL.size)
        MotionSpec.ALL.forEach {
            assertTrue(it.id + ": سقف الإطار لازم يكون ١٦٫٦٧", it.budgetMs <= MotionSpec.FRAME_BUDGET_MS)
            assertTrue(it.id + ": لازم يكون له وصف عربي", it.ar.isNotBlank())
        }
        assertEquals("سقف الإطارات الساقطة", 0, MotionSpec.DROPPED_MAX)
    }

    @Test
    fun springsSettleInsteadOfRunningForever() {
        runBlocking {
            listOf(MotionSpec.enterSpring(), MotionSpec.backSpring()).forEach { spec ->
                val a = Animatable(0f)
                a.animateTo(1f, spec)
                assertEquals("النابض ما استقرش على الهدف", 1f, a.value, 0.001f)
                assertFalse("النابض فضل يتحرك", a.isRunning)
            }
        }
    }

    @Test
    fun backProgressStartsAtZeroCompletesToOnAndCancelsBack() {
        runBlocking {
            val a = Animatable(0f)
            val p = BackProgress(a)
            assertEquals("البداية لازم تكون ٠", 0f, p.value, 0.0001f)
            p.drag(0.4f)
            assertEquals("السحب لازم يمشي بنسبة الصباع", 0.4f, p.value, 0.0001f)
            p.complete()
            assertEquals("الإكمال لازم يوصل ١", 1f, p.value, 0.001f)
            p.drag(0.3f)
            p.cancel()
            assertEquals("الإلغاء لازم يرجع ٠", 0f, p.value, 0.001f)
        }
    }

    @Test
    fun directedSwitchStartsOnFirstStateAndLandsOnSecond() {
        var forward = true
        rule.mainClock.autoAdvance = false
        rule.setContent {
            ZadDirectedSwitch(target = forward, forward = true) { t ->
                Box(Modifier.size(dpx(40f)).testTag(if (t) "a" else "b"))
            }
        }
        rule.onNodeWithTag("a").assertIsDisplayed()
        forward = false
        rule.mainClock.advanceTimeByFrame()
        rule.mainClock.advanceTimeBy(1_000)
        rule.waitForIdle()
        rule.onNodeWithTag("b").assertIsDisplayed()
        rule.mainClock.advanceTimeBy(5_000)
        rule.waitForIdle()
    }

    @Test
    fun mushafPageTurnLandsOnTheNextPageAndDoesNotHang() {
        var page = 1
        rule.mainClock.autoAdvance = false
        rule.setContent {
            ZadMushafPage(page = page, dir = MotionSpec.Dir.FORWARD) { p ->
                Box(Modifier.size(dpx(40f)).testTag("p" + p))
            }
        }
        rule.onNodeWithTag("p1").assertIsDisplayed()
        page = 2
        rule.mainClock.advanceTimeByFrame()
        rule.mainClock.advanceTimeBy(1_000)
        rule.waitForIdle()
        rule.onNodeWithTag("p2").assertIsDisplayed()
        rule.mainClock.advanceTimeBy(5_000)
        rule.waitForIdle()
    }

    @Test
    fun stateLayerKeepsSizeWhileLoading() {
        rule.setContent { ZadStateLayer(enabled = true, loading = true) { Box(Modifier.size(dpx(60f)).testTag("body")) } }
        rule.onNodeWithTag("body").assertIsDisplayed()
        val before = rule.onNodeWithTag("body").fetchSemanticsNode().size
        rule.waitForIdle()
        val after = rule.onNodeWithTag("body").fetchSemanticsNode().size
        assertEquals("المؤشر ما لازمش يغيّر مقاس المحتوى", before, after)
    }
}
