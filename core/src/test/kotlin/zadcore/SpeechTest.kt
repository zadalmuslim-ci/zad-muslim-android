/* جميع الحقوق محفوظة — دار حمزة للنشر والتوزيع */
/* © زاد المسلم · 2026 */
package zadcore

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class SpeechTest {
    @Test fun shortSentencesMergeIntoOnePiece() {
        val p = Speech.pieces("أ. ب. ج")
        assertEquals(1, p.size)
        assertEquals("أ ب ج", p[0].text)
        assertEquals(0, p[0].start)
        assertEquals(7, p[0].end)
    }

    @Test fun pieceOffsetsPointAtTheOriginalWords() {
        val t = "سلام عليكم. كيف حالك"
        val p = Speech.pieces(t)
        assertEquals(1, p.size)
        assertEquals("سلام", t.substring(p[0].start, p[0].start + 4))
        assertEquals("حالك", t.substring(p[0].end - 4, p[0].end))
    }

    @Test fun longTextIsCutOnTheCapAndEveryLetterSurvives() {
        val t = "ا".repeat(800)
        val p = Speech.pieces(t)
        assertEquals(3, p.size)
        assertEquals(380, p[0].text.length)
        assertEquals(380, p[1].start)
        assertEquals(760, p[1].end)
        assertEquals(t, p.joinToString("") { it.text })
        assertTrue(p.all { it.text.length <= Speech.MAX_CHUNK })
    }

    @Test fun chunksKeepTheOldShape() {
        assertTrue(Speech.chunks("").isEmpty())
        assertEquals(listOf("أ ب ج"), Speech.chunks("أ. ب. ج"))
        assertEquals(3, Speech.chunks("ا".repeat(800)).size)
    }

    @Test fun wordAtCoversTheWordUnderTheOffset() {
        assertEquals(2..2, Speech.wordAt("أ ب ج", 2))
        assertEquals(4..6, Speech.wordAt("abc def", 4))
        assertEquals(4..6, Speech.wordAt("abc def", 3))
        assertEquals(4..6, Speech.wordAt("abc def", 6))
        assertNull(Speech.wordAt("   ", 1))
        assertNull(Speech.wordAt("", 0))
    }

    @Test fun anEngineOffsetMapsBackToTheOriginalWord() {
        val para = "الصلاة في المسجد. والزكاة في المال"
        val p = Speech.pieces(para)
        assertEquals(1, p.size)
        val inside = p[0].text.indexOf("المسجد")
        assertTrue(inside > 0)
        val r = Speech.wordAt(p[0].text, inside)!!
        assertEquals("المسجد", p[0].text.substring(r.first, r.last + 1))
        assertEquals("المسجد", para.substring(p[0].start + r.first, p[0].start + r.last + 1))
    }
}
