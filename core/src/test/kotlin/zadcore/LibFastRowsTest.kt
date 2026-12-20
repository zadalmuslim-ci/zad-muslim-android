/* جميع الحقوق محفوظة — دار حمزة للنشر والتوزيع */
/* © زاد المسلم · 2026 */
package zadcore

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/**
 * صفوف العرض: الفهرس موجود ⇒ صفوف · ناقص/تالف/صفر نتايج ⇒ قايمة فاضية (الشاشة تكمّل بالبديل) ·
 * والفتح بـ`bookKey`+`ordinal` بيرجّع نفس النص اللي المقتطف اتاخد منه.
 */
class LibFastRowsTest {

    private val paras = mapOf(
        "olr5#32" to listOf("197 - ع: عبد الله بن يزيد، مولى الأسود المدني.", "قال أبو حاتم: ثقة."),
        "tqrb1#4216" to listOf("3716 عبد الله بن يزيد أو بن أبي يزيد المعافري."),
        "ry12014#2069" to listOf("باب فضل الصلاة على النبي، عن أبي هريرة.")
    )
    private fun resolve(bk: String, ord: Int): LibSearch.Doc? =
        paras["$bk#$ord"]?.let { LibSearch.Doc(bk, "قسم", it) }

    private fun index(dir: File): SearchIndex {
        val docs = paras.entries.map { e ->
            DocText(e.key.substringBefore('#'), "كتاب", e.key.substringAfter('#').toInt(), e.value[0], e.value.joinToString(" "))
        }
        SearchIndex.build(docs.iterator(), File(dir, "t.idx"), File(dir, "tmp"), 8, 8, 1, storeTitle = true)
        return SearchIndex.open(File(dir, "t.idx"))
    }

    @Test fun aWorkingIndexReturnsRows() {
        val rows = LibFastRows.rows(index(createTempDir()), "عبد الله بن يزيد مولى", 5, ::resolve)
        assertFalse(rows.isEmpty())
        assertTrue(rows.any { it.bookKey == "olr5" && it.ordinal == 32 })
    }

    @Test fun theRowOpensTheSectionItCameFrom() {
        val rows = LibFastRows.rows(index(createTempDir()), "عبد الله بن يزيد مولى", 5, ::resolve)
        val row = rows.first { it.bookKey == "olr5" && it.ordinal == 32 }
        val sec = LibFastRows.section(row.bookKey, row.ordinal, ::resolve)
        assertNotNull(sec)
        assertTrue(sec!!.joinToString(" ").contains("عبد الله بن يزيد"))
        assertEquals(0, LibFastRows.paragraphOf(row.snippet, sec))
    }

    @Test fun noIndexMeansNoRowsSoTheScreenCanFallBack() {
        assertTrue(LibFastRows.rows(null, "عبد الله", 5, ::resolve).isEmpty())
    }

    @Test fun aQueryWithNoHitsMeansNoRows() {
        assertTrue(LibFastRows.rows(index(createTempDir()), "زلزلة اليابان", 5, ::resolve).isEmpty())
    }

    @Test fun aCorruptIndexMeansNoRows() {
        val f = File(createTempDir(), "bad.idx")
        f.writeBytes(byteArrayOf(1, 2, 3, 4, 5, 6, 7, 8))
        val broken = runCatching { SearchIndex.open(f) }.getOrNull()
        assertTrue(LibFastRows.rows(broken, "عبد الله", 5, ::resolve).isEmpty())
    }
}
