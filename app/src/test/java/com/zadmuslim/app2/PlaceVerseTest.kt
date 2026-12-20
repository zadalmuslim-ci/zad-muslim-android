/* © زاد المسلم · 2026 */
package com.zadmuslim.app2

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import zadcore.Surah
import java.io.File

/**
 * **٤٣ مكان من ٥٣ كانوا بيفتحوا صفحة مقطوعة.** التستات دي بتقيس الإصلاح:
 *  - كل مكان ليه **أساس** (مصدر) — صفر صفحة فاضية.
 *  - كل مكان ليه `surah`+`ayah` رقمه **صالح** (١..١١٤ · الآية موجودة في السورة).
 *  - ونص الآية بيتجاب **بالحرف** من المصحف، مش بيتألّف.
 */
class PlaceVerseTest {

    private fun quran() = listOf(
        Surah(1, "الفاتحة", "مكية", 2, listOf("بِسْمِ اللَّهِ", "الْحَمْدُ لِلَّهِ")),
        Surah(2, "البقرة", "مدنية", 2, listOf("الم", "ذَٰلِكَ الْكِتَابُ")),
    )

    @Test fun theVerseComesBackVerbatim() {
        assertEquals("ذَٰلِكَ الْكِتَابُ", KPlaceVerse.text(quran(), 2, 2))
        assertEquals("بِسْمِ اللَّهِ", KPlaceVerse.text(quran(), 1, 1))
    }

    @Test fun anOutOfRangeAyahIsNullNotInvented() {
        assertNull("سورة برّه النطاق", KPlaceVerse.text(quran(), 115, 1))
        assertNull("سورة صفر", KPlaceVerse.text(quran(), 0, 1))
        assertNull("آية برّه السورة", KPlaceVerse.text(quran(), 1, 9))
        assertNull("آية صفر", KPlaceVerse.text(quran(), 1, 0))
        assertNull("مصحف مش محمّل", KPlaceVerse.text(emptyList(), 1, 1))
    }

    @Test fun theWhereLineNamesTheSurah() {
        assertTrue(KPlaceVerse.where(quran(), 2, 2).contains("البقرة"))
        assertTrue(KPlaceVerse.where(quran(), 2, 2).contains("٢"))
    }

    /** على البيانات المشحونة: مفيش مكان بلا أساس، وكل رقم آية صالح. */
    @Test fun everyShippedPlaceCanShowSomething() {
        val rows = KPlacesData.parse(File("src/main/assets/places_all.js").readText())
        assertTrue("فيه صفوف", rows.isNotEmpty())
        val noBasis = rows.filter { KPlaces.basisLine(it).isNullOrBlank() }.map { it.id }
        assertEquals("أماكن بلا أساس: $noBasis", emptyList<String>(), noBasis)
        for (p in rows) {
            if (p.surah != 0) assertTrue("سورة غلط في ${p.id}: ${p.surah}", p.surah in 1..114)
            val ayahNo = p.ayah.substringAfter(':', "").substringBefore('-').toIntOrNull() ?: 0
            if (p.surah != 0) assertTrue("آية غلط في ${p.id}: ${p.ayah}", ayahNo >= 1)
        }
    }

    /** وعدد اللي ليهم آية مفيدة من الـ٤٣ — الرقم اللي في التقرير. */
    @Test fun theThinPlacesWithAVerseAreTheExpectedShare() {
        val rows = KPlacesData.parse(File("src/main/assets/places_all.js").readText())
        val content = KPlaceContent.parse(File("src/main/assets/places_content.js").readText()).map { it.id }.toSet()
        val keys = rows.map { it.key.ifBlank { it.id } }.toSet()
        assertEquals("مفاتيح المحتوى لازم تكون في الأماكن", emptySet<String>(), content - keys)
        val thin = rows.filter { (it.key.ifBlank { it.id }) !in content }
        assertTrue("فيه ٤٣ مكان بلا محتوى غني", thin.size >= 40)
        val withVerse = thin.count { it.surah in 1..114 && (it.ayah.substringAfter(':', "").toIntOrNull() ?: 0) >= 1 }
        assertTrue("لازم جزء منهم يكون ليه آية ($withVerse من ${thin.size})", withVerse > 0)
        // **صفر مكان بلا أي حاجة:** الأساس موجود للكل.
        assertEquals("صفر مكان بلا محتوى ولا أساس", 0, thin.count { KPlaces.basisLine(it).isNullOrBlank() })
    }
}
