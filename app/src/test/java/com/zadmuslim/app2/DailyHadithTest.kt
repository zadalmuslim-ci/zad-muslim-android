/* © زاد المسلم · 2026 */
package com.zadmuslim.app2

import com.zadmuslim.app2.dailyhadith.DailyHadith
import com.zadmuslim.app2.dailyhadith.DailyHadithEntry
import com.zadmuslim.app2.dailyhadith.matnOf
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/**
 * حديث اليوم — المحرّك والأصل.
 *
 * أهم تست هنا هو [shippedContent_isVerbatimFromTheShippedPack]: بيقرا `assets/daily_hadith.json`
 * اللي بيتشحن فعلًا، ويفتح كل كتاب من `assets/data/had_*.js` المشحون، ويتأكد إن **نص كل حديث موجود حرفيًا**
 * في الكتاب اللي منسوب له، وإن رقم الحديث والكتاب مطابقين. يعني «صفر تعديل في النص الشرعي» مقيس، مش موعود.
 */
class DailyHadithTest {

    private val sample = """
    {"schema":1,"license":"CC BY 4.0 — open-hadith-data",
     "entries":[
      {"id":1,"book":"البخاري","bookTitle":"صحيح البخاري","kit":"كتاب الإيمان","bab":"باب دعاؤكم إيمانكم",
       "num":8,"text":"حدثنا فلان قال: قال رسول الله ﷺ: «بني الإسلام على خمس».","grade":"صحيح",
       "gradeKind":"sahih","gradeBasis":"من «صحيح البخاري» — تصنيف المصنف للكتاب",
       "source":"صحيح البخاري · كتاب الإيمان · حديث 8"},
      {"id":2,"book":"مسلم","bookTitle":"صحيح مسلم","kit":"كتاب الصيام.","bab":"باب فضل الصيام",
       "num":3,"text":"حدثنا علان قال: قال رسول الله ﷺ: «من صام رمضان إيمانًا واحتسابًا غفر له».","grade":"صحيح",
       "gradeKind":"sahih","gradeBasis":"من «صحيح مسلم» — تصنيف المصنف للكتاب",
       "source":"صحيح مسلم · كتاب الصيام. · حديث 3"}
     ]}
    """.trimIndent()

    /** سلوك الشاشة: الأرشيف بيتحسب من التاريخ، والبحث بيرجّع من نفس الأصل المشحون. */
    @Test fun dailyHadithArchiveAndSearchComeFromTheShippedAsset() {
        val json = TestPaths.asset("daily_hadith.json").readText(Charsets.UTF_8)
        DailyHadith.forget()
        DailyHadith.adopt(DailyHadith.parse(json))
        val today = 20_000
        val archive = DailyHadith.archive(today, 30)
        assertEquals(30, archive.size)
        assertEquals(today, archive.first().first)
        // كل صف في الأرشيف هو نفس اختيار اليوم ده (نفس القاعدة، مش قايمة تانية).
        assertTrue(archive.all { it.second.id == DailyHadith.ofDay(it.first)!!.id })
        val first = archive.first().second
        val hit = DailyHadith.search(first.text.take(30))
        assertTrue(hit.any { it.id == first.id })
        DailyHadith.forget()
    }

    @Test fun parse_readsEveryField() {
        val list = DailyHadith.parse(sample)
        assertEquals(2, list.size)
        val e = list[0]
        assertEquals(1, e.id)
        assertEquals("صحيح البخاري", e.bookTitle)
        assertEquals(8, e.num)
        assertEquals("صحيح", e.grade)
        assertEquals(DailyHadith.KIND_SAHIH, e.gradeKind)
        assertTrue(e.text.contains("«بني الإسلام على خمس»"))
        assertEquals("CC BY 4.0 — open-hadith-data", DailyHadith.license())
        assertTrue(DailyHadith.parse("{").isEmpty())
    }

