/* © زاد المسلم · 2026 */
package com.zadmuslim.app2

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 2026-12-13: خريطة أبواب القارئ كانت بتاخد الأقسام **الخام**، وقايمة الأقسام تحت بتاخد المفلتر
 * (`Books.visibleSections`). النتيجة: باب ظاهر في الخريطة بيوصّل لقسم متنه فاضي.
 * التست ده بيقفل العيب: الخريطة لازم تساوي القايمة المعروضة بالحرف.
 */
class ReaderChapterFilterTest {

    private val raw = listOf(
        BookSection("باب ١", "نص عربي"),
        BookSection("فاصل", ""),            // متن فاضي بلا حواشي — مش قسم
        BookSection("حاشية", "", 2),        // متن فاضي بحواشي محققة — قسم
        BookSection("باب ٢", "نص تاني"),
    )

    @Test
    fun chapterMapEqualsTheShownList() {
        val map = readerChapters(raw)!!
        assertEquals("أبواب الخريطة = الأقسام المعروضة", Books.visibleSections(raw), map)
        assertEquals(3, map.size)
        assertTrue("مفيش باب بمتن فاضي وبلا حواشي", map.all { it.text.isNotBlank() || it.notes > 0 })
    }

    /** الكاناري: السلوك القديم (الخام) كان بيرجّع ٤ — لو رجع ٤ تاني يبقى العيب رجع. */
    @Test
    fun theOldRawListWouldHaveFailed() {
        assertNotEquals("الخام لازم يختلف عن المفلتر", raw.size, readerChapters(raw)!!.size)
    }

    @Test
    fun nullStaysNull() {
        assertEquals(null, readerChapters(null))
    }
}
