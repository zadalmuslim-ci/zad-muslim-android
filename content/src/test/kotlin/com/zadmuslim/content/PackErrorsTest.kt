package com.zadmuslim.content

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** 2026-12-11 (F12): فشل قراءة الباك بقى مسجّل بالاسم والنوع، مش null صامت. */
class PackErrorsTest {
    @Test fun aFailureIsRecordedByNameAndType() {
        PackErrors.clear()
        PackErrors.note("oi_new6/readme.txt", IllegalStateException("short chunk"))
        assertEquals(1, PackErrors.size())
        val why = PackErrors.snapshot().getValue("oi_new6/readme.txt")
        assertTrue("نوع الاستثناء لازم يبان: " + why, why.contains("IllegalStateException"))
        assertTrue("الرسالة لازم تبان: " + why, why.contains("short chunk"))
        PackErrors.clear()
    }

    @Test fun theSamePathIsNotCountedTwice() {
        PackErrors.clear()
        repeat(5) { PackErrors.note("a", "x") }
        assertEquals(1, PackErrors.size())
        PackErrors.clear()
    }

    @Test fun theLogIsCapped() {
        PackErrors.clear()
        repeat(500) { PackErrors.note("p" + it, "e") }
        assertEquals(200, PackErrors.size())
        PackErrors.clear()
    }
}
