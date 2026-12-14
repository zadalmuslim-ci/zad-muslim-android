/* © زاد المسلم · 2026 */
package com.zadmuslim.app2

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/**
 * المحتوى الغني للأماكن: الأصل المشحون + **الربط بقايمة الأماكن بالـ`id`**.
 *
 * أهم تست هنا هو **الربط**: `related` و`id` لازم يطابقوا مفاتيح `places_all.js`، وإلا الصفحة
 * بتحيل لمكان مش موجود — نفس نوع الوصلة المقطوعة اللي شغالين عليها.
 */
class PlaceContentTest {

    private fun shipped(name: String): String {
        val f = File("src/main/assets/" + name)
        assertTrue("الأصل موجود: " + f.absolutePath, f.exists())
        return f.readText()
    }

    @Test fun theShippedContentKeepsItsContract() {
        val rows = KPlaceContent.parse(shipped("places_content.js"))
        assertTrue("فيه محتوى", rows.isNotEmpty())
        assertEquals("مفيش مكان مكرر", rows.size, rows.map { it.id }.distinct().size)
        assertEquals("كل مكان ليه ملخص", 0, rows.count { it.summary.isBlank() }) // design: behavior
        assertEquals("كل مكان ليه قصة", 0, rows.count { it.story.isBlank() }) // design: behavior
        assertEquals("كل مكان ليه مصدر", 0, rows.count { it.sources.isEmpty() }) // design: behavior
        // **الآية بنصها:** كل مرجع لازم يكون معاه نص.
        for (r in rows) for (a in r.refs) {
            assertTrue("${r.id}: مرجع ${a.ref} بلا نص", a.text.isNotBlank())
            assertTrue("${r.id}: مرجع مش سورة:آية — ${a.ref}", a.surah in 1..114 && a.ayah >= 1)
        }
        // **tafsir فاضي = لسه مش متحقّق** — مسموح، بس لو موجود لازم يكون باسم وكتاب.
        for (r in rows) for (t in r.tafsir) {
            assertTrue("${r.id}: تفسير بلا اسم مفسّر", t.scholar.isNotBlank())
            assertTrue("${r.id}: تفسير بلا كتاب", t.book.isNotBlank())
        }
    }

    @Test fun everyContentRowAndEveryRelatedIdExistsInThePlacesList() {
        val places = KPlaces.listed().map { it.key.ifBlank { it.id } }.toSet()
        val rows = KPlaceContent.parse(shipped("places_content.js"))
        val missing = rows.map { it.id }.filter { it !in places }
        assertEquals("محتوى لمكان مش في القايمة: $missing", emptyList<String>(), missing)
        val badRel = rows.flatMap { r -> r.related.map { r.id to it } }.filter { it.second !in places }
        assertEquals("إحالات لمكان مش موجود: $badRel", emptyList<Pair<String, String>>(), badRel)
    }

    @Test fun theAyahRefSplitsIntoNumbers() {
        val r = QuranRef("48:24", "نص")
        assertEquals(48, r.surah)  // design: pinned-by-contract
        assertEquals(24, r.ayah)  // design: pinned-by-contract
        assertEquals("مرجع غريب ما بيكسرش", 0, QuranRef("x", "").surah) // design: behavior
    }
}
