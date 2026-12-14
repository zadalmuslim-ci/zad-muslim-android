/* © زاد المسلم · 2026 */
package com.zadmuslim.app2

import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import zadcore.NarratorIndex

/**
 * بوابة انحراف فهرس الرواة: الملف المشحون لازم يطابق توليده من الكتب المشحونة **بايتًا ببايت**.
 *
 * ليه: الفهرس بيتحسب من [zadcore.IsnadParser] و[zadcore.SearchNorm]. لو حد عدّل البارس أو التطبيع
 * وما أعادش توليد الفهرس، الشاشة هتقول «أحاديث الراوي» بقايمة غلط وحد ما هيلاحظ — الأرقام هتبان معقولة.
 *
 * ولو الملف مش موجود (شجرة تطوير قبل البناء) التست بيقول UNMEASURED ومش بيدّعي نجاح، زي باقي قياسات المحتوى.
 */
class NarratorIndexGateTest {

    @Test fun theShippedIndexMatchesAGenerationFromTheShippedBooks() {
        val shipped = File("src/main/assets/data/narrators.nix")
        if (!shipped.exists()) {
            println("NARRATOR_INDEX_GATE UNMEASURED — الملف المشحون مش موجود في الشجرة: " + shipped.path)
            return
        }
        val data = File("src/main/assets/data")
        // 2026-12-13: `buildFromDir` **مش موجود** في `zadcore.NarratorIndex` — الدالة اللي في الـcompanion
        // هي `build(books, entries)`، و`main` نفسه بيبنيها كده: `build(bookLabels(dir), entries(dir))`.
        // التست كان بينادي اسم في تعليق توثيقي بس، فماكانش بيترجم (ومجموعة تستات الـapp ما اترجمتش ولا مرة).
        val regenerated = NarratorIndex.build(NarratorIndex.bookLabels(data), NarratorIndex.entries(data))
        val onDisk = shipped.readBytes()
        val idx = NarratorIndex.read(onDisk)
        println("NARRATOR_INDEX_GATE shipped=" + onDisk.size + " regenerated=" + regenerated.size +
            " keys=" + idx.keyCount + " entries=" + idx.entryCount + " books=" + idx.bookCount)
        assertEquals("حجم الملف المشحون مختلف عن التوليد", regenerated.size, onDisk.size)
        assertTrue("الفهرس المشحون مش مطابق لتوليده من الكتب — أعِد توليده", regenerated.contentEquals(onDisk))
    }
}
