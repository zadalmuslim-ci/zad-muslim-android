/* © زاد المسلم · 2026 */
package com.zadmuslim.app2

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/**
 * 2026-12-14: حارس جدول المحتوى (`pages.js`) — الصف التالف يتسقّط أو يرجّع كارت فاضي، ومستحيل يوقع.
 *
 * العيب: `table` كانت `(it as Double).toInt()`، فقيمة مش رقم ⇒ `ClassCastException`، وصف بعمودين ⇒
 * `IndexOutOfBoundsException` جوّه `spans`/`card`/`juz` (نفس صنف V74). الإصلاح على أربع نقاط:
 * `table` (صف ٣ أعمدة أرقام + قايمة `tableRejected` بمعرّف كل صف)، `spans` (فاضي لصف قصير)، `card` (فلترة قبل
 * القراءة)، `juz` (كارت فاضي للصف التالف). كل نقطة ليها كاناري هنا.
 */
class QToolsTableTest {

    private fun assets(rel: String): File {
        var d = File("").absoluteFile
        repeat(6) {
            val f = File(d, rel)
            if (f.isFile) return f
            d = d.parentFile ?: d
        }
        throw IllegalStateException("$rel مش موجود من " + File("").absolutePath)
    }

    private val noQuran = emptyList<zadcore.Surah>()

    /** كاناري `table`: عمودين، أربعة أعمدة، وقيمة مش رقم ⇒ تلاتة مرفوضين، والسليم بيفضل. */
    @Test fun tableRejectsShortAndNonNumericRows() {
        val raw = listOf(
            listOf(1.0, 2.0),
            listOf(1.0, 2.0, 3.0, 4.0),
            listOf("x", 2.0, 3.0),
            listOf(1.0, 2.0, 3.0),
        )
        val t = zadcore.QTools.table(raw)
        assertEquals("الصفوف المقبولة", 1, t.size)
        assertEquals("الصفوف المرفوضة", 3, zadcore.QTools.tableRejected.size)
        assertTrue("كل صف مرفوض ليه معرّف", zadcore.QTools.tableRejected.all { it.startsWith("row[") })
        assertEquals("الصف المقبول", listOf(1, 2, 3), t[0].toList())
    }

    /** كاناري `card`: جدول فيه صف قصير — مايوقعش، وبيرجّع null للصفحة المطلوبة. */
    @Test fun cardWithShortRowReturnsNullNotCrash() {
        val pages = listOf(intArrayOf(1, 1), intArrayOf(2, 1, 1))
        assertNull("صف قصير مش صفحة", zadcore.QTools.card(noQuran, pages, emptyList(), 1))
    }

    /** كاناري `card`: صف سليم قدامه صف قصير — الصف السليم بيتقرا عادي. */
    @Test fun cardSkipsTheBadRowAndReadsTheGoodOne() {
        val pages = listOf(intArrayOf(1, 1), intArrayOf(2, 1, 1))
        val c = zadcore.QTools.card(noQuran, pages, emptyList(), 2)
        assertTrue("الصفحة السليمة لازم تترجع", c != null && c.pg == 2)
    }

    /** كاناري `juz`: صف جزء قصير ⇒ كارت فاضي بالرقم، مش فهرسة. */
    @Test fun juzWithShortRowReturnsEmptyCard() {
        val c = zadcore.QTools.juz(noQuran, emptyList(), listOf(intArrayOf(1)), 1)
        assertEquals("رقم الجزء", 1, c.juz)
        assertEquals("أجزاء الكارت", 0, c.suras.size)
        assertEquals("آيات الكارت", 0, c.verses)
    }

    /** المشحون: `pages.js` — صفر صف مرفوض، والجدولين مش فاضيين، وكل صف ٣ أعمدة. */
    @Test fun shippedPagesTableHasNoRejectedRow() {
        val parsed = zadcore.DataAll.parse(assets("app/src/main/assets/pages.js").readText())
        val pages = zadcore.QTools.table(parsed["pages"])
        val pagesRejected = zadcore.QTools.tableRejected
        val juz = zadcore.QTools.table(parsed["juz"])
        val juzRejected = zadcore.QTools.tableRejected
        println("PAGES rows=" + pages.size + " rejected=" + pagesRejected.size + " · JUZ rows=" + juz.size + " rejected=" + juzRejected.size)
        assertTrue("جدول الصفحات مش فاضي", pages.size > 0)
        assertTrue("صفوف صفحات مرفوضة: " + pagesRejected, pagesRejected.isEmpty())
        assertTrue("جدول الأجزاء مش فاضي", juz.size > 0)
        assertTrue("صفوف أجزاء مرفوضة: " + juzRejected, juzRejected.isEmpty())
        for (r in pages) assertEquals("صف صفحة", 3, r.size)
        for (r in juz) assertEquals("صف جزء", 3, r.size)
    }
}
