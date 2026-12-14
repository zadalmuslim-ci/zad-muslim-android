/* © زاد المسلم · 2026 */
package com.zadmuslim.app2

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

/**
 * كسر السطور والعدل بالكشيدة وخريطة الصفحات — كله دوال خالصة، فبيتّست من غير جهاز.
 * نصوص الاختبار حروف مباني (ب ب ا) مش نص قرآني.
 */
@RunWith(RobolectricTestRunner::class)
class MushafFlowTest {

    /** عرض كل حرف ١٠، والتطويلة حرف زيه — قياس ثابت عشان النتيجة تبقى محسوبة مش مُقدّرة. */
    private val m10: (String) -> Float = { s: String -> s.length * 10f }

    @Test fun breakLinesNeverSplitsAWord() {
        // «ببٰب» فيها U+0670 — الحرف اللي المحرّك بيكسر عنده. لازم تفضل كلمة واحدة.
        val words = listOf("ببٰب", "بببببببببببب", "بب", "بببببببببببببببببببب", "ببٰب", "ببب")
        val lines = MushafFlow.breakLines(words, 100f, m10)
        val rebuilt = lines.flatMap { r -> words.subList(r.first, r.last + 1) }
        assertEquals("الكلمات اتغيّرت أو اتكررت", words, rebuilt)
        for (r in lines) assertTrue("سطر فاضي", r.last >= r.first)
        // 2026-12-14: كان بيدوّر بالقيمة (`contains(w)`) والقايمة فيها «ببٰب» **مرتين**، فالكلمتين
        // الاتنين بيتحسبوا في نفس العدّ ⇒ ٢ بدل ١ على كود سليم. القياس الصح **بالموضع**: كل موضع
        // في سطر واحد بالظبط. **ده إصلاح تست، مش عطل منتج** — `breakLines` بتقطّع على حدود الكلمات
        // (بترجّع IntRange على المواضع) وما بتقسّمش كلمة أبدًا.
        for (i in words.indices) {
            val hits = lines.count { r -> i in r }
            assertEquals("كلمة اتقسمت على سطرين: موضع " + i + " («" + words[i] + "»)", 1, hits)
        }
    }

    @Test fun everyLineFitsTheWidthOrIsOneLongWord() {
        val words = listOf("بب", "بببب", "بببببب", "بببببببببببببببببببببببب")
        for (r in MushafFlow.breakLines(words, 120f, m10)) {
            val line = words.subList(r.first, r.last + 1).joinToString(" ")
            val one = r.first == r.last
            assertTrue("سطر أطول من العرض: " + line, one || m10(line) <= 120f)
        }
    }

    @Test fun kashidaSitesSkipLettersThatDoNotConnectForward() {
        assertEquals("الكشيدة بعد الألف ممنوعة", emptyList<Int>(), kashidaSites("اب"))
        assertEquals(listOf(1), kashidaSites("بب"))
        assertEquals("الكشيدة بعد الحركة مش قبلها", listOf(2), kashidaSites("بَب"))
        assertEquals(listOf(1, 4), kashidaSites("بب بب"))
        assertEquals("مفيش كشيدة جوه علامة الآية", emptyList<Int>(), kashidaSites("بب" + AYAH_MARK + "١"))
    }

    @Test fun justifyFillsTheLineWithKashida() {
        val delta = MushafFlow.kashidaDelta(m10)
        assertEquals(10f, delta, 0.01f) // design: behavior
        val out = MushafFlow.justify("بب بب", 100f, m10, delta)
        assertEquals("السطر ما اتملاش", 100f, m10(out), 0.01f) // design: behavior
        assertEquals("عدد التطويلات", 5, out.count { it == TATWEEL }) // design: behavior
        assertTrue("الكشيدة غيّرت الكلمات", out.replace(TATWEEL.toString(), "") == "بب بب")
    }

    @Test fun justifyLeavesTheLineAloneWhenTheFontCannotStretch() {
        val line = "بب بب"
        assertEquals("خط مش بيمدّ الكشيدة: ممنوع نفتح فراغات", line, MushafFlow.justify(line, 100f, m10, 0f))
        assertEquals("سطر مليان أصلاً", line, MushafFlow.justify(line, 50f, m10, 10f))
    }

    @Test fun lastLineIsNotJustified() {
        val verses = listOf(PageAyah(1, 1, "بب بب بب بب"), PageAyah(1, 2, "ببب"))
        val lines = MushafFlow.layout(verses, 50f, m10)
        assertTrue("صفحة فاضية", lines.isNotEmpty())
        assertTrue("السطر الأخير اتعدّل", lines.last().text.indexOf(TATWEEL) < 0)
    }

    @Test fun basmalaTakesItsOwnLineWhenASurahStarts() {
        // 2026-12-14 (D-166): `Basmala.text` **متغيّر عام** بيتحدد وقت التشغيل من الأصول، والتست
        // ماكانش بيحدده ⇒ فاضي ⇒ `layout` مابتحطش سطر البسملة ⇒ ١ بدل ٣. **إصلاح تست**، ومعاه
        // ملاحظة منتج: لو الأصل ماقراش، البسملة بتختفي بلا رسالة.
        val before = Basmala.text
        Basmala.text = "بسم الله الرحمن الرحيم"
        try {
            // سورة ٢ آية ١: البسملة سطر لوحدها، وبعدها الآية في سطر جديد.
            val verses = listOf(PageAyah(2, 1, "بب بب"), PageAyah(2, 2, "ببب"))
            val lines = MushafFlow.layout(verses, 1000f, m10)
            assertEquals("عدد السطور", 3, lines.size) // design: behavior
            assertEquals("سطر البسملة", BASMALA, lines[0].text)
            assertTrue("البسملة مش متوسّطة", lines[0].centre)
            assertTrue("الآية التانية مش في سطر لوحدها", !lines[1].centre)
            // سورة ١: البسملة هي الآية الأولى، مفيش سطر زيادة.
            val fatiha = MushafFlow.layout(listOf(PageAyah(1, 1, "بب بب")), 1000f, m10)
            assertEquals("الفاتحة اتزادت فيها بسملة", 1, fatiha.size) // design: behavior
        } finally {
            Basmala.text = before
        }
    }

    @Test fun mapLoadsAndPaginates() {
        MushafMap.clear()
        MushafMap.load("""{"1:1":[1,1,1,1,0],"1:2":[1,1,1,1,0],"2:1":[2,1,1,1,0],"2:2":[2,1,1,1,1]}""")
        assertTrue(MushafMap.isLoaded())
        assertEquals("صفحة الفاتحة", 2, MushafMap.page(1).size) // design: behavior
        assertEquals("صفحة البقرة", 2, MushafMap.page(2).size) // design: behavior
        assertEquals("ترقيم الآية", 2, MushafMap.pageOf(2, 1)) // design: behavior
        assertEquals("الجزء", 1, MushafMap.pageMarks(2)?.juz) // design: behavior
        assertEquals("آيات السجدة", listOf(2), MushafMap.pageMarks(2)?.sajda)
        assertEquals("سور الصفحة", listOf(2), MushafMap.surahsOn(2))
        MushafMap.clear()
    }
}
