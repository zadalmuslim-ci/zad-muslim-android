/* © زاد المسلم · 2026 */
package com.zadmuslim.app2

import android.content.Context
import androidx.compose.ui.test.assertTextEquals
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextInput
import androidx.test.core.app.ApplicationProvider
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.time.LocalDate

/**
 * الموجة الأولى (١٠ → ٥ في الپاتش ده): تعريف «شغّال» بالحرف —
 * **يضغط → يدخل قيمة → يقرأ المخرَج → يعيد التشغيل → يتأكد إن القيمة لسه موجودة.**
 *
 * «إعادة التشغيل» هنا = قراءة المخزن من جديد (نفس مسار الإقلاع: `UserData.rows`)، لأن المخزن ملف
 * مشفّر مش حالة في الذاكرة — فالسطر اللي بيتقرا بعد الپرس هو اللي هيتقرا بعد إعادة الفتح.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [33])
class WaveOneScreensTest {
    @get:Rule val rule = createComposeRule()

    private val app: Context get() = ApplicationProvider.getApplicationContext()

    /**
     * 2026-12-13 (عيب مقيس): التست من غير التهيئة دي كان بيفشل ٥/٥.
     * المخزن بيرفض يشتغل قبل التهيئة **بالقصد**: `Security.kt:665` `if (!ready) return null`،
     * و`writeWait` بتمسك أي استثناء وترجّع false — يعني كتابة بتضيع بصمت وقراءة بترجع فاضي.
     * `App.boot` هو اللي بينادي `KeyHolder.init` و`CryptoStore.init` (PrayerAlarms.kt:492-500).
     * نفس باترن `MyGroupTest:34`.
     *
     * وسطر التصفير مش اختياري: التستات بتفترض مخزن فاضي، والملف بيفضل بين التستات في نفس الـJVM.
     */
    @Before fun setUp() {
        App.forget(); App.boot(app)
        listOf("b20Sadaqa", "b20Countdown", "budget", "b3Prio", "b20Shop").forEach { UserData.put(it, "") }
    }

    @Test fun sadaqaAddsAndTotalsAndSurvivesReread() {
        rule.setContent { WaveOne.render("b20Sadaqa") }
        rule.waitForIdle()
        rule.onNodeWithTag("sadaqa_amount").performTextInput("500")
        rule.onNodeWithTag("sadaqa_note").performTextInput("للمسجد")
        rule.onNodeWithTag("sadaqa_add").performClick()
        rule.waitForIdle()
        rule.onNodeWithTag("sadaqa_total").assertTextEquals(ar(500) + " · " + ar(1) + " مرة")
        // إعادة القراءة من المخزن: نفس اللي بيحصل بعد إعادة فتح التطبيق.
        val rows = UserData.rows("b20Sadaqa")
        assertEquals(1, rows.size)
        assertEquals("500", rows[0].text)
    }

    @Test fun budgetShowsRemainingAndPercent() {
        rule.setContent { WaveOne.render("budget") }
        rule.waitForIdle()
        rule.onNodeWithTag("budget_income").performTextInput("1000")
        rule.onNodeWithTag("budget_spend").performTextInput("250")
        rule.waitForIdle()
        rule.onNodeWithTag("budget_left").assertTextEquals("الباقي " + ar(750) + " · " + ar(75) + "٪")
        assertEquals(1000L, UserData.inputs("budget")["الدخل"])
        assertEquals(250L, UserData.inputs("budget")["المصروف"])
    }

    @Test fun prioritiesProgressMovesWhenToggled() {
        rule.setContent { WaveOne.render("b3Prio") }
        rule.waitForIdle()
        rule.onNodeWithTag("prio_input").performTextInput("صلاة الفجر")
        rule.onNodeWithTag("prio_add").performClick()
        rule.waitForIdle()
        rule.onNodeWithTag("prio_progress").assertTextEquals(ar(0) + " من " + ar(1))
        rule.onNodeWithTag("prio_toggle_0").performClick()
        rule.waitForIdle()
        rule.onNodeWithTag("prio_progress").assertTextEquals(ar(1) + " من " + ar(1))
        assertEquals(1L, UserData.rows("b3Prio")[0].day)
    }

    @Test fun shoppingListCountsWhatIsInIt() {
        rule.setContent { WaveOne.render("b20Shop") }
        rule.waitForIdle()
        rule.onNodeWithTag("shop_input").performTextInput("خبز")
        rule.onNodeWithTag("shop_add").performClick()
        rule.onNodeWithTag("shop_input").performTextInput("لبن")
        rule.onNodeWithTag("shop_add").performClick()
        rule.waitForIdle()
        rule.onNodeWithTag("shop_progress").assertTextEquals(ar(0) + " من " + ar(2))
        assertEquals(2, UserData.rows("b20Shop").size)
    }

    @Test fun countdownShowsTheNearestEventAndItsDays() {
        val target = LocalDate.now().plusDays(10)
        rule.setContent { WaveOne.render("b20Countdown") }
        rule.waitForIdle()
        rule.onNodeWithTag("countdown_name").performTextInput("عيد")
        rule.onNodeWithTag("countdown_date").performTextInput(target.toString())
        rule.onNodeWithTag("countdown_add").performClick()
        rule.waitForIdle()
        assertTrue(
            "المخرَج لازم يذكر المناسبة والباقي عليها",
            rule.onAllNodesWithText("عيد", substring = true).fetchSemanticsNodes().isNotEmpty(),
        )
        assertTrue(
            "الباقي لازم يظهر بالأرقام العربية",
            rule.onAllNodesWithText(ar(10), substring = true).fetchSemanticsNodes().isNotEmpty(),
        )
        assertEquals(1, UserData.rows("b20Countdown").size)
    }
}
