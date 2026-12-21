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

/** تستات دفعة ٥: يكتب → يضغط → يقرا الرقم الظاهر → يقرا المخزن تاني. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class WaveOneRecords4Test {
    @get:Rule val rule = createComposeRule()

    private val ids = listOf("b10vnote", "cards", "hcards", "niyyat", "sharecodes", "tadabburLog")

    @Before fun setUp() {
        val ctx = RuntimeEnvironment.getApplication()
        App.forget(); App.boot(ctx)
        for (id in ids) UserData.put(id, "")
    }

    @Test fun verseNotesCountAndShowTheLastVerse() {
        rule.setContent { WaveOneRecords4.render("b10vnote") }
        rule.waitForIdle()
        rule.onNodeWithTag("b10vnote_ref").performTextInput("البقرة:255")
        rule.onNodeWithTag("b10vnote_note").performTextInput("آية الكرسي")
        rule.onNodeWithTag("b10vnote_add").performClick()
        rule.waitForIdle()
        rule.onNodeWithTag("b10vnote_out").assertTextEquals(ar(1) + " ملاحظة · آخرها البقرة:255")
        assertEquals("آية الكرسي", UserData.rows("b10vnote")[0].text)
    }

    @Test fun shareCardsCountAndShowTheLastCard() {
        rule.setContent { WaveOneRecords4.render("cards") }
        rule.waitForIdle()
        rule.onNodeWithTag("cards_input").performTextInput("سبحان الله وبحمده")
        rule.onNodeWithTag("cards_add").performClick()
        rule.waitForIdle()
        rule.onNodeWithTag("cards_out").assertTextEquals(ar(1) + " بطاقة")
        rule.onNodeWithTag("cards_last").assertTextEquals("سبحان الله وبحمده")
        assertEquals(1, UserData.rows("cards").size)
    }

    @Test fun hifzCardsTotalTheStoredAyahCounts() {
        rule.setContent { WaveOneRecords4.render("hcards") }
        rule.waitForIdle()
        rule.onNodeWithTag("hcards_input").performTextInput("جزء عمّ")
        rule.onNodeWithTag("hcards_ayahs").performTextInput("12")
        rule.onNodeWithTag("hcards_add").performClick()
        rule.waitForIdle()
        rule.onNodeWithTag("hcards_out").assertTextEquals(ar(1) + " بطاقة · " + ar(12) + " آية")
        assertEquals(12L, RecordsCalc.sum(UserData.rows("hcards")))
    }

    @Test fun niyyatTotalTheStoredParts() {
        rule.setContent { WaveOneRecords4.render("niyyat") }
        rule.waitForIdle()
        rule.onNodeWithTag("niyyat_input").performTextInput("ختمة لوالدي")
        rule.onNodeWithTag("niyyat_parts").performTextInput("3")
        rule.onNodeWithTag("niyyat_add").performClick()
        rule.waitForIdle()
        rule.onNodeWithTag("niyyat_out").assertTextEquals(ar(1) + " نية · " + ar(3) + " جزء")
        assertEquals("3", UserData.rows("niyyat")[0].text)
    }

    @Test fun shareCodesCountAndShowTheLastCode() {
        rule.setContent { WaveOneRecords4.render("sharecodes") }
        rule.waitForIdle()
        rule.onNodeWithTag("sharecodes_input").performTextInput("ZAD-4821")
        rule.onNodeWithTag("sharecodes_add").performClick()
        rule.waitForIdle()
        rule.onNodeWithTag("sharecodes_out").assertTextEquals(ar(1) + " رمز · آخرها ZAD-4821")
        assertEquals("ZAD-4821", UserData.rows("sharecodes")[0].title)
    }

    @Test fun tadabburCountsAllAndTodays() {
        rule.setContent { WaveOneRecords4.render("tadabburLog") }
        rule.waitForIdle()
        rule.onNodeWithTag("tadabburLog_ref").performTextInput("يس:82")
        rule.onNodeWithTag("tadabburLog_body").performTextInput("قدرة الله")
        rule.onNodeWithTag("tadabburLog_add").performClick()
        rule.waitForIdle()
        rule.onNodeWithTag("tadabburLog_out").assertTextEquals(ar(1) + " تدبّر · النهاردة " + ar(1))
        assertEquals(1, UserData.rows("tadabburLog").size)
    }
}
