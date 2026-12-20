/* © زاد المسلم · 2026 */
package com.zadmuslim.app2

import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import zadcore.DeathYears
import zadcore.Json

/**
 * تغطية سنة الوفاة على تقريب التهذيب المشحون — قياس مش وعد.
 *
 * اللي بيتقاس: كام ترجمة من ٦٬٤٧٨ فيها سنة مقروءة، وكام تقريبية، وكام فيها عبارة سنة ما اتحلّتش، وكام ما فيهاش سنة.
 * والبوابة الحاكمة: **صفر سنة بلا عبارة من المصدر** — كل رقم معروض وراه نصّ المصنف.
 */
class DeathYearCorpusTest {

    private class Entry(val num: Int, val title: String, val body: String)

    private fun entries(): List<Entry> {
        val dir = File("src/main/assets/vol/data/dp")
        val out = ArrayList<Entry>()
        for (i in 1..3) {
            val f = File(dir, "rijal_taqrib_$i.js")
            val js = f.readText()
            val root = Json(js.substring(js.indexOf('{'))).parsePrefix() as Map<*, *>
            for (sec in (root["secs"] as List<*>)) {
                val a = sec as? List<*> ?: continue
                if (a.size < 2) continue
                val title = (a[0] as? String)?.trim() ?: continue
                val body = (a[1] as? String) ?: ""
                var j = 0
                while (j < title.length && (title[j] in '0'..'9' || title[j] in '٠'..'٩')) j++
                if (j == 0) continue
                val num = title.substring(0, j).map { if (it in '0'..'9') it - '0' else it - '٠' }.joinToString("").toIntOrNull() ?: continue
                if (num <= 0) continue
                out.add(Entry(num, title.substring(j).trim(), body))
            }
        }
        return out
    }

    @Test fun everyEntryIsClassifiedAndEveryYearCarriesItsSourcePhrase() {
        val es = entries()
        assertEquals(6478, es.size)  // ٦٬٤٧٨ ترجمة مرقّمة في المصدر؛ ٥٬٩٨٦ اسمًا مختلفًا بعد شيل المكرر
        var exact = 0
        var approx = 0
        var unparsed = 0
        var absent = 0
        var invented = 0
        for (e in es) {
            val d = DeathYears.of(e.title, e.body)
            when (d.status) {
                DeathYears.EXACT -> exact++
                DeathYears.APPROX -> approx++
                DeathYears.UNPARSED -> unparsed++
                DeathYears.ABSENT -> absent++
                else -> throw AssertionError("حالة غير معروفة: " + d.status)
            }
            if (d.status == DeathYears.EXACT || d.status == DeathYears.APPROX || d.status == DeathYears.UNPARSED) {
                val phrase = d.phrase
                if (phrase == null || !(e.title + " " + e.body).contains(phrase)) invented++
            }
            if (d.status == DeathYears.EXACT) {
                assertTrue("سنة بره المدى: " + d.year, d.year!! in DeathYears.MIN_YEAR..DeathYears.MAX_YEAR)
            }
            if (d.status == DeathYears.APPROX || d.status == DeathYears.UNPARSED) {
                assertEquals("سنة معروضة بلا قراءة: " + e.num, null, d.year)
            }
        }
        println("DEATH_YEAR entries=" + es.size + " exact=" + exact + " approx=" + approx +
            " unparsed=" + unparsed + " absent=" + absent + " phrase_not_from_source=" + invented)
        assertEquals("عبارة سنة مش من المصدر", 0, invented)
        assertEquals(es.size, exact + approx + unparsed + absent)
        assertTrue("التغطية نزلت: " + exact, exact >= 1500)
    }
}
