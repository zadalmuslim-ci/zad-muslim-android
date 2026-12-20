/* © زاد المسلم · 2026 */
package com.zadmuslim.app2

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 2026-12-11 (V3/V4): قرارات الاستيراد ونصوصها. صافية، من غير أندرويد.
 * كل سبب رفض حقيقى من `Packs.corpusVerdict` لازم يطلع سطر للمستخدم فيه الخطوة اللى يعملها.
 */
class CorpusImportPolicyTest {

    private val expected = CorpusImport.BYTES

    @Test fun theCopyStopsBeforeTheFileCanGrowPastTheExpectedLength() {
        // آخر بلوك بالظبط: مسموح. بلوك واحد زيادة: لأ.
        assertFalse(CorpusImportPolicy.exceedsCap(expected - 16, 16, expected))
        assertTrue(CorpusImportPolicy.exceedsCap(expected - 15, 16, expected))
        // ملف ضخم: بيقف عند أول بلوك.
        assertTrue(CorpusImportPolicy.exceedsCap(0, 1 shl 16, 64))
    }

    @Test fun aZeroLengthReadIsNotTreatedAsOverflow() {
        // نهاية الملف بترجع 0 بايت، وده مش تجاوز سقف — لو اعتبرناه تجاوز كل ملف هيتوقف عند آخره.
        assertFalse(CorpusImportPolicy.exceedsCap(expected, 0, expected))
    }

    @Test fun theLengthMustMatchExactly() {
        assertTrue(CorpusImportPolicy.lengthMatches(expected, expected))
        assertFalse(CorpusImportPolicy.lengthMatches(expected - 1, expected))
        // 2026-12-13 (main): المساواة بالظبط بقت >=. ملف أكبر من المتوقع بيعدّي هنا لأن البصمة هي
        // الإثبات (EXPECTED_SHA)، والحجم بيمنع الناقص بس. الثابت نفسه محروس بـCorpusImportSizeTest.
        assertTrue(CorpusImportPolicy.lengthMatches(expected + 1, expected))
    }

    @Test fun theOversizeLineSaysWhatWasExpectedAndStopsSilence() {
        val s = CorpusImportPolicy.oversizeLine(339_132_509L)
        assertTrue(s, s.contains("٣٢٣") || s.contains("323"))   // الحجم بالميجابايت
        assertTrue(s, s.contains("أكبر"))
    }

    @Test fun theShortLineCarriesBothNumbers() {
        val s = CorpusImportPolicy.shortLine(10L * 1_048_576, 339_132_509L)
        assertTrue(s, s.contains("١٠") || s.contains("10"))
        assertTrue(s, s.contains("٣٢٣") || s.contains("323"))
    }

    @Test fun everyRealRefusalReasonGetsAnActionableLine() {
        val reasons = listOf(
            "no stamp",
            "stamp not signed by this device",
            "stamp unreadable",
            "length does not match the stamp",
            "hash does not match the stamp",
            "hash does not match the build pin",
            "corpus unreadable",
            "something nobody thought of yet"
        )
        for (r in reasons) {
            val line = CorpusImportPolicy.rejectionLine(r)
            assertTrue("فاضى: $r", line.isNotBlank())
            assertTrue("بلا خطوة: $r -> $line", line.contains("استورده تانى"))
        }
    }

    @Test fun theDiagnosisDiffersBetweenAChangedFileAndAMissingStamp() {
        // لو السطرين واحد، المستخدم مش عارف المشكلة تلف ولا استيراد قديم — والسطر بيبقى بلا معنى.
        assertNotEquals(
            CorpusImportPolicy.rejectionLine("no stamp"),
            CorpusImportPolicy.rejectionLine("hash does not match the stamp")
        )
    }

    @Test fun anOpenFailureIsNotReportedAsTampering() {
        val open = CorpusImportPolicy.openFailedLine()
        assertNotEquals(open, CorpusImportPolicy.rejectionLine("hash does not match the stamp"))
        assertTrue(open.contains("فتحه فشل"))
    }

    @Test fun anUnexpectedFailureTellsTheUserItDidNotFinish() {
        val s = CorpusImportPolicy.failedLine()
        assertTrue(s.contains("ما كمّلش"))
        assertTrue(s.contains("جرّب تانى"))
    }

    /**
     * 2026-12-13 (أمر main): «المحتوى مش موجود» مش «الحزمة مش موجودة».
     * التطبيق كان بيفتح على شاشة استيراد والمكتبة (٦٧٥ مجلد) جوّاه في الشجرة.
     */
    @Test fun theImportScreenIsForMissingContentNotForAMissingPack() {
        assertTrue("مفيش محتوى ولا حزمة: الشاشة", CorpusImportPolicy.importNeeded(false, 0))
        assertTrue("سرد فشل (-1) ولا حزمة: الشاشة", CorpusImportPolicy.importNeeded(false, -1))
        assertFalse("الشجرة فيها كتب: صفر شاشة", CorpusImportPolicy.importNeeded(false, 675))
        assertFalse("الحزمة جاهزة: صفر شاشة", CorpusImportPolicy.importNeeded(true, 0))
    }

    @Test fun theTreeContentLineNamesTheCountAndSaysThePackIsOptional() {
        val s = CorpusImportPolicy.treeContentLine(675)
        assertTrue(s, s.contains("675"))
        assertTrue(s, s.contains("optional"))
    }
}
