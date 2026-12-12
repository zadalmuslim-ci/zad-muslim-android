/* © زاد المسلم · 2026 */
package com.zadmuslim.app2

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * نصوص شاشة الإصلاح والإنعاش — الجزء اللي بيتقرر في الكود، مش في الشكل.
 *
 * **القاعدة اللي التست بيحرسها:** `Revive.Step` مش بيوصل معاه إجمالي، فسطر التقدّم يقول
 * «الخطوة ٣» وبس. أي «من ٧» أو أي مقام تاني = رقم مؤلَّف عشان الشريط يبان حلو.
 */
class RepairUiTest {

    private fun step(name: String, ok: Boolean, note: String = "") = Revive.Step(name, ok, note)

    @Test fun theReviveProgressHasAStepNumberAndNoDenominator() {
        val line = RepairUi.reviveProgress(3, "content")
        assertTrue("رقم الخطوة مش في السطر: $line", line.contains("٣"))
        assertTrue("اسم الخطوة مش بالعربي: $line", line.contains("المحتوى"))
        assertFalse("فيه مقام مؤلَّف في السطر: $line", line.contains("من "))
        assertFalse("فيه شرطة كسر: $line", line.contains("/"))
    }

    @Test fun everyShippedReviveStepHasAnArabicName() {
        // الأسماء من Revive نفسه، مش مكتوبة هنا: أي خطوة جديدة تطلع باسمها الإنجليزي بدل ما تختفي.
        val shipped = listOf("content", "derived", "prayer", "settings", "cache", "userdata", "ui")
        for (n in shipped) assertFalse("خطوة من غير اسم عربي: $n", RepairUi.stepLabel(n) == n)
        assertEquals("خطوة مجهولة لازم تتعرض باسمها زي ما جت", "brand_new", RepairUi.stepLabel("brand_new"))
    }

    @Test fun aStoppedRepairOffersTheResumeLabel() {
        assertEquals("إنعاش", RepairUi.reviveLabel(repairStopped = false))
        assertEquals("كمّل الإنعاش", RepairUi.reviveLabel(repairStopped = true))
    }

    /** سطر الأعداد بلغة المستخدم: رقمين من المصدر في سطر واحد، بلا شرح تقني. */
    @Test fun theCountsLineSpeaksTheUsersLanguage() {
        val line = RepairUi.countsLine(RepairPass.onDiskCount, RepairPass.inPlaceCount)
        assertTrue("عدد الملفات مش من المصدر: $line", line.contains(ar(RepairPass.onDiskCount)))
        assertTrue("عدد الحزم مش من المصدر: $line", line.contains(ar(RepairPass.inPlaceCount)))
        assertTrue("الصياغة مش «بيتفحص … ملف و… حزم»: $line", line.startsWith("بيتفحص "))
        assertFalse("لسه فيها لغة المهندس: $line", line.contains("في مكانها"))
        assertFalse("فيه أرقام لاتينية بين أرقام عربية: $line", line.any { it in '0'..'9' })
    }

    @Test fun theReviveSummaryNamesEveryStepWithItsNote() {
        val r = Revive.Report(
            listOf(
                step("content", true, "سور=114 · ready=true"),
                step("userdata", false, "غير مقيس: مفيش قائمة ملفات مستخدم"),
            ),
            12,
        )
        val line = RepairUi.reviveLine(r)
        assertTrue("العدد الكلي مش مذكور: $line", line.contains("2"))
        assertTrue("عدد النجاح مش مذكور: $line", line.contains("نجحت: 1"))
        assertTrue("عدد الفشل مش مذكور: $line", line.contains("فشلت: 1"))
        assertTrue("الخطوة الناجحة مش باسمها: $line", line.contains("المحتوى"))
        assertTrue("الخطوة الفاشلة مش باسمها: $line", line.contains("ملفات المستخدم"))
        assertTrue("ملاحظة «غير مقيس» ضاعت: $line", line.contains("غير مقيس"))
        assertTrue("الزمن مش مذكور: $line", line.contains("12"))
    }

    @Test fun theCopiedReportOnlyCarriesWhatActuallyRan() {
        assertEquals("تقرير من غير تشغيل لازم يبقى فاضي", "", RepairUi.report(null, null))
        val repair = RepairPass.Report(150, 40, 0, 0, 5, emptyList(), emptyList(), "m")
        val onlyRepair = RepairUi.report(repair, null)
        assertTrue("قسم الإصلاح مش موجود", onlyRepair.contains("== الإصلاح =="))
        assertFalse("قسم الإنعاش بيتكتب من غير ما يشتغل", onlyRepair.contains("== الإنعاش =="))
        val both = RepairUi.report(repair, Revive.Report(listOf(step("ui", true, "ready=true")), 3))
        assertTrue("قسم الإصلاح ضاع", both.contains("== الإصلاح =="))
        assertTrue("قسم الإنعاش مش موجود", both.contains("== الإنعاش =="))
    }
}
