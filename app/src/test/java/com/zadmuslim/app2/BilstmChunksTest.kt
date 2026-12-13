/* © زاد المسلم · 2026 */
package com.zadmuslim.app2

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * شرط التنفيذ: **مفيش قطعة > ٢٠٠ حرف** بتتغذى لـ`bilstm`.
 *
 * الرقم اللي الحارس ده بيحميه: فقرة ٨٧٤ حرف ⇒ ١٬٦٨٤ ميجا وOOM · نفس النص ≤٢٠٠ ⇒ ١٩٨ ميجا وأسرع ٢٫٣×.
 * الاستهلاك مع مربع الطول، فالقطعة الطويلة مش بطء — دي انهيار.
 */
class BilstmChunksTest {

    private fun paragraph(n: Int): String {
        val unit = "الحمد لله رب العالمين، الرحمن الرحيم. "
        return buildString { while (length < n) append(unit) }.take(n)
    }

    @Test fun theMeasuredCaseIsSplitUnderTheLimit() {
        val p = paragraph(874)
        val pieces = BilstmChunks.split(p)
        assertTrue("فقرة ٨٧٤ لازم تتفسم", pieces.size >= 5)
        for (piece in pieces) assertTrue("قطعة ${piece.length} حرف > ١٩٩", piece.length <= BilstmChunks.MAX)
        assertEquals("أطول قطعة", pieces.maxOf { it.length }, BilstmChunks.longest(p))
    }

    @Test fun noCharacterIsLost() {
        for (n in listOf(1, 198, 199, 200, 874, 5000)) {
            val p = paragraph(n)
            assertEquals("نص $n حرف: التقسيم لازم يرجّع نفس النص بالحرف", p, BilstmChunks.split(p).joinToString(""))
        }
    }

    @Test fun aSingleHugeWordStillGetsCut() {
        val w = "ا".repeat(650)
        val pieces = BilstmChunks.split(w)
        assertTrue("كلمة ٦٥٠ لازم تتفسم", pieces.size >= 4)
        for (piece in pieces) assertTrue(piece.length <= BilstmChunks.MAX)
        assertEquals(w, pieces.joinToString(""))
    }

    @Test fun shortTextIsOnePiece() {
        assertEquals(listOf("نص قصير"), BilstmChunks.split("نص قصير"))
        assertEquals(emptyList<String>(), BilstmChunks.split(""))
    }

    @Test fun theLimitIsOneHundredNinetyNine() {
        assertEquals(199, BilstmChunks.MAX)
        assertTrue("أي رقم أكبر من ١٩٩ بيرجّع الرام للمربع", BilstmChunks.longest(paragraph(1000)) <= 199)
    }
}
