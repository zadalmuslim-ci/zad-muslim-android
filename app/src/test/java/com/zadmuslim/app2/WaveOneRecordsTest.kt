/* © زاد المسلم · 2026 */
package com.zadmuslim.app2

import androidx.compose.ui.test.assertTextEquals
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithTag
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
import java.time.LocalDate

/**
 * تستات الموجة الأولى (دفعة ٢) — تمانية قوالب كانت بتخزّن ومحدش بيقرا.
 *
 * كل تست بيمشي المسار الحقيقي: **يكتب → يضغط → يقرا الرقم اللي ظهر على الشاشة → يقرا المخزن
 * من جديد** ويتأكد إن الرقم اللي عرضته الشاشة هو مجموع اللي اتحفظ فعلًا. «الشاشة بتفتح» مش مقياس
 * هنا، ولا «فيه سطر على الشاشة»: الرقم نفسه هو المقياس.
 *
 * إعادة القراءة من `UserData.rows` هي نفس مسار الإقلاع (المخزن ملف مشفّر، مش حالة في الذاكرة).
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [33])
class WaveOneRecordsTest {
    @get:Rule val rule = createComposeRule()

    private val ids = listOf("notes", "journal", "ideas", "contacts", "dates", "debts", "expenses", "goals")

    /** المخزن بيرفض الكتابة قبل التهيئة ويبلعها بصمت — فالتصفير هنا شرط لصدق أي رقم. */
    @Before fun setUp() {
        val ctx = RuntimeEnvironment.getApplication()
        App.forget(); App.boot(ctx)
        for (id in ids) UserData.put(id, "")
    }

    @Test fun notesShowTheStoredCountAndFilterToTheQuery() {
        rule.setContent { WaveOneRecords.render("notes") }
        rule.waitForIdle()
        rule.onNodeWithTag("notes_input").performTextInput("اتصل بأحمد")
        rule.onNodeWithTag("notes_add").performClick()
        rule.onNodeWithTag("notes_input").performTextInput("اشتري خبز")
        rule.onNodeWithTag("notes_add").performClick()
        rule.waitForIdle()
        rule.onNodeWithTag("notes_out").assertTextEquals(ar(2) + " ملاحظة · ظاهر " + ar(2))
        rule.onNodeWithTag("notes_query").performTextInput("أحمد")
        rule.waitForIdle()
        rule.onNodeWithTag("notes_out").assertTextEquals(ar(2) + " ملاحظة · ظاهر " + ar(1))
        val rows = UserData.rows("notes")
        assertEquals(2, rows.size)
        assertEquals("اتصل بأحمد", rows[0].title)
    }

    @Test fun journalCountsTodayAndSaysWhenTheLastEntryWas() {
        rule.setContent { WaveOneRecords.render("journal") }
        rule.waitForIdle()
        rule.onNodeWithTag("journal_input").performTextInput("الحمد لله")
        rule.onNodeWithTag("journal_add").performClick()
        rule.waitForIdle()
        rule.onNodeWithTag("journal_out")
            .assertTextEquals(ar(1) + " كتابة · النهاردة " + ar(1) + " · آخر كتابة النهاردة")
        val rows = UserData.rows("journal")
        assertEquals(1, rows.size)
        assertEquals(LocalDate.now().toEpochDay(), rows[0].day)
    }

    @Test fun ideasCountTheDoneOnesAndTheirPercent() {
        rule.setContent { WaveOneRecords.render("ideas") }
        rule.waitForIdle()
        rule.onNodeWithTag("ideas_input").performTextInput("أفكار للصدقة")
        rule.onNodeWithTag("ideas_add").performClick()
        rule.waitForIdle()
        rule.onNodeWithTag("ideas_out").assertTextEquals(ar(1) + " فكرة · " + ar(0) + " منفذة · " + ar(0) + "٪")
        rule.onNodeWithTag("ideas_toggle_0").performClick()
        rule.waitForIdle()
        rule.onNodeWithTag("ideas_out").assertTextEquals(ar(1) + " فكرة · " + ar(1) + " منفذة · " + ar(100) + "٪")
        assertEquals("1", UserData.rows("ideas")[0].text)
    }

    @Test fun contactsKeepTheNumberAndSearchFindsItByNameOrNumber() {
        rule.setContent { WaveOneRecords.render("contacts") }
        rule.waitForIdle()
        rule.onNodeWithTag("contacts_name").performTextInput("أحمد")
        rule.onNodeWithTag("contacts_number").performTextInput("01000000000")
        rule.onNodeWithTag("contacts_add").performClick()
        rule.waitForIdle()
        rule.onNodeWithTag("contacts_out").assertTextEquals(ar(1) + " اسم · ظاهر " + ar(1))
        assertTrue(
            "الرقم المخزّن لازم يظهر على الصف",
            rule.onAllNodesWithText(ar("01000000000"), substring = true).fetchSemanticsNodes().isNotEmpty(),
        )
        rule.onNodeWithTag("contacts_query").performTextInput("0100")
        rule.waitForIdle()
        rule.onNodeWithTag("contacts_out").assertTextEquals(ar(1) + " اسم · ظاهر " + ar(1))
        assertEquals("01000000000", UserData.rows("contacts")[0].text)
    }

    @Test fun datesShowTheNearestEventAndTheDaysLeft() {
        val target = LocalDate.now().plusDays(5)
        rule.setContent { WaveOneRecords.render("dates") }
        rule.waitForIdle()
        rule.onNodeWithTag("dates_name").performTextInput("عيد")
        rule.onNodeWithTag("dates_date").performTextInput(target.toString())
        rule.onNodeWithTag("dates_add").performClick()
        rule.waitForIdle()
        rule.onNodeWithTag("dates_out").assertTextEquals("عيد · باقي " + ar(5) + " يوم")
        val rows = UserData.rows("dates")
        assertEquals(1, rows.size)
        assertEquals(target.toString(), rows[0].text)
    }

    @Test fun debtsNetTheTwoDirectionsFromTheStoredSigns() {
        rule.setContent { WaveOneRecords.render("debts") }
        rule.waitForIdle()
        rule.onNodeWithTag("debts_person").performTextInput("أحمد")
        rule.onNodeWithTag("debts_amount").performTextInput("100")
        rule.onNodeWithTag("debts_add_mine").performClick()
        rule.waitForIdle()
        rule.onNodeWithTag("debts_person").performTextInput("سامي")
        rule.onNodeWithTag("debts_amount").performTextInput("40")
        rule.onNodeWithTag("debts_add_owed").performClick()
        rule.waitForIdle()
        rule.onNodeWithTag("debts_out")
            .assertTextEquals("ليّ " + ar(100) + " · عليّ " + ar(40) + " · الصافي " + ar(60))
        // 2026-12-14 (مراجعة): التأكيد كان على المجموع (١٠٠) والصفوف ١٠٠ و−٤٠ ⇒ المجموع ٦٠. الغلط كان
        // في التست مش في الشاشة. الاتجاهين بيتأكدوا **بإشارتهم**، لأن ٦٠ ممكن تطلع من (٦٠، ٠) كمان،
        // فالمجموع لوحده مش بيثبت إن الاتجاه اتخزن.
        val rows = UserData.rows("debts")
        assertEquals(2, rows.size)
        assertEquals("ليّ لازم تتخزن بإشارة موجبة", "100", rows[0].text)
        assertEquals("عليّ لازم تتخزن بإشارة سالبة", "-40", rows[1].text)
    }

    @Test fun expensesTotalTodayAndTheLastThirtyDays() {
        rule.setContent { WaveOneRecords.render("expenses") }
        rule.waitForIdle()
        rule.onNodeWithTag("expenses_amount").performTextInput("50")
        rule.onNodeWithTag("expenses_note").performTextInput("مواصلات")
        rule.onNodeWithTag("expenses_add").performClick()
        rule.waitForIdle()
        rule.onNodeWithTag("expenses_amount").performTextInput("25")
        rule.onNodeWithTag("expenses_add").performClick()
        rule.waitForIdle()
        rule.onNodeWithTag("expenses_out")
            .assertTextEquals("النهاردة " + ar(75) + " · آخر ٣٠ يوم " + ar(75) + " · " + ar(2) + " عملية")
        assertEquals(75L, RecordsCalc.sum(UserData.rows("expenses")))
    }

    @Test fun goalsAdvanceStepsAndShowThePercentFromTheStore() {
        rule.setContent { WaveOneRecords.render("goals") }
        rule.waitForIdle()
        rule.onNodeWithTag("goals_input").performTextInput("ختم القرآن")
        rule.onNodeWithTag("goals_target").performTextInput("10")
        rule.onNodeWithTag("goals_add").performClick()
        rule.waitForIdle()
        rule.onNodeWithTag("goals_out").assertTextEquals(ar(0) + " من " + ar(10) + " · " + ar(0) + "٪")
        rule.onNodeWithTag("goals_step_0").performClick()
        rule.onNodeWithTag("goals_step_0").performClick()
        rule.waitForIdle()
        rule.onNodeWithTag("goals_out").assertTextEquals(ar(2) + " من " + ar(10) + " · " + ar(20) + "٪")
        assertEquals("2/10", UserData.rows("goals")[0].text)
    }
}
