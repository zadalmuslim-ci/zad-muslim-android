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

/** تستات دفعة ٦: يكتب → يضغط → يقرا الرقم الظاهر → يقرا المخزن تاني. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class WaveOneRecords5Test {
    @get:Rule val rule = createComposeRule()

    private val ids = listOf("fontarch", "imgindex144", "b3Shared", "meds")

    @Before fun setUp() {
        val ctx = RuntimeEnvironment.getApplication()
        App.forget(); App.boot(ctx)
        for (id in ids) UserData.put(id, "")
    }

    @Test fun fontArchiveTotalsTheSizes() {
        rule.setContent { WaveOneRecords5.render("fontarch") }
        rule.waitForIdle()
        rule.onNodeWithTag("fontarch_input").performTextInput("أميري")
        rule.onNodeWithTag("fontarch_size").performTextInput("120")
        rule.onNodeWithTag("fontarch_add").performClick()
        rule.waitForIdle()
        rule.onNodeWithTag("fontarch_out").assertTextEquals(ar(1) + " خط · " + ar(120) + " كيلوبايت · آخرها أميري")
        assertEquals(120L, RecordsCalc.sum(UserData.rows("fontarch")))
    }

    @Test fun imageIndexCountsAndShowsTheLastImage() {
        rule.setContent { WaveOneRecords5.render("imgindex144") }
        rule.waitForIdle()
        rule.onNodeWithTag("imgindex144_input").performTextInput("atlas_01.png")
        rule.onNodeWithTag("imgindex144_caption").performTextInput("خريطة")
        rule.onNodeWithTag("imgindex144_add").performClick()
        rule.waitForIdle()
        rule.onNodeWithTag("imgindex144_out").assertTextEquals(ar(1) + " صورة · آخرها atlas_01.png")
        assertEquals("خريطة", UserData.rows("imgindex144")[0].text)
    }

    @Test fun sharedDeviceCountsAndShowsTheLastDevice() {
        rule.setContent { WaveOneRecords5.render("b3Shared") }
        rule.waitForIdle()
        rule.onNodeWithTag("b3Shared_input").performTextInput("تابلت البيت")
        rule.onNodeWithTag("b3Shared_note").performTextInput("مع أحمد")
        rule.onNodeWithTag("b3Shared_add").performClick()
        rule.waitForIdle()
        rule.onNodeWithTag("b3Shared_out").assertTextEquals(ar(1) + " جهاز · آخرها تابلت البيت")
        assertEquals(1, UserData.rows("b3Shared").size)
    }

    @Test fun medsCountTheStoredReminders() {
        rule.setContent { WaveOneRecords5.render("meds") }
        rule.waitForIdle()
        rule.onNodeWithTag("meds_name").performTextInput("أسبرين")
        rule.onNodeWithTag("meds_time").performTextInput("8:00")
        rule.onNodeWithTag("meds_add").performClick()
        rule.waitForIdle()
        rule.onNodeWithTag("meds_out").assertTextEquals(ar(1) + " دواء · آخرها أسبرين 8:00")
        assertEquals("أسبرين 8:00", UserData.rows("meds")[0].title)
    }
}
