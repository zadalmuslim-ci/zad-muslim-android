/* © زاد المسلم · 2026 */
package com.zadmuslim.app2

import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.unit.height
import androidx.compose.ui.test.hasScrollAction
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.unit.dp
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import zadcore.Hifz

/**
 * زرّا «حفظت / نسيت» في كارت الحفظ بالتباعد — **دوس وتحقق**، مش وجود السطر.
 *
 * ليه: البوابة G87 بتقيس إن التوكن بعد الـclickable، لكنها مش بتدوس الزر. وزر بلا تاج أو
 * مساحة لمس أصغر من التوكن = «حد اللمس ٤٨dp» رقم في بوابة مش سلوك مستخدم. التست ده:
 *  (١) بيدوس «حفظت» ويتأكد إن العنصر خرج من المستحق،
 *  (٢) بيدوس «نسيت» على العنصر التاني ويتأكد إنه خرج برضه،
 *  (٣) بيقيس ارتفاع الزر الفعلي على الشاشة (bounds) ويقارنه بتوكن اللمس — القياس من الرسم،
 *      مش من وجود `heightIn` في المصدر.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class HifzSrsTapTest {
    companion object { @org.junit.BeforeClass @JvmStatic fun noBackground() { Startup.auto = false } }
    @get:Rule val rule = createAndroidComposeRule<MainActivity>()

    @org.junit.Before fun ready() {
        rule.waitUntil(UiWait.CAP_MS) { Data.ready.value || Data.loadFailed.value }
        CorpusImport.skipped = true
    }

    @Test fun saveAndForgetAreTappableAndMeetTheTouchTarget() {
        HifzStore.forget()
        val today = HifzStore.today()
        println("SCREEN_COVERED hifz_savedeck func")
        HifzStore.saveDeck(
            listOf(
                Hifz.newItem(Hifz.Kind.SURAH, "سورة الملك", "", today),
                Hifz.newItem(Hifz.Kind.SURAH, "سورة النبأ", "", today),
            )
        )
        rule.scrollToAndAssert(hasTestTag("home_wird"), scrollCapFor(Registry.all().size))
        rule.onNodeWithTag("home_wird").performClick()
        rule.onNodeWithTag("wird_list").assertExists()

        val done = rule.onNodeWithTag("hifz_srs_done_0")
        done.assertExists()
        val h = done.getUnclippedBoundsInRoot().height
        assertTrue(
            "حد اللمس المقيس $h أقل من توكن " + DesignTokens.TOUCH_TARGET_DP + "dp",
            h >= DesignTokens.TOUCH_TARGET_DP.dp,
        )
        println("HIFZ_SRS_TOUCH=" + h)

        // «حفظت» ⇒ العنصر يتحرك لبكرة ويخرج من المستحق
        done.performClick()
        rule.waitForIdle()
        assertEquals("الملك لسه في المستحق", 0, rule.onAllNodesWithText("سورة الملك").fetchSemanticsNodes().size)
        rule.onAllNodesWithText("سورة النبأ")[0].assertExists()

        // «نسيت» على العنصر التاني ⇒ يخرج برضه
        rule.onNodeWithTag("hifz_srs_forgot_0").assertExists().performClick()
        rule.waitForIdle()
        assertEquals("النبأ لسه في المستحق", 0, rule.onAllNodesWithText("سورة النبأ").fetchSemanticsNodes().size)
        assertEquals("صفوف فاضلة", 0, rule.onAllNodesWithTag("hifz_srs_forgot_0").fetchSemanticsNodes().size)
    }
}
