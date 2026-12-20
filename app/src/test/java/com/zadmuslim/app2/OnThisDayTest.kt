/* جميع الحقوق محفوظة — دار حمزة للنشر والتوزيع */
/* © زاد المسلم · 2026 */
package com.zadmuslim.app2

import java.io.File
import java.time.LocalDate
import org.junit.Assert.*
import org.junit.Test

/**
 * تست JVM نقي لشاشتين: «حدث في مثل هذا اليوم» و«حقائق إسلامية وتاريخية».
 *
 * مفيش Robolectric ولا أندرويد ولا Context هنا: المحرّك (OnThisDay / DailyFacts) بيفصل النص عن الأندرويد،
 * فالملف ده بيقرا نفس الأصل المشحون من src/main/assets وبيقيس على ٣٦٦ يوم.
 *
 * اللي بيتقاس:
 *  ١) كل يوم في السنة (١..٣٦٦): لو رجع حدث، مفتاحه (يوم/شهر) هو نفسه مفتاح اليوم المطلوب — مفيش حدث بيتسرّب ليوم تاني.
 *  ٢) صفر مدخل بلا مصدر: source و sourceRef غير فاضيين في كل حدث وكل حقيقة.
 *  ٣) صفر تكرار متضارب: مفيش حدثين بنفس اليوم ونفس العنوان، ومفيش نصين متطابقين.
 *  ٤) الاختيار حتمي ومستقر: نفس اليوم بيرجّع نفس الحدث، وترتيب الملف ما بيأثرش على الاختيار.
 *  ٥) التغطية متسجّلة بالرقم في tools/ONTHISDAY_COVERAGE.tsv، والرقم المسجّل = المقيس.
 *  ٦) الأرقام في النصوص عربية (مفيش 0-9 لاتينية).
 */
class OnThisDayTest {
    private val root = File("src/main/assets")
    private val eventsJson by lazy { File(root, "onthisday.json").readText() }
    private val factsJson by lazy { File(root, "facts.json").readText() }

    private fun events(): List<OnThisDay.Entry> = OnThisDay.parse(eventsJson)
    private fun facts(): List<DailyFacts.Fact> = DailyFacts.parse(factsJson)

    private val ascii = Regex("[0-9]")

    @Test fun everyDayOfTheYearKeepsItsOwnKey() {
        val all = events()
        assertTrue("no events parsed from assets/onthisday.json", all.isNotEmpty())
        OnThisDay.forget(); OnThisDay.adopt(all)
        var covered = 0
        var day = LocalDate.of(2024, 1, 1)          // سنة كبيسة: ٣٦٦ يومًا
        for (i in 0 until OnThisDay.TOTAL_DAYS) {
            val e = OnThisDay.pickFor(day)
            if (e != null) {
                covered++
                assertEquals("event '${e.title}' picked for ${day.dayOfMonth}/${day.monthValue} has key ${e.day}/${e.month}",
                    OnThisDay.key(day.dayOfMonth, day.monthValue), OnThisDay.key(e.day, e.month))
            }
            day = day.plusDays(1)
        }
        assertEquals("366 days must be walked", 2025, day.year)
        assertEquals("coverage must equal the number of distinct day/month keys", OnThisDay.coverage(), covered)
        println("OTD_TEST days=${OnThisDay.TOTAL_DAYS} covered=${OnThisDay.coverage()} entries=${all.size}")
    }

    @Test fun everyEntryCarriesASource() {
        val missing = events().filter { it.source.isBlank() || it.sourceRef.isBlank() }
        assertEquals("events with no source: " + missing.map { it.title }, 0, missing.size)
        val fmiss = facts().filter { it.source.isBlank() || it.sourceRef.isBlank() }
        assertEquals("facts with no source: " + fmiss.map { it.title }, 0, fmiss.size)
        println("OTD_TEST facts=${facts().size} sources_ok=${events().size + facts().size}")
    }

    @Test fun noConflictingDuplicates() {
        val all = events()
        val byKeyTitle = all.groupBy { OnThisDay.key(it.day, it.month) to it.title }.filterValues { it.size > 1 }
        assertEquals("same day+title twice: " + byKeyTitle.keys, 0, byKeyTitle.size)
        val byText = all.groupBy { it.text }.filterValues { it.size > 1 }
        assertEquals("identical text twice: " + byText.values.map { it.first().title }, 0, byText.size)
        val f = facts()
        val byFactText = f.groupBy { it.text }.filterValues { it.size > 1 }
        assertEquals("identical fact text twice", 0, byFactText.size)
        val ids = f.map { it.id }
        assertEquals("fact ids must be unique", ids.size, ids.toSet().size)
    }

