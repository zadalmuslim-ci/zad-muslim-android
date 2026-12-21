/* © زاد المسلم · 2026 */
package com.zadmuslim.app2

import androidx.compose.ui.test.assertDoesNotExist
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.assertTextEquals
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextInput
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

/**
 * 2026-12-21 (طلب main): «المنطق صح» ≠ «الشاشة بتعرضه». التست ده بيضغط على الشاشة الحقيقية:
 * صف مخزّن ⇒ الشاشة بترسمه · وضغطة «أضف» ⇒ بتتكتب في المخزن فعلًا (والقراءة من المخزن بعدها).
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class NewToolsUiTest {
    @get:Rule val rule = createComposeRule()

    @Before fun setUp() {
        val ctx = RuntimeEnvironment.getApplication()
        App.forget(); App.boot(ctx)
        UserData.put(BudgetBook.KEY, "")
        UserData.put(SchoolTable.KEY, "")
    }

    @Test fun budgetDrawsAStoredRowAndAddsThroughTheScreen() {
        // صف مخزّن قبل فتح الشاشة — لازم يترسم بالاسم والمبلغ.
        UserData.add(BudgetBook.KEY, UDRow("عيش", BudgetBook.encode("عيش", 1_500L, false), 1L))
        rule.setContent { BudgetBookScreen() }
        rule.waitForIdle()
        rule.onNodeWithText("عيش").assertExists()
        rule.onNodeWithText("−" + ar("15.00")).assertExists()
        rule.onNodeWithTag("budget_totals").assertTextEquals(
            "الداخل: " + ar("0.00") + " · الخارج: " + ar("15.00") + " · الباقي: " + ar("-15.00"))
        // ضغطة «أضف» من الشاشة ⇒ كتابة في المخزن.
        rule.onNodeWithTag("budget_label").performTextInput("راتب")
        rule.onNodeWithTag("budget_amount").performTextInput("1200")
        rule.onNodeWithTag("budget_in").performClick()
        rule.onNodeWithTag("budget_add").performClick()
        rule.waitForIdle()
        val rows = UserData.rows(BudgetBook.KEY)
        assertEquals(2, rows.size)
        assertEquals("راتب", rows[1].title)
        val move = BudgetBook.decode(rows[1])
        assertTrue(move != null && move.income && move.cents == 120_000L)
        rule.onNodeWithTag("budget_totals").assertTextEquals(
            "الداخل: " + ar("1200.00") + " · الخارج: " + ar("15.00") + " · الباقي: " + ar("1185.00"))
    }

    @Test fun schoolDrawsStoredPeriodsAndAddsTheNextOne() {
        UserData.add(SchoolTable.KEY, UDRow("السبت", SchoolTable.encode(0, 1, "رياضيات"), 1L))
        rule.setContent { SchoolTableScreen() }
        rule.waitForIdle()
        rule.onNodeWithText("رياضيات").assertExists()
        rule.onNodeWithText("الحصة " + ar(1)).assertExists()
        rule.onNodeWithTag("school_next").assertTextEquals("اليوم: السبت · الحصة الجاية: " + ar(2))
        rule.onNodeWithTag("school_subject").performTextInput("عربي")
        rule.onNodeWithTag("school_add").performClick()
        rule.waitForIdle()
        val rows = UserData.rows(SchoolTable.KEY)
        assertEquals(2, rows.size)
        assertEquals("عربي", SchoolTable.decode(rows[1])?.third)
        assertEquals(2, SchoolTable.decode(rows[1])?.second)
    }

    @Test fun schoolDisablesAddAndWritesTheReasonUnderTheButton() {
        rule.setContent { SchoolTableScreen() }
        rule.waitForIdle()
        // المادة فاضية: الزرار مقفول والسبب مكتوب — مش ضغطة بتضيع.
        rule.onNodeWithTag("school_add").assertIsNotEnabled()
        rule.onNodeWithTag("school_block_reason").assertTextEquals("اكتب اسم المادة الأول")
        rule.onNodeWithTag("school_subject").performTextInput("عربي")
        rule.waitForIdle()
        rule.onNodeWithTag("school_add").assertIsEnabled()
        rule.onNodeWithTag("school_block_reason").assertDoesNotExist()
    }

    @Test fun schoolRefusesAThirteenthPeriodWithItsReason() {
        for (k in 1..SchoolTable.MAX) {
            UserData.add(SchoolTable.KEY, UDRow("السبت", SchoolTable.encode(0, k, "مادة " + k), 1L))
        }
        rule.setContent { SchoolTableScreen() }
        rule.waitForIdle()
        rule.onNodeWithTag("school_subject").performTextInput("عربي")
        rule.waitForIdle()
        rule.onNodeWithTag("school_add").assertIsNotEnabled()
        rule.onNodeWithTag("school_block_reason")
            .assertTextEquals("اليوم كمل " + ar(SchoolTable.MAX.toString()) + " حصة")
        assertEquals(SchoolTable.MAX, UserData.rows(SchoolTable.KEY).size)
    }

    @Test fun schoolDeleteRemovesOnlyThatPeriodFromTheStore() {
        UserData.add(SchoolTable.KEY, UDRow("السبت", SchoolTable.encode(0, 1, "رياضيات"), 1L))
        UserData.add(SchoolTable.KEY, UDRow("السبت", SchoolTable.encode(0, 2, "عربي"), 1L))
        rule.setContent { SchoolTableScreen() }
        rule.waitForIdle()
        rule.onNodeWithTag("school_del_0").performClick()
        rule.waitForIdle()
        val rows = UserData.rows(SchoolTable.KEY)
        assertEquals(1, rows.size)
        assertEquals("عربي", SchoolTable.decode(rows[0])?.third)
    }

    @Test fun stopwatchButtonStartsAndStopsAndTheClockShowsTheFormattedElapsed() {
        rule.setContent { StopwatchScreen() }
        rule.waitForIdle()
        rule.onNodeWithTag("stopwatch_clock").assertTextEquals(ar("00:00.000"))
        rule.onNodeWithText("بدء").assertExists()
        rule.onNodeWithTag("stopwatch_toggle").performClick()
        rule.waitForIdle()
        // الزرار بيتحول لإيقاف = الحالة اتغيّرت فعلًا (والرقم بقى محسوب من الطابع الزمني).
        rule.onNodeWithText("إيقاف").assertExists()
        rule.onNodeWithTag("stopwatch_toggle").performClick()
        rule.waitForIdle()
        rule.onNodeWithText("بدء").assertExists()
    }
}
