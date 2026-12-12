/* © زاد المسلم · 2026 */
package com.zadmuslim.app2

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * سطر زرار «إصلاح»: لازم يقول **إيه اللي اتصلح بالاسم**، أو إن كل الملفات سليمة.
 *
 * **قاعدة (أمر المالك 2026-12-12):** مفيش رقم ثابت في التست. العدّاد بيتقارن بـ[RepairPass.onDiskCount]
 * و[RepairPass.inPlaceCount] اللي بيتحسبوا من [Integrity.FILES] وقت التشغيل — تست بيقول «قياس» وهو
 * بيكرّر رقم مكتوب بالإيد أسوأ من مفيش تست.
 */
class RepairPassLineTest {

    @Test fun theCountsInTheLineComeFromThePinsNotFromAConstant() {
        val onDisk = RepairPass.onDiskCount
        val inPlace = RepairPass.inPlaceCount
        assertTrue("مفيش ملفات بتتفحص — الخريطة فاضية؟", onDisk > 0)
        assertEquals(
            "المفحوص + الحزم لازم يساوي المشحون كله",
            Integrity.FILES.size - Integrity.EXPECTED_MISSING.count { it in Integrity.FILES },
            onDisk + inPlace,
        )

        val line = RepairPass.Report(onDisk, emptyList(), emptyList(), inPlace, 5).line()
        assertTrue("السطر لازم يقول إن كل حاجة سليمة: $line", line.contains("سليمة"))
        assertTrue("عدد الملفات المفحوصة لازم يكون الرقم المحسوب ($onDisk): $line", line.contains(onDisk.toString()))
        if (inPlace > 0) assertTrue("عدد الحزم لازم يبان ($inPlace): $line", line.contains(inPlace.toString()))
    }

    @Test fun repairedFilesAreNamedOneByOne() {
        val onDisk = RepairPass.onDiskCount
        val fixed = listOf("asma.js", "cities.js", "content1.js")
        val line = RepairPass.Report(onDisk, fixed, emptyList(), 0, 5).line()
        assertTrue("السطر لازم يقول العدد: $line", line.contains(fixed.size.toString()))
        for (n in fixed) assertTrue("اسم الملف مش في السطر: $n ← $line", line.contains(n))
        assertFalse("ممنوع «تم» وحدها", line.trim() == "تم")
    }

    @Test fun filesThatCouldNotBeRepairedAreNamedToo() {
        val line = RepairPass.Report(RepairPass.onDiskCount, listOf("a.js"), listOf("b.js"), 0, 5).line()
        assertTrue("الملف اللي اتصلح مش مذكور: $line", line.contains("a.js"))
        assertTrue("الملف اللي فشل مش مذكور: $line", line.contains("b.js"))
        assertTrue("السطر لازم يقول إن فيه فشل: $line", line.contains("تعذّر"))
    }

    /** الوقت مش قابل للتأكيد في تست: بنقيس إنه بيتطبع بصيغته، مش قيمة معيّنة. */
    @Test fun theTimeIsPrintedAsAMeasurementNotPromised() {
        val line = RepairPass.Report(RepairPass.onDiskCount, emptyList(), emptyList(), 0, 7).line()
        assertTrue("السطر لازم يقول الوحدة: $line", line.contains("مللي"))
    }
}
