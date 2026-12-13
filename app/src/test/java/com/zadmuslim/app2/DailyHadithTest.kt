/* © زاد المسلم · 2026 */
package com.zadmuslim.app2

import com.zadmuslim.app2.dailyhadith.DailyHadith
import com.zadmuslim.app2.dailyhadith.DailyHadithEntry
import com.zadmuslim.app2.dailyhadith.matnCached
import com.zadmuslim.app2.dailyhadith.matnComputations
import com.zadmuslim.app2.dailyhadith.matnOf
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import java.util.TimeZone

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

    // ================= «حديث اليوم»: دورة كاملة، صفر عشوائية (2026-12-13) =================
    // المواصفة اللي اتقالت بالحرف: كل حديث مرة واحدة قبل أي تكرار · اليوم الجديد ≠ اللي قبله ·
    // ثابت طول اليوم لكل المستخدمين · نقطة البداية مكتوبة في الكود · واليوم بيتغيّر عند منتصف الليل
    // بتوقيت المستخدم. التستات دي بتقيس الأربعة، مش بتوصفهم.

    /** (أ) ١٠٠ نداء في نفس اليوم ⇒ نفس الرقم، وبنفس المعرّف مش بنفس النص بس. */
    @Test fun sameDay_oneHundredReadsSameHadith() {
        DailyHadith.forget()
        DailyHadith.adopt(DailyHadith.parse(sample))
        val day = 20_800
        val ids = (1..100).map { DailyHadith.ofDay(day)!!.id }.toSet()
        assertEquals("١٠٠ نداء في نفس اليوم لازم يرجعوا حديث واحد", 1, ids.size)
        DailyHadith.forget()
    }

    /** (ب) ٤٢ يوم متتاليين ⇒ ٤٢ رقم مختلف بلا تكرار — على الأصل المشحون نفسه. */
    @Test fun fortyTwoConsecutiveDays_noRepeat() {
        val json = TestPaths.asset("daily_hadith.json").readText(Charsets.UTF_8)
        DailyHadith.forget()
        DailyHadith.adopt(DailyHadith.parse(json))
        val n = DailyHadith.count()
        assertTrue("الأصل لازم يكون أكبر من ٤٢ حديثًا", n > 42)
        val start = DailyHadith.CYCLE_ANCHOR_DAY
        val ids = (0 until 42).map { DailyHadith.ofDay(start + it)!!.id }
        assertEquals("٤٢ يوم لازم يطلعوا ٤٢ حديثًا مختلفًا", 42, ids.toSet().size)
        // واليوم اللي بعده مختلف عن اللي قبله دايمًا، في الدورة كلها.
        for (i in 0 until n) {
            assertTrue("يوم %d زيه زي اليوم اللي بعده".format(i),
                DailyHadith.ofDay(start + i)!!.id != DailyHadith.ofDay(start + i + 1)!!.id)
        }
        DailyHadith.forget()
    }

    /** (ج) اليوم ٤٣ مش بيكرر، وبعد دورة كاملة بيرجع لأول حديث بالظبط. */
    @Test fun afterFullCycle_returnsToTheFirst() {
        DailyHadith.forget()
        DailyHadith.adopt(DailyHadith.parse(sample))
        val n = DailyHadith.count()
        val a = DailyHadith.CYCLE_ANCHOR_DAY
        assertEquals(DailyHadith.all().first().id, DailyHadith.ofDay(a)!!.id)
        assertEquals(DailyHadith.ofDay(a)!!.id, DailyHadith.ofDay(a + n)!!.id)
        assertEquals(DailyHadith.ofDay(a + 1)!!.id, DailyHadith.ofDay(a + n + 1)!!.id)
        // القبل البداية بيلف للورا صح (مش فهرس سالب ولا استثناء).
        val before = DailyHadith.indexFor(a - 1)
        assertTrue(before in 0 until n)
        DailyHadith.forget()
    }

    /** نقطة البداية ثابتة في الكود: نفس اليوم ⇒ نفس الحديث على أي جهاز ومهما اتعاد التثبيت. */
    @Test fun cycleAnchorIsAFixedDayNotNow() {
        assertEquals(20_454, DailyHadith.CYCLE_ANCHOR_DAY)   // ٢٠٢٦-٠١-٠١
        DailyHadith.forget()
        DailyHadith.adopt(DailyHadith.parse(sample))
        assertEquals(0, DailyHadith.indexFor(DailyHadith.CYCLE_ANCHOR_DAY))
        assertEquals(1, DailyHadith.indexFor(DailyHadith.CYCLE_ANCHOR_DAY + 1))
        DailyHadith.forget()
    }

    /** اليوم بيتحسب بتوقيت المستخدم: ٢٢:٣٠ UTC = ٠٠:٣٠ القاهرة ⇒ يوم مختلف. */
    @Test fun todayEpoch_followsTheUserZone() {
        val millis = 1_796_941_800_000L
        val cairo = DailyHadith.todayEpoch(millis, TimeZone.getTimeZone("Africa/Cairo"))
        val utc = DailyHadith.todayEpoch(millis, TimeZone.getTimeZone("UTC"))
        assertEquals(20_798, cairo)
        assertEquals(20_797, utc)
    }

    /** متن الكارت بيتحسب مرة واحدة: ١٠٠ نداء ⇒ نفس النص بالحرف (مش مرة بمتن ومرة بالسند). */
    @Test fun cardBody_isTheSameTextEveryTime() {
        DailyHadith.forget()
        DailyHadith.adopt(DailyHadith.parse(sample))
        val e = DailyHadith.all().first()
        val bodies = (1..100).map { matnCached(e) }.toSet()
        assertEquals(1, bodies.size)
        assertTrue(e.text.contains(bodies.first()))
        DailyHadith.forget()
    }

    /**
     * الكاش بالقياس: ١٠٠ رسم = **حساب واحد** بالعدّاد، وكائن جديد بنفس القيمة (مرجع مختلف)
     * بيدّي نفس النص من غير حساب جديد — المفتاح قيمي مش مرجعي.
     */
    @Test fun cardBody_computedOnceForHundredDraws_andKeyedByValue() {
        DailyHadith.forget()
        DailyHadith.adopt(DailyHadith.parse(sample))
        val e = DailyHadith.all().first()
        val before = matnComputations
        val first = matnCached(e)
        repeat(100) { assertEquals(first, matnCached(e)) }
        assertEquals("١٠٠ رسم لازم يكون حساب واحد", 1, matnComputations - before)

        // نفس القيمة، كائن مختلف (مرجع مختلف): لازم يكون كاش-hit.
        val clone = DailyHadithEntry(e.id, e.book, e.bookTitle, e.kit, e.bab, e.num, e.text,
            e.grade, e.gradeKind, e.gradeBasis, e.source)
        assertTrue("الكائن الجديد لازم يكون كائنًا تاني", clone !== e)
        assertEquals(first, matnCached(clone))
        assertEquals("مرجع مختلف بنفس القيمة مش حساب جديد", 1, matnComputations - before)
        DailyHadith.forget()
    }

}
