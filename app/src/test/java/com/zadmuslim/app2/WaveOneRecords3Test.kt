/* © زاد المسلم · 2026 */
package com.zadmuslim.app2

import androidx.compose.ui.test.assertTextEquals
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextInput
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import java.time.LocalDate

/**
 * تستات دفعة ٤ من الموجة الأولى — نفس المسار: **يكتب → يضغط → يقرا الرقم الظاهر → يقرا المخزن تاني**.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class WaveOneRecords3Test {
    @get:Rule val rule = createComposeRule()

    private val ids = listOf("b20Ibadah", "iweek", "lifeChart", "spiritDash", "plans", "b3Teacher", "b3Cert", "duanames")

    @Before fun setUp() {
        val ctx = RuntimeEnvironment.getApplication()
        App.forget(); App.boot(ctx)
        for (id in ids) UserData.put(id, "")
    }

    @Test fun ibadahCountsTodayAndTheTotal() {
        rule.setContent { WaveOneRecords3.render("b20Ibadah") }
        rule.waitForIdle()
        rule.onNodeWithTag("b20Ibadah_input").performTextInput("وتر")
        rule.onNodeWithTag("b20Ibadah_add").performClick()
        rule.waitForIdle()
        rule.onNodeWithTag("b20Ibadah_out").assertTextEquals("النهاردة " + ar(1) + " · إجمالي " + ar(1))
        assertEquals(LocalDate.now().toEpochDay(), UserData.rows("b20Ibadah")[0].day)
    }

    @Test fun iweekCountsTheLastSevenDays() {
        rule.setContent { WaveOneRecords3.render("iweek") }
        rule.waitForIdle()
        rule.onNodeWithTag("iweek_input").performTextInput("صدقة")
        rule.onNodeWithTag("iweek_add").performClick()
        rule.waitForIdle()
        rule.onNodeWithTag("iweek_out").assertTextEquals("آخر ٧ أيام " + ar(1) + " · النهاردة " + ar(1))
        assertEquals(1, UserData.rows("iweek").size)
    }

    @Test fun lifeChartShowsTheLastScoreAndTheAverage() {
        rule.setContent { WaveOneRecords3.render("lifeChart") }
        rule.waitForIdle()
        rule.onNodeWithTag("lifeChart_score").performTextInput("8")
        rule.onNodeWithTag("lifeChart_add").performClick()
        rule.waitForIdle()
        rule.onNodeWithTag("lifeChart_out")
            .assertTextEquals("آخر درجة " + ar(8) + " · المتوسط " + ar(8) + " · " + ar(1) + " يوم")
        assertEquals("8", UserData.rows("lifeChart")[0].text)
    }

    @Test fun spiritDashCountsScoresAndAverages() {
        rule.setContent { WaveOneRecords3.render("spiritDash") }
        rule.waitForIdle()
        rule.onNodeWithTag("spiritDash_score").performTextInput("70")
        rule.onNodeWithTag("spiritDash_add").performClick()
        rule.waitForIdle()
        rule.onNodeWithTag("spiritDash_out").assertTextEquals(ar(1) + " درجة · المتوسط " + ar(70))
        assertEquals(70L, RecordsCalc.sum(UserData.rows("spiritDash")))
    }

    @Test fun plansTotalTheStepsOfTheStoredPlans() {
        rule.setContent { WaveOneRecords3.render("plans") }
        rule.waitForIdle()
        rule.onNodeWithTag("plans_input").performTextInput("ختمة")
        rule.onNodeWithTag("plans_steps").performTextInput("30")
        rule.onNodeWithTag("plans_add").performClick()
        rule.waitForIdle()
        rule.onNodeWithTag("plans_out").assertTextEquals(ar(1) + " خطة · " + ar(30) + " خطوة")
        assertEquals("30", UserData.rows("plans")[0].text)
    }

    @Test fun teacherAveragesTheStoredGrades() {
        rule.setContent { WaveOneRecords3.render("b3Teacher") }
        rule.waitForIdle()
        rule.onNodeWithTag("b3Teacher_student").performTextInput("أحمد")
        rule.onNodeWithTag("b3Teacher_grade").performTextInput("90")
        rule.onNodeWithTag("b3Teacher_add").performClick()
        rule.waitForIdle()
        rule.onNodeWithTag("b3Teacher_out").assertTextEquals(ar(1) + " تسجيل · المتوسط " + ar(90))
        assertEquals("أحمد", UserData.rows("b3Teacher")[0].title)
    }

    @Test fun certShowsTheCountAndTheLastCardText() {
        rule.setContent { WaveOneRecords3.render("b3Cert") }
        rule.waitForIdle()
        rule.onNodeWithTag("b3Cert_to").performTextInput("أمي")
        rule.onNodeWithTag("b3Cert_body").performTextInput("شكرًا")
        rule.onNodeWithTag("b3Cert_add").performClick()
        rule.waitForIdle()
        rule.onNodeWithTag("b3Cert_out").assertTextEquals(ar(1) + " بطاقة")
        rule.onNodeWithTag("b3Cert_card").assertTextEquals("إلى أمي: شكرًا")
        assertEquals("شكرًا", UserData.rows("b3Cert")[0].text)
    }

    @Test fun duaNamesCountAndShowTheLast() {
        rule.setContent { WaveOneRecords3.render("duanames") }
        rule.waitForIdle()
        rule.onNodeWithTag("duanames_input").performTextInput("عمي حسن")
        rule.onNodeWithTag("duanames_add").performClick()
        rule.waitForIdle()
        rule.onNodeWithTag("duanames_out").assertTextEquals(ar(1) + " اسم · آخرهم عمي حسن")
        assertEquals(1, UserData.rows("duanames").size)
    }
}