    @Test fun ofDay_isDeterministic_andCyclesThroughEveryEntry() {
        DailyHadith.forget()
        DailyHadith.adopt(DailyHadith.parse(sample))
        assertEquals(DailyHadith.ofDay(500)!!.id, DailyHadith.ofDay(500)!!.id)
        assertEquals(DailyHadith.ofDay(500)!!.id, DailyHadith.ofDay(502)!!.id)
        assertNotNull(DailyHadith.ofDay(501))
        assertEquals(2, DailyHadith.count())
        // اللف بيمشي على القايمة كلها.
        val ids = (0 until 4).map { DailyHadith.ofDay(700 + it)!!.id }.toSet()
        assertEquals(2, ids.size)
        // سالب ما بيرميش استثناء.
        assertNotNull(DailyHadith.ofDay(-9))
        DailyHadith.forget()
        assertNull(DailyHadith.ofDay(1))
    }

    @Test fun archive_isNewestFirst_andBoundedByContent() {
        DailyHadith.forget()
        DailyHadith.adopt(DailyHadith.parse(sample))
        val a = DailyHadith.archive(900, 5)
        assertEquals(5, a.size)
        assertEquals(900, a.first().first)
        assertEquals(896, a.last().first)
        assertTrue(DailyHadith.archive(900, 0).isEmpty())
        DailyHadith.forget()
        assertTrue(DailyHadith.archive(900, 5).isEmpty())
    }

    @Test fun search_matchesNormalizedArabicInTextAndBab() {
        DailyHadith.forget()
        DailyHadith.adopt(DailyHadith.parse(sample))
        assertEquals(1, DailyHadith.search("الاسلام").size)      // بلا همزة
        assertEquals(1, DailyHadith.search("الصيام").size)
        assertEquals(2, DailyHadith.search("صحيح").size)
        assertTrue(DailyHadith.search("").isEmpty())
        assertTrue(DailyHadith.search("لا يوجد").isEmpty())
        DailyHadith.forget()
    }

    @Test fun matn_isPartOfTheText_neverRewritten() {
        DailyHadith.forget()
        DailyHadith.adopt(DailyHadith.parse(sample))
        for (e in DailyHadith.all()) {
            val m = matnOf(e)
            assertTrue("المتن لازم يكون جزءًا حرفيًا من النص: " + e.source, e.text.contains(m))
            assertFalse(m.isBlank())
        }
        DailyHadith.forget()
    }

    /** الأصل المشحون: كل نص فيه موجود حرفيًا في الكتاب المشحون، وبالرقم الصح. */
    @Test fun shippedContent_isVerbatimFromTheShippedPack() {
        val json = TestPaths.asset("daily_hadith.json").readText(Charsets.UTF_8)
        val list = DailyHadith.parse(json)
        assertTrue("الأصل المشحون فاضي أو مش مقروء", list.size >= 100)

        val books = HashMap<String, HadithBook>()
        for ((varName, file) in listOf(
            "HAD_BUKHARI" to "data/had_bukhari.js",
            "HAD_MUSLIM" to "data/had_muslim.js",
        )) {
            val js = TestPaths.asset(file).readText(Charsets.UTF_8)
            val book = Hadiths.parse(js, varName)
            assertNotNull("الكتاب المشحون مش مقروء: " + file, book)
            books[varName] = book!!
        }

        var checked = 0
        for (e in list) {
            val varName = when (e.book) {
                "البخاري" -> "HAD_BUKHARI"
                "مسلم" -> "HAD_MUSLIM"
                else -> continue
            }
            val book = books[varName]!!
            val rows = book.hadiths.filter { it.text == e.text }
            assertTrue("نص مش موجود حرفيًا في " + book.name + " (" + e.source + ")", rows.isNotEmpty())
            assertTrue("رقم الحديث مش مطابق للمصدر (" + e.source + ")", rows.any { it.num == e.num })
            assertTrue("الكتاب مش مطابق للمصدر (" + e.source + ")", rows.any {
                (book.kits.getOrNull(it.kit) ?: "") == e.kit
            })
            assertTrue("مرجع الحديث لازم يذكر رقمه", e.source.contains(e.num.toString()))
            assertTrue("مرجع الحديث لازم يذكر كتابه", e.source.contains(e.bookTitle))
            assertTrue("مفيش درجة مذكورة", e.grade.isNotEmpty() && e.gradeBasis.isNotEmpty())
            assertEquals("درجة من غير أساس مقروء", DailyHadith.KIND_SAHIH, e.gradeKind)
            checked++
        }
        assertTrue("مفيش حديث واحد اتقاس", checked >= 100)
    }

}
