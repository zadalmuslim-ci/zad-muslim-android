/* © زاد المسلم · 2026 */
package com.zadmuslim.app2

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * عرض المكتبة: صف بلا ملفات مش بيتعرض، والاسم المكرر بيتعرض مرة واحدة.
 *
 * المقيس على `oi_books.json` عند `02ed4e29`: 939 صفًا ⇒ 288 كتابًا بعد `volume_of`/`alias`/`hidden`
 * ⇒ **7 بلا ملفات** و**4 أسماء مكررة** ⇒ **281 معروضًا، صفر اسم مكرر**.
 */
class OiDisplayBooksTest {

    private fun b(k: String, name: String, files: Int, note: String = ""): OiBook =
        OiBook(k, "fiqh", name, note, "", "", 1, null, files = List(files) { "$k${it + 1}" })

    @Test fun rowWithNoFilesIsNotShown() {
        val (shown, dropped) = oiDisplayBooks(listOf(b("a", "كتاب", 2), b("bagh", "معالم التنزيل", 0)))
        assertEquals(1, shown.size)
        assertEquals("a", shown[0].key)
        assertEquals(1, dropped.size)
        assertEquals("no-files", dropped[0].why)
    }

    @Test fun duplicateNameKeepsTheOneWithMoreFiles() {
        val (shown, dropped) = oiDisplayBooks(listOf(b("x", "رياض الصالحين", 2), b("y", "رياض الصالحين", 5)))
        assertEquals(1, shown.size)
        assertEquals("y", shown[0].key)
        assertEquals("duplicate", dropped[0].why)
    }

    @Test fun tieGoesToTheClearerNote() {
        val (shown, _) = oiDisplayBooks(listOf(b("p", "زاد المستقنع", 3, ""), b("q", "زاد المستقنع", 3, "(ت ٩٦٨هـ)")))
        assertEquals("q", shown[0].key)
    }

    @Test fun tibbKeepsIbnQayyim() {
        val (shown, dropped) = oiDisplayBooks(listOf(b("ojs", "الطب النبوي", 4), b("ibnqytibb", "الطب النبوي", 4)))
        assertEquals("ibnqytibb", shown[0].key)
        assertEquals("ojs", dropped[0].key)
    }

    @Test fun distinctNamesAllStay() {
        val (shown, dropped) = oiDisplayBooks(listOf(b("k1", "كليلة ودمنة", 1), b("k2", "كليلة ودمنة", 1, "(ت ١٣٩هـ)"), b("k3", "أخرى", 1)))
        // نفس الاسم مرتين ⇒ واحد بس، حتى لو الكتابين مختلفين: التفريق لازم يبقى في الاسم مش في العرض.
        assertEquals(2, shown.size)
        assertTrue(dropped.size == 1)
    }
}
