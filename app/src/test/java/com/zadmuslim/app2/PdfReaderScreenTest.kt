/* © زاد المسلم · 2026 */
package com.zadmuslim.app2

import androidx.compose.ui.test.assertTextEquals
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
 * «قارئ PDF»: الشاشة بتفتح وبتقول إيه، ورقم الصفحة بيتحسب صح.
 *
 * اللي **مش** مقيس هنا: رسم صفحة عربية حقيقية. `PdfRenderer` مش بيتنفّذ في JVM، والصورة
 * محتاجة جهاز — التست بيسيب الحالة من غير `Bitmap` ويتأكد إن الشاشة بتقول السبب بدل ما تفرغ.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [33])
class PdfReaderScreenTest {
    @get:Rule val rule = createComposeRule()

    @Test fun pageNumberStartsAtOneAndUsesArabicDigits() {
        assertEquals("صفحة ١ من ١٢", pdfPageLabel(0, 12))
        assertEquals("صفحة ١٢ من ١٢", pdfPageLabel(11, 12))
    }

    @Test fun pageNumberIsClampedInsideTheDocument() {
        assertEquals(0, pdfClampPage(-5, 3))
        assertEquals(2, pdfClampPage(9, 3))
        assertEquals(0, pdfClampPage(4, 0))
        assertEquals("صفحة ١ من ٣", pdfPageLabel(-9, 3))
    }

    @Test fun withoutAFileTheScreenSaysWhatToDo() {
        rule.setContent { PdfReaderBody(PdfUiState(), onPick = {}, onPrev = {}, onNext = {}) }
        rule.waitForIdle()
        rule.onNodeWithTag("pdf_title").assertTextEquals(PDF_TITLE)
        rule.onNodeWithTag("pdf_empty").assertTextEquals(PDF_NO_FILE)
        rule.onNodeWithTag("pdf_pick").assertExists()
        assertTrue(
            "مفيش صفحة تتعرض قبل ما يفتح ملف",
            rule.onAllNodesWithTag("pdf_page").fetchSemanticsNodes().isEmpty(),
        )
    }

    @Test fun withADocumentThePageLabelIsDrawnAndTheEmptyStateIsGone() {
        val s = PdfUiState(page = 2, total = 12, bitmap = null)
        rule.setContent { PdfReaderBody(s, onPick = {}, onPrev = {}, onNext = {}) }
        rule.waitForIdle()
        rule.onNodeWithTag("pdf_page").assertTextEquals("صفحة ٣ من ١٢")
        // بلا Bitmap الشاشة بتقول إن الرسم فشل — مش بتفرغ ومتقولش حاجة.
        rule.onNodeWithTag("pdf_render_failed").assertTextEquals(PDF_RENDER_FAILED)
        assertTrue(
            "حالة الملف مفتوح مفيهاش «اختار ملف»",
            rule.onAllNodesWithTag("pdf_empty").fetchSemanticsNodes().isEmpty(),
        )
    }
}
