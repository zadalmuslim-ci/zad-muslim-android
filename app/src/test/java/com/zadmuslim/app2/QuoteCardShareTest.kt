/* © زاد المسلم · 2026 */
package com.zadmuslim.app2

import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithTag
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * «بطاقة الاقتباس كصورة»: القرار بيتقاس هنا، والالتقاط نفسه على جهاز.
 *
 * **مقيس في JVM:** الزرار موجود ومربوط · الالتقاط الفاشل بيروح للنص البديل (مش استثناء ومش سكوت) ·
 * نص البديل فيه الاقتباس والمصدر.
 * **غير مقيس:** إن الصورة بتطابق البطاقة بالبكسل — `toImageBitmap` محتاج رسم حقيقي.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [33])
class QuoteCardShareTest {
    @get:Rule val rule = createComposeRule()

    @Test fun aFailedCaptureFallsBackToTextInsteadOfSilence() {
        assertEquals(QuoteShareOutcome.TEXT_FALLBACK, quoteShareOutcome(null))
        assertEquals(QuoteShareOutcome.IMAGE, quoteShareOutcome("أي صورة"))
    }

    @Test fun theFallbackTextCarriesTheQuoteAndItsSource() {
        val t = quoteShareText("العلم نور", "الزهراء")
        assertTrue("الاقتباس مش في نص البديل", t.contains("العلم"))
        assertTrue("المصدر مش في نص البديل", t.contains("الزهراء"))
    }

    @Test fun theShareButtonIsDrawnAndNoFailureShowsBeforePressing() {
        rule.setContent {
            QuoteCardView(quote = "العلم نور", source = "الزهراء", onShareImage = {}, onShareText = {})
        }
        rule.waitForIdle()
        rule.onNodeWithTag("quote_card").assertExists()
        rule.onNodeWithTag("quote_share_image").assertExists()
        assertTrue(
            "رسالة الفشل مش المفروض تبان قبل أي ضغطة",
            rule.onAllNodesWithTag("quote_share_failed").fetchSemanticsNodes().isEmpty(),
        )
    }
}
