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
 * تستات دفعة ٣ من الموجة الأولى — نفس مسار دفعة ٢ بالحرف:
 * **يكتب → يضغط → يقرا الرقم الظاهر → يقرا المخزن من جديد** ويتأكد إن الرقم هو اللي اتحفظ.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class WaveOneRecords2Test {
    @get:Rule val rule = createComposeRule()

    private val ids = listOf(
        "program", "health", "timetrack", "salahLog", "sadaqa", "myGloss", "noteTags", "b3Dead",
        "marks", "highs", "ahMarks",
    )

    @Before fun setUp() {
        val ctx = RuntimeEnvironment.getApplication()
        App.forget(); App.boot(ctx)
        for (id in ids) UserData.put(id, "")
    }

    @Test fun programCountsTodaysDoneItems() {
        rule.setContent { WaveOneRecords2.render("program") }
        rule.waitForIdle()
        rule.onNodeWithTag("program_input").performTextInput("قراءة ورد")
        rule.onNodeWithTag("program_add").performClick()
        rule.waitForIdle()
        rule.onNodeWithTag("program_out").assertTextEquals("النهاردة " + ar(0) + " من " + ar(1))
        rule.onNodeWithTag("program_toggle_0").performClick()
        rule.waitForIdle()
        rule.onNodeWithTag("program_out").assertTextEquals("النهاردة " + ar(1) + " من " + ar(1))
        assertEquals("1", UserData.rows("program")[0].text)
    }

    @Test fun healthShowsTheLastValueAndTheDifference() {
        rule.setContent { WaveOneRecords2.render("health") }
        rule.waitForIdle()
        rule.onNodeWithTag("health_metric").performTextInput("وزن")
        rule.onNodeWithTag("health_value").performTextInput("80")
        rule.onNodeWithTag("health_add").performClick()
        rule.waitForIdle()
        rule.onNodeWithTag("health_out").assertTextEquals("وزن: " + ar(80) + " · " + ar(1) + " قياس")
        rule.onNodeWithTag("health_metric").performTextInput("وزن")
        rule.onNodeWithTag("health_value").performTextInput("78")
        rule.onNodeWithTag("health_add").performClick()
        rule.waitForIdle()
        rule.onNodeWithTag("health_out").assertTextEquals("وزن: " + ar(78) + " · الفرق -" + ar(2) + " · " + ar(2) + " قياس")
        assertEquals(2, UserData.rows("health").size)
    }

    @Test fun timetrackTotalsTodaysMinutesAndTheTopProject() {
        rule.setContent { WaveOneRecords2.render("timetrack") }
        rule.waitForIdle()
        rule.onNodeWithTag("timetrack_project").performTextInput("زاد")
        rule.onNodeWithTag("timetrack_minutes").performTextInput("45")
        rule.onNodeWithTag("timetrack_add").performClick()
        rule.waitForIdle()
        rule.onNodeWithTag("timetrack_out")
            .assertTextEquals("النهاردة " + ar(45) + " دقيقة · " + ar(1) + " جلسة · أكتر مشروع: زاد")
        assertEquals(45L, RecordsCalc.sumOn(UserData.rows("timetrack"), LocalDate.now().toEpochDay()))
    }

    @Test fun salahLogCountsTodayOutOfFiveAndTheStreak() {
        rule.setContent { WaveOneRecords2.render("salahLog") }
        rule.waitForIdle()
        rule.onNodeWithTag("salahLog_input").performTextInput("الفجر")
        rule.onNodeWithTag("salahLog_add").performClick()
        rule.waitForIdle()
        rule.onNodeWithTag("salahLog_out").assertTextEquals("النهاردة " + ar(1) + " من " + ar(5) + " · سلسلة " + ar(1) + " يوم")
        assertEquals(LocalDate.now().toEpochDay(), UserData.rows("salahLog")[0].day)
    }

    /**
     * `sadaqa` مش شاشة تانية: بيفتح نفس شاشة `b20Sadaqa` (ميزة واحدة، قالب مخصص واحد، مخزن واحد).
     * التست بيثبت الاتنين: الرقم الظاهر جاي من المخزن، ومفيش مخزن تاني اتكتب فيه.
     */
    @Test fun sadaqaOpensTheOneCardScreenAndWritesOneStore() {
        rule.setContent { WaveOneRecords2.render("sadaqa") }
        rule.waitForIdle()
        rule.onNodeWithTag("sadaqa_amount").performTextInput("200")
        rule.onNodeWithTag("sadaqa_add").performClick()
        rule.waitForIdle()
        rule.onNodeWithTag("sadaqa_total").assertTextEquals(ar(200) + " · " + ar(1) + " مرة")
        assertEquals(1, UserData.rows("b20Sadaqa").size)
        assertEquals("مفيش مخزن تاني للصدقة", 0, UserData.rows("sadaqa").size)
    }

    @Test fun myGlossCountsWordsAndFiltersToTheQuery() {
        rule.setContent { WaveOneRecords2.render("myGloss") }
        rule.waitForIdle()
        rule.onNodeWithTag("myGloss_word").performTextInput("خشوع")
        rule.onNodeWithTag("myGloss_meaning").performTextInput("حضور القلب")
        rule.onNodeWithTag("myGloss_add").performClick()
        rule.waitForIdle()
        rule.onNodeWithTag("myGloss_out").assertTextEquals(ar(1) + " كلمة · ظاهر " + ar(1))
        rule.onNodeWithTag("myGloss_query").performTextInput("سكينة")
        rule.waitForIdle()
        rule.onNodeWithTag("myGloss_out").assertTextEquals(ar(1) + " كلمة · ظاهر " + ar(0))
        assertEquals("حضور القلب", UserData.rows("myGloss")[0].text)
    }

    @Test fun noteTagsCountsTheChosenTagFromTheStore() {
        rule.setContent { WaveOneRecords2.render("noteTags") }
        rule.waitForIdle()
        rule.onNodeWithTag("noteTags_input").performTextInput("اتصل بأحمد")
        rule.onNodeWithTag("noteTags_tag").performTextInput("عمل")
        rule.onNodeWithTag("noteTags_add").performClick()
        rule.waitForIdle()
        rule.onNodeWithTag("noteTags_out")
            .assertTextEquals(ar(1) + " ملاحظة · وسم «الكل»: " + ar(1) + " · وسوم " + ar(1))
        rule.onNodeWithTag("noteTags_pick").performTextInput("عمل")
        rule.waitForIdle()
        rule.onNodeWithTag("noteTags_out")
            .assertTextEquals(ar(1) + " ملاحظة · وسم «عمل»: " + ar(1) + " · وسوم " + ar(1))
        assertEquals("عمل", UserData.rows("noteTags")[0].text)
    }

    @Test fun deadLogSaysHowLongSinceTheLatestDate() {
        val d = LocalDate.now().minusDays(3)
        rule.setContent { WaveOneRecords2.render("b3Dead") }
        rule.waitForIdle()
        rule.onNodeWithTag("b3Dead_name").performTextInput("عمي حسن")
        rule.onNodeWithTag("b3Dead_date").performTextInput(d.toString())
        rule.onNodeWithTag("b3Dead_add").performClick()
        rule.waitForIdle()
        rule.onNodeWithTag("b3Dead_out")
            .assertTextEquals(ar(1) + " اسم · آخرهم عمي حسن · فات " + ar(3) + " يوم")
        assertEquals(d.toString(), UserData.rows("b3Dead")[0].text)
    }

    /**
     * الدمج: التلات معرّفات بيفتحوا قالب واحد. اللي كان متسجّل تحت `highs` بيفضل ظاهر، والجديد
     * بيتكتب تحت `marks` بس — والرقم الظاهر هو اتحاد التلاتة.
     */
    @Test fun marksMergesTheThreeStoresAndWritesOne() {
        UserData.put("highs", UDRow("البقرة:٢٥٥", "", 5L).encode())
        rule.setContent { WaveOneRecords2.render("highs") }
        rule.waitForIdle()
        rule.onNodeWithTag("marks_out").assertTextEquals(ar(1) + " آية مظلَّلة · آخرها البقرة:٢٥٥")
        rule.onNodeWithTag("marks_input").performTextInput("يس:٨٢")
        rule.onNodeWithTag("marks_add").performClick()
        rule.waitForIdle()
        rule.onNodeWithTag("marks_out").assertTextEquals(ar(2) + " آية مظلَّلة · آخرها يس:٨٢")
        assertEquals("القديم فضل في مكانه", 1, UserData.rows("highs").size)
        assertEquals("الجديد اتكتب في القالب", 1, UserData.rows("marks").size)
        assertEquals("ahMarks ما اتلمسش", 0, UserData.rows("ahMarks").size)
    }

    /** `tracker` مدموج في `salahLog`: نفس القالب، والقايمة بتقرا اتحاد المخزنين. */
    @Test fun trackerIsMergedIntoTheSalahLogTemplate() {
        UserData.put("tracker", UDRow("الفجر", "1", 5L).encode())
        rule.setContent { WaveOneRecords2.render("tracker") }
        rule.waitForIdle()
        rule.onNodeWithTag("salahLog_out").assertTextEquals("النهاردة " + ar(0) + " من " + ar(5) + " · سلسلة " + ar(0) + " يوم")
        rule.onNodeWithTag("salahLog_input").performTextInput("الظهر")
        rule.onNodeWithTag("salahLog_add").performClick()
        rule.waitForIdle()
        rule.onNodeWithTag("salahLog_out").assertTextEquals("النهاردة " + ar(1) + " من " + ar(5) + " · سلسلة " + ar(1) + " يوم")
        assertEquals("القديم فضل في مكانه", 1, UserData.rows("tracker").size)
        assertEquals("الجديد اتكتب في القالب", 1, UserData.rows("salahLog").size)
    }
}
