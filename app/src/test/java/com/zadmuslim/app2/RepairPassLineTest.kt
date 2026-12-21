/* © زاد المسلم · 2026 */
package com.zadmuslim.app2

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * نص تقرير الإصلاح المعزز: لازم يقول **إيه اللي اتصلح بالاسم**، أو إن كل الملفات سليمة، وحالة الإيقاف
 * تكون مكتوبة صريح.
 *
 * **قاعدة (أمر المالك 2026-12-12):** مفيش رقم ثابت في التست. العدّادات بتتقارن بـ[RepairPass.onDiskCount]
 * و[RepairPass.inPlaceCount] اللي بيتحسبوا من [Integrity.FILES] وقت التشغيل — تست بيقول «قياس» وهو
 * بيكرّر رقم مكتوب بالإيد أسوأ من مفيش تست.
 */
class RepairPassLineTest {

    private fun report(
        requested: Int = 150,
        done: Int = 150,
        repaired: List<String> = emptyList(),
        unfixable: List<String> = emptyList(),
    ) = RepairPass.Report(requested, done, 0, 0, 5, repaired, unfixable, "measured")

    @Test fun theCountsComeFromThePinsNotFromAConstant() {
        val onDisk = RepairPass.onDiskCount
        val inPlace = RepairPass.inPlaceCount
        assertTrue("مفيش ملفات بتتفحص — الخريطة فاضية؟", onDisk > 0)
        assertEquals(
            "المفحوص + الحزم لازم يساوي المشحون كله",
            Integrity.FILES.size - Integrity.EXPECTED_MISSING.count { it in Integrity.FILES } -
                Integrity.NOT_IN_APK.count { it in Integrity.FILES },
            onDisk + inPlace,
        )
        val full = report().full()
        if (inPlace > 0) {
            assertTrue("عدد الحزم لازم يبان في التقرير ($inPlace): $full", full.contains(inPlace.toString()))
            assertTrue("لازم يتقال إنها بتتحقق في مكانها: $full", full.contains("في مكانها"))
        }
    }

    @Test fun aCleanRunSaysEveryFileIsFine() {
        val line = report().line()
        assertTrue("السطر لازم يقول إن كل حاجة سليمة: $line", line.contains("سليمة"))
        assertTrue("عدد الدورات لازم يبان: $line", line.contains("150"))
    }

    @Test fun repairedFilesAreNamedOneByOne() {
        val fixed = listOf("asma.js@1", "cities.js@2", "content1.js@7")
        val line = report(repaired = fixed).line()
        assertTrue("السطر لازم يقول العدد: $line", line.contains(fixed.size.toString()))
        for (n in fixed) assertTrue("اسم الملف مش في السطر: $n ← $line", line.contains(n))
        assertFalse("ممنوع «تم» وحدها", line.trim() == "تم")
    }

    @Test fun filesThatCouldNotBeRepairedAreNamedToo() {
        val line = report(repaired = listOf("a.js@1"), unfixable = listOf("b.js@3")).line()
        assertTrue("الملف اللي اتصلح مش مذكور: $line", line.contains("a.js"))
        assertTrue("الملف اللي فشل مش مذكور: $line", line.contains("b.js"))
        assertTrue("السطر لازم يقول إن فيه فشل: $line", line.contains("تعذّر"))
    }

    /** حالة الإيقاف: تتقال صريح — إيه اللي اتعمل وإيه اللي ما اتلمسش. */
    @Test fun theFinalReportSaysTheCyclesAndWhetherItStopped() {
        val stopped = report(requested = 150, done = 40).full()
        assertTrue("حالة الإيقاف مش مكتوبة صريح: $stopped", stopped.contains("وقف عند دورة"))
        assertTrue("اللي ما اتلمسش مش مذكور: $stopped", stopped.contains("الباقي ماتلمسش"))
        assertTrue("رقم الدورة اللي وقف عندها مش مذكور: $stopped", stopped.contains("40"))
        val done = report(requested = 150, done = 150).full()
        assertTrue("الاكتمال مش مذكور: $done", done.contains("كاملة"))
    }

    /** سطر القياس: `files` من المصدر و`checks` من المحرك — حقلين، ممنوع يتخلطوا في حقل واحد. */
    @Test fun theMeasurementKeepsFilesAndChecksApart() {
        val line = RepairPass.measuredLine(cycles = 1, checks = 42, coveredBytes = 0L, ms = 5L, repaired = 0, failed = 0)
        assertTrue("عدد الملفات مش من المصدر: $line", line.contains("files=" + RepairPass.onDiskCount))
        assertTrue("عدد الفحوص مش مذكور لوحده: $line", line.contains("checks=42"))
        assertFalse("عدد الفحوص اتحسب مكان عدد الملفات: $line", line.contains("files=42"))
    }

    /** الوقت مش قابل للتأكيد في تست: بنقيس إنه بيتطبع بصيغته، مش قيمة معيّنة. */
    @Test fun theTimeIsPrintedAsAMeasurementNotPromised() {
        assertTrue(report().full().contains("مللي"))
    }
}
