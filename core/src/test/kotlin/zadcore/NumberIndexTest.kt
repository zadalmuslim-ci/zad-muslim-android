/* جميع الحقوق محفوظة — دار حمزة للنشر والتوزيع */
/* © زاد المسلم · 2026 */
package zadcore

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * خزانة الأرقام — منطق نقي على مصحف مزروع.
 *
 * اللي بيتقاس:
 *  ١. القاموس: «سبع» ٧ و«سبعون» ٧٠ (لفظ كامل، مش جذر) · «مئة» و«مائة» ١٠٠ · السوابق بتتشال.
 *  ٢. الرفض: الكلمة الملتبسة «أحد» مش رقم عندنا، وأي كلمة مش في القاموس null.
 *  ٣. العدّ: كل لفظ عددي بموضعه، والتوزيع مرتّب بالقيمة.
 *  ٤. البحث: بالرقم، وباللفظ، وبجزء من اللفظ.
 */
class NumberIndexTest {

    private fun quran(): List<Surah> = listOf(
        Surah(1, "الفاتحة", "مكية", 1, listOf("سَبْعًا مِّنَ الْمَثَانِي")),
        Surah(2, "البقرة", "مدنية", 3, listOf(
            "وَلَقَدْ آتَيْنَاكَ سَبْعًا مِّنَ الْمَثَانِي",
            "سَبْعُونَ ذِرَاعًا",
            "ثَلَاثَةُ أَيَّامٍ",
            "مِائَةُ أَلْفٍ",
        )),
    )

    @Test fun theWordCarriesItsValue() {
        assertEquals(7, NumberIndex.valueOf("سبع"))
        assertEquals(70, NumberIndex.valueOf("سبعون"))
        assertEquals(3, NumberIndex.valueOf("ثلاثة"))
        assertEquals(100, NumberIndex.valueOf("مئة"))
        assertEquals(100, NumberIndex.valueOf("مائة"))
        assertEquals(1000, NumberIndex.valueOf("ألف"))
    }

    @Test fun prefixesAreStripped() {
        assertEquals(7, NumberIndex.valueOf("السبع"))
        assertEquals(7, NumberIndex.valueOf("وبسبع"))
        assertEquals(3, NumberIndex.valueOf("فثلاثة"))
    }

    @Test fun ambiguousWordsAreNotNumbersHere() {
        assertNull("أحد ملتبس: واحد أو أحد الناس", NumberIndex.valueOf("أحد"))
        assertNull(NumberIndex.valueOf("بضع"))
        assertNull(NumberIndex.valueOf("زززز"))
        assertNull(NumberIndex.valueOf(""))
    }

    @Test fun digitsAreReadAsTheirValue() {
        assertEquals(40, NumberIndex.valueOf("٤٠"))
        assertEquals(7, NumberIndex.valueOf("7"))
    }

    @Test fun scanFindsEveryOccurrenceWithItsPosition() {
        val hits = NumberIndex.scan(quran())
        // آية «مِائَةُ أَلْفٍ» فيها لفظين عدديين (١٠٠ و١٠٠٠)، فالمجموع ٦ مش ٥.
        assertEquals(6, hits.size)
        assertEquals(listOf(1, 2, 2, 2, 2, 2), hits.map { it.surah })
        assertEquals(listOf(7, 7, 70, 3, 100, 1000), hits.map { it.value })
        assertEquals(1, hits[0].ayah)
        assertEquals(4, hits[4].ayah)
        assertEquals(4, hits[5].ayah)
    }

    @Test fun sevenAndSeventyAreNotTheSameValue() {
        val hits = NumberIndex.scan(quran())
        assertEquals(2, NumberIndex.byValue(hits, 7).size)
        assertEquals(1, NumberIndex.byValue(hits, 70).size)
        assertTrue(NumberIndex.byValue(hits, 70).none { it.value == 7 })
    }

    @Test fun theHistogramIsOrderedByValue() {
        val rows = NumberIndex.histogram(NumberIndex.scan(quran()))
        assertEquals(listOf(3, 7, 70, 100, 1000), rows.map { it.value })
        assertEquals(2, rows.first { it.value == 7 }.count)
        assertTrue(rows.first { it.value == 100 }.words.isNotEmpty())
    }

    @Test fun searchWorksByNumberByWordAndByFragment() {
        val hits = NumberIndex.scan(quran())
        assertEquals(2, NumberIndex.search(hits, "7").size)
        assertEquals(1, NumberIndex.search(hits, "سبعون").size)
        assertEquals(1, NumberIndex.search(hits, "سبعين").size)
        assertEquals(0, NumberIndex.search(hits, "زززز").size)
        assertEquals(0, NumberIndex.search(hits, "").size)
    }
}
