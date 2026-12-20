package com.zadmuslim.app2

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * G124 (ضم وقت العرض): الضمانات اللي البوابة بتقيسها على البيانات، مقيسة هنا على الدالة نفسها.
 * صفر حرف ناقص — الضم بينقل نصوصًا كاملة، وما بيقصّش.
 */
class OiSectionJoinTest {

    private fun chars(s: String) = s.replace("\n", "").replace(" ", "").length

    private fun allOf(joined: List<OiSectionJoin.Joined>): Int =
        joined.sumOf { chars(it.title) + it.parts.sumOf { p -> chars(p) } }

    private fun allOfRaw(raw: List<Pair<String, String>>): Int =
        raw.sumOf { chars(it.first) + chars(it.second) }

    @Test
    fun `سلسلة عناوين بتتضم لمتنها في قسم واحد`() {
        val raw = listOf(
            "كتاب الطهارة من الحدث" to "",
            "فصل في الوضوء" to "",
            "فنقول إنه اتفق المسلمون على أن الطهارة الشرعية" to "وطهارة من الخبث",
        )
        val j = OiSectionJoin.join(raw)
        assertEquals(1, j.size)
        assertEquals("كتاب الطهارة من الحدث", j[0].title)
        assertEquals(2, j[0].parts.size)
        assertTrue(j[0].text.endsWith("وطهارة من الخبث"))
    }

    @Test
    fun `عنوان طويل بيتعرض كنص مش كعنوان`() {
        val long = "وقد طالعت على هذا التأليف من الكتب مصنفات كثيرة، ومادته من:"
        val raw = listOf(long to "", "دلائل النبوة للبيهقي" to "نص المتن")
        val j = OiSectionJoin.join(raw)
        assertEquals(1, j.size)
        assertEquals("", j[0].title)
        assertEquals(2, j[0].parts.size)
        assertEquals(long, j[0].parts[0])
    }

    @Test
    fun `عنوان في آخر الكتاب بيتعرض لوحده`() {
        val raw = listOf("باب ذكر قحطان" to "")
        val j = OiSectionJoin.join(raw)
        assertEquals(1, j.size)
        assertEquals("باب ذكر قحطان", j[0].title)
        assertTrue(j[0].parts.isEmpty())
    }

    @Test
    fun `الترتيب الأصلي ما بيتقلبش`() {
        val long = "ع".repeat(80)
        val raw = listOf(long to "", "عنوان قصير" to "متن")
        val j = OiSectionJoin.join(raw)
        assertEquals(listOf(long, "عنوان قصير", "متن"), j[0].parts)
        assertEquals("", j[0].title)
    }

    @Test
    fun `قسم بمتن عادي بيفضل قسم واحد زي ما هو`() {
        val raw = listOf("عنوان" to "متن")
        val j = OiSectionJoin.join(raw)
        assertEquals(1, j.size)
        assertEquals("عنوان", j[0].title)
        assertEquals(listOf("متن"), j[0].parts)
    }

    @Test
    fun `صفر حرف ناقص في كل الحالات`() {
        val raw = listOf(
            "بسم الله الرحمن الرحيم" to "",
            "المقدمة" to "",
            "الحمد لله رب العالمين" to "والصلاة والسلام على رسوله",
            "الباب الأول" to "",
            "ع".repeat(70) to "",
            "الفصل" to "متن الفصل",
            "خاتمة" to "",
        )
        val j = OiSectionJoin.join(raw)
        assertEquals(allOfRaw(raw), allOf(j))
        assertEquals(
            "عدد الأقسام قبل = مجموع الأقسام المصدرة",
            raw.size,
            j.sumOf { it.sources.size },
        )
    }

    @Test
    fun `عنوان ومتن فاضيين بيفضلوا فاضيين ومش بيتشالوا`() {
        val raw = listOf("" to "")
        val j = OiSectionJoin.join(raw)
        assertEquals(1, j.size)
        assertEquals("", j[0].title)
        assertEquals(0, allOf(j))
    }

    /** 2026-12-13: ٢٥+ حرف بفاتحة نثر = متن · «و»+رأس = عنوان. التستين بيمنعوا الرجوع. */
    @Test
    fun `عنوان ثلاثين حرفًا بيفتتح ب وكان يتعرض متن`() {
        val t = "وكان ثقة من الحفاظ، مات سنة أربع"
        assertTrue(t.length in 25..59)
        assertTrue(OiSectionJoin.asText(t))
        val j = OiSectionJoin.join(listOf(t to "", "ذكر وفاته" to ""))
        assertEquals("", j[0].title)
        assertTrue(j[0].text.contains("وكان ثقة"))
    }

    @Test
    fun `عنوان ثلاثين حرفًا بيفتتح ب ووفاة يفضل عنوان`() {
        val t = "ووفاة فلان بن فلان سنة أربعين ومائة"
        assertTrue(t.length in 25..59)
        assertFalse(OiSectionJoin.asText(t))
        val j = OiSectionJoin.join(listOf(t to "", "ذكر خبره" to ""))
        assertEquals(t, j[0].title)
    }
}
