/* جميع الحقوق محفوظة — دار حمزة للنشر والتوزيع */
/* © زاد المسلم · 2026 */
package com.zadmuslim.app2

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 2026-12-11 (F7): شكل الحالة المحفوظة للوضع الآمن. كل تست بيحمرّ لو الحالة رجعت للذاكرة بس.
 */
class SafeStateTest {
    @Test fun aReasonSurvivesEncodeAndDecode() =
        assertEquals(listOf("توقيع التطبيق غير مطابق"), SafeState.decode(SafeState.encode(listOf("توقيع التطبيق غير مطابق"))))

    @Test fun aReasonWithANewlineStaysOneLine() {
        val text = SafeState.encode(listOf("سبب\nبيحاول يكتب سطر تانى"))
        assertEquals(1, text.split('\n').size)
        assertEquals(listOf("سبب بيحاول يكتب سطر تانى"), SafeState.decode(text))
    }

    @Test fun blankReasonsAreDropped() =
        assertEquals("", SafeState.encode(listOf("", "   ", "\n")))

    @Test fun duplicatesAreWrittenOnce() =
        assertEquals(listOf("سبب"), SafeState.decode(SafeState.encode(listOf("سبب", "سبب"))))

    @Test fun theFileNeverGrowsPastTheCap() {
        val many = (1..20).map { "سبب $it" }
        assertEquals(SafeState.MAX, SafeState.decode(SafeState.encode(many)).size)
    }

    @Test fun aVeryLongReasonIsCut() =
        assertTrue(SafeState.decode(SafeState.encode(listOf("س".repeat(5000))))[0].length <= SafeState.MAX_LEN)

    @Test fun aMissingFileMeansNoState() {
        assertEquals(emptyList<String>(), SafeState.decode(null))
        assertEquals(emptyList<String>(), SafeState.decode(""))
    }

    @Test fun theStateIsKeptOnlyWhenAFreshReasonIsThere() {
        assertTrue(SafeState.keeps(listOf("سبب")))
        assertFalse(SafeState.keeps(emptyList()))
        assertFalse(SafeState.keeps(listOf("  ")))
    }
}
