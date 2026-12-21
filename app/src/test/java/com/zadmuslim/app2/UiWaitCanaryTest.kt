/* © زاد المسلم · 2026 */
package com.zadmuslim.app2

import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material3.Text
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * كاناري الـhelper: الهدف الغائب **يفشل بسرعة**، مش يعلّق.
 *
 * ده الاختبار اللي بيحرس الإصلاح نفسه: قبل الـhelper، `performScrollToNode` على هدف مش موجود
 * كانت بتلف `while (true)` (٤٥٩ ثانية CPU من ٥٢٨ في jstack). الحد الزمني هنا ٥ ثواني،
 * والاختبار بيفشل لو عدّاها — يعني التعليق رجع.
 *
 * مش بيفتح التطبيق: قائمة صغيرة على الشاشة، عشان القياس يبقى على الـhelper وحده.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class UiWaitCanaryTest {

    @get:Rule val rule = createComposeRule()

    private fun rows(n: Int) {
        rule.setContent {
            LazyColumn(Modifier.fillMaxSize().testTag("canary_list")) {
                items(n) { i -> Text("صف $i", Modifier.testTag("canary_row_$i")) }
            }
        }
    }

    /** الهدف الغائب: لازم يرمي، ولازم يرمي في أقل من ٥ ثواني. */
    @Test fun absentTargetFailsInUnderFiveSeconds() {
        rows(500)
        val t0 = System.nanoTime()
        var thrown: Throwable? = null
        try {
            rule.scrollToAndAssert(rule.onNodeWithTag("canary_list"), hasTestTag("canary_absent"))
        } catch (e: Throwable) {
            thrown = e
        }
        val ms = (System.nanoTime() - t0) / 1_000_000
        println("CANARY_ABSENT_MS=$ms")
        if (thrown == null) fail("هدف مش موجود عدّى من غير فشل — الـhelper مش بيمسك الحالة")
        assertTrue("الفشل مش AssertionError: " + thrown!!.javaClass.name, thrown is AssertionError)
        assertTrue(
            "الرسالة لازم تقول السقف (١٠ محاولات): " + thrown!!.message,
            thrown!!.message.orEmpty().contains(MAX_SCROLL_ATTEMPTS.toString())
        )
        assertTrue("الهدف الغائب خد $ms مللي — لازم أقل من ٥٠٠٠", ms < 5000)
    }

    /** العدّاد هو اللي بيوقّف الحلقة، مش حظ: سقف ٣ ⇒ الرسالة تقول ٣. */
    @Test fun theCapIsWhatStopsIt() {
        rows(500)
        var msg = ""
        try {
            rule.scrollToAndAssert(rule.onNodeWithTag("canary_list"), hasTestTag("canary_absent"), maxAttempts = 3)
        } catch (e: Throwable) {
            msg = e.message.orEmpty()
        }
        assertTrue("السقف ٣ مش ظاهر في الرسالة: $msg", msg.contains("3"))
        assertTrue("الرسالة مش بتقول إن الهدف مش موجود: $msg", msg.contains("مش موجود"))
    }

    /** الضابط الموجب: الهدف الموجود فعلًا بيتلاقى — الـhelper بيسكرّل، مش بيفشل على طول. */
    @Test fun presentTargetIsFound() {
        rows(20)
        rule.scrollToAndAssert(rule.onNodeWithTag("canary_list"), hasTestTag("canary_row_15"))
        rule.onNodeWithTag("canary_row_15").assertExists()
    }

    /** كاناري عكسي: لو الهدف تحت ١٠ شاشات والسقف ١٠، الـhelper لازم يوصله. */
    @Test fun deepTargetWithinTheCapIsReached() {
        rows(60)
        rule.scrollToAndAssert(rule.onNodeWithTag("canary_list"), hasTestTag("canary_row_59"), scrollCapFor(60))
        rule.onNodeWithTag("canary_row_59").assertExists()
    }
}
