/* © زاد المسلم · 2026 */
package com.zadmuslim.app2

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/** OCR: مسار الموديل في الحزمة، وتنظيف النتيجة بلا تغيير حروف. */
class OcrTest {

    @Test fun theModelLivesInTheContentPackNotTheApk() {
        // الموديل الدقيق في حزمة المحتوى (قرار main 2026-12-21) — النسخة الصغيرة ما بتكبرش ٢٠ ميجا.
        assertEquals("ocr/ara.traineddata", Ocr.MODEL_IN_PACK)
        assertEquals("ara", Ocr.LANG)
        assertTrue(Ocr.MODEL_BYTES > 12_000_000L)
        // مسار TessBaseAPI لازم يكون <data>/tessdata/<lang>.traineddata
        val dir = Ocr.dataDir(File("/tmp/zad-test"))
        assertEquals("tessdata", Ocr.modelFile(File("/tmp/zad-test")).parentFile?.name)
        assertEquals(dir, Ocr.modelFile(File("/tmp/zad-test")).parentFile?.parentFile)
    }

    @Test fun tidyRemovesBlankLinesAndEdgeSpacesButKeepsLetters() {
        val raw = "  عن عمر  \n\n  قال رسول الله ﷺ  \n"
        assertEquals("عن عمر\nقال رسول الله ﷺ", Ocr.tidy(raw))
        // مفيش تغيير في الحروف نفسها — لا تصحيح ولا استبدال.
        assertTrue(Ocr.tidy(raw).contains("رسول الله"))
    }

    @Test fun aResultWithAlmostNoLettersIsNotUsable() {
        assertFalse(Ocr.usable(""))
        assertFalse(Ocr.usable(" .. "))
        assertTrue(Ocr.usable("عن عمر"))
    }
}
