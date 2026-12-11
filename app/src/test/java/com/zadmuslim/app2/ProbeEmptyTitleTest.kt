package com.zadmuslim.app2

import org.junit.Assert.assertEquals
import org.junit.Test

/**
 * قسم عنوانه فاضي ميوقفش الشاشة.
 * الـprobe لازم يختار على نص القسم مش على عنوانه، ولو مفيش ولا عنصر عنده نص وعنوان يبقى "" (فشل حقيقي).
 */
class ProbeEmptyTitleTest {

    private data class Row3(val title: String, val text: String, val id: String)

    @Test
    fun firstSectionWithEmptyTitleIsSkipped() {
        val rows = listOf(Row3("", "نص أول", "س"), Row3("عنوان تاني", "نص تاني", "ص"))
        assertEquals("عنوان تاني", rows.probeTitle({ it.text }, { it.title }))
    }

    @Test
    fun firstSectionWithEmptyTextIsSkipped() {
        val rows = listOf(Row3("عنوان أول", " ", "س"), Row3("عنوان تاني", "نص", "ص"))
        assertEquals("عنوان تاني", rows.probeTitle({ it.text }, { it.title }))
    }

    @Test
    fun firstRenderableSectionIsPicked() {
        val rows = listOf(Row3("أ", "نص أ", "س"), Row3("ب", "نص ب", "ص"))
        assertEquals("أ", rows.probeTitle({ it.text }, { it.title }))
    }

    @Test
    fun nothingRenderableReturnsBlankSoTheProbeFails() {
        assertEquals("", emptyList<Row3>().probeTitle({ it.text }, { it.title }))
        assertEquals("", listOf(Row3("", "نص", "س")).probeTitle({ it.text }, { it.title }))
        assertEquals("", listOf(Row3("عنوان", "", "س")).probeTitle({ it.text }, { it.title }))
    }
}