    @Test fun pickIsDeterministicAndOrderIndependent() {
        val all = events()
        OnThisDay.forget(); OnThisDay.adopt(all)
        val first = ArrayList<String?>()
        var day = LocalDate.of(2026, 1, 1)
        for (i in 0 until OnThisDay.TOTAL_DAYS) { first.add(OnThisDay.pickFor(day)?.title); day = day.plusDays(1) }
        // نفس اليوم مرتين: نفس الحدث
        OnThisDay.forget(); OnThisDay.adopt(all)
        day = LocalDate.of(2026, 1, 1)
        for (i in 0 until OnThisDay.TOTAL_DAYS) {
            assertEquals("not stable on day $i", first[i], OnThisDay.pickFor(day)?.title)
            day = day.plusDays(1)
        }
        // ترتيب الملف مقلوب: نفس النتيجة (الترتيب الداخلي ثابت)
        OnThisDay.forget(); OnThisDay.adopt(all.reversed())
        day = LocalDate.of(2026, 1, 1)
        for (i in 0 until OnThisDay.TOTAL_DAYS) {
            assertEquals("order changed the pick on day $i", first[i], OnThisDay.pickFor(day)?.title)
            day = day.plusDays(1)
        }
        // كل الأيام في نفس المفتاح بتتبدّل بين مدخلاتها بالدور، ومش بتخرج برّه
        for ((k, cands) in all.groupBy { OnThisDay.key(it.day, it.month) }) {
            if (cands.size < 2) continue
            val seen = HashSet<String>()
            day = LocalDate.of(2020, 1, 1)
            for (i in 0 until 40) {
                val e = OnThisDay.pickFor(day)
                if (e != null && OnThisDay.key(e.day, e.month) == k) seen.add(e.title)
                day = day.plusDays(1)
            }
            assertTrue("a day with ${cands.size} events never rotated", seen.size > 1)
        }
        println("OTD_TEST deterministic days=${OnThisDay.TOTAL_DAYS}")
    }

    @Test fun coverageNumberIsRecorded() {
        val all = events()
        OnThisDay.forget(); OnThisDay.adopt(all)
        val recorded = File("../tools/ONTHISDAY_COVERAGE.tsv")
        if (!recorded.isFile) { println("OTD_TEST coverage file absent — skipped"); return }
        val text = recorded.readText()
        fun num(k: String): Int? = Regex("(?m)^" + Regex.escape(k) + "\\s+(\\d+)\\s*$").find(text)?.groupValues?.get(1)?.toInt()
        assertEquals("recorded days_covered != measured", num("days_covered"), OnThisDay.coverage())
        assertEquals("recorded events_total != measured", num("events_total"), all.size)
        assertEquals("recorded facts_total != measured", num("facts_total"), facts().size)
        println("OTD_TEST recorded days=${num("days_covered")} events=${num("events_total")} facts=${num("facts_total")}")
    }

    @Test fun factsPickCyclesThroughEveryFact() {
        val f = facts()
        assertTrue("no facts parsed", f.isNotEmpty())
        DailyFacts.forget(); DailyFacts.adopt(f)
        val start = LocalDate.of(2026, 3, 1)
        val seen = HashSet<Int>()
        for (i in 0 until f.size) seen.add(DailyFacts.pick(start.plusDays(i.toLong()), 0)!!.id)
        assertEquals("every fact must appear within one full cycle", f.size, seen.size)
        // حتمي
        assertEquals(DailyFacts.pick(start, 3)!!.id, DailyFacts.pick(start, 3)!!.id)
        // و«حقيقة أخرى» بتنقل فعلًا لما يكون فيه أكتر من واحدة
        assertNotEquals(DailyFacts.pick(start, 0)!!.id, DailyFacts.pick(start, 1)!!.id)
    }

    @Test fun numbersInTextAreArabic() {
        val bad = events().filter { ascii.containsMatchIn(it.title) || ascii.containsMatchIn(it.text) }.map { it.title } +
                  facts().filter { ascii.containsMatchIn(it.title) || ascii.containsMatchIn(it.text) }.map { it.title }
        assertEquals("Latin digits inside Arabic text: $bad", 0, bad.size)
    }
}
