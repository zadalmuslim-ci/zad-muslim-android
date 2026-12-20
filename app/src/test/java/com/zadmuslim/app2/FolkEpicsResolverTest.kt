/* جميع الحقوق محفوظة — دار حمزة للنشر والتوزيع */
/* © زاد المسلم · 2026 */
package com.zadmuslim.app2

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** The folk epics (folk_epics) are a "group" book: each part has its own key ("oir_antara|سيرة عنترة") and its own
 *  files ("oir_antara01.lzma" + "oir_antara_idx.lzma"), so a resolver that only knows "<bookkey><NN>" finds nothing
 *  and the book never opens. This proves the path and then reads a real page from the real file. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [33, 34])
class FolkEpicsResolverTest {
    private val parts = listOf("oir_antara|سيرة عنترة بن شداد", "oir_baybars|السيرة الظاهرية — الظاهر بيبرس", "oir_dhat|سيرة الأميرة ذات الهمة", "oir_hamza|سيرة الأمير حمزة البهلوان", "oir_hilal|السيرة الهلالية", "oir_sayf|سيرة سيف بن ذي يزن", "oir_zaybaq|سيرة علي الزيبق")
    private fun book() = OiBook(key = "folk_epics", cat = "sira", name = "السير الشعبية العربية", note = "", flag = "",
        lic = "", n = parts.size, idxGroup = null, shape = "group", parts = parts)

    @Test fun everyPartResolvesToItsOwnFile() {
        val b = book()
        val paths = (1..parts.size).map { OiPaths.volumePath(b, it) }
        println("FOLK paths=" + paths.joinToString(" "))
        assertEquals("data/oi_lz/oir_antara01.lzma", paths[0])
        assertEquals("data/oi_lz/oir_zaybaq01.lzma", paths[6])
        assertEquals("data/oi_lz/oir_baybars01.lzma", paths[1])
        assertEquals("oir_baybars1", OiPaths.dbKey(b, 2))
        assertEquals(parts.size, paths.toSet().size)
        assertTrue("no part may resolve to the book's own key", paths.none { it.contains("folk_epics") })
        assertEquals("سيرة عنترة بن شداد", OiPaths.partLabel(b, 1))
        // A plain book is untouched by the part resolution.
        val plain = OiBook(key = "siyar", cat = "sira", name = "x", note = "", flag = "", lic = "", n = 3, idxGroup = null)
        assertEquals("data/oi_lz/siyar01.lzma", OiPaths.volumePath(plain, 1))
        assertEquals("data/oi_lz/siyar10.lzma", OiPaths.volumePath(plain, 10))
    }

    @Test fun aRealPageReadsFromThePartFile() {
        val bytes = javaClass.getResourceAsStream("/oi/oir_antara01.lzma")?.readBytes()
        assertNotNull("the real oir_antara01.lzma sample must be in test resources", bytes)
        val r = LazyData.decode(bytes!!)
        assertTrue("decode failed: $r", r is LazyData.Result.Ok)
        val js = String((r as LazyData.Result.Ok).bytes, Charsets.UTF_8)
        val secs = Books.sections(js, "oi[\"oir_antara1\"]")
        assertNotNull("the volume must parse as DB.oi[\"oir_antara1\"]", secs)
        val s = secs!!
        assertTrue("fewer than 3 sections: ${s.size}", s.size >= 3)
        assertTrue("first section is empty", s[0].text.length > 200)
        println("FOLK sample sections=${s.size} firstTitle=${s[0].title} firstLen=${s[0].text.length} total=${s.sumOf { it.text.length }}")
        // The index file that names the parts' sections is real too.
        val idx = javaClass.getResourceAsStream("/oi/oir_antara_idx.lzma")?.readBytes()
        assertNotNull(idx)
        val ir = LazyData.decode(idx!!)
        assertTrue(ir is LazyData.Result.Ok)
        val ijs = String((ir as LazyData.Result.Ok).bytes, Charsets.UTF_8)
        assertTrue("index must carry oiIdx[\"oir_antara\"]", ijs.contains("oiIdx[\"oir_antara\"]"))
    }
}
