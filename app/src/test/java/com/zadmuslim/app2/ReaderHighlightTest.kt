/* © زاد المسلم · 2026 */
package com.zadmuslim.app2

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import zadcore.SentenceSplit

/**
 * تظليل الجملة في قارئ الكتب: الترميز، والمدى، وسلوك «آخر جملة هي اللي بتفضل».
 *
 * **مقيس في JVM:** الترميز بيرجع نفسه · التالف بيرجّع null بدل ما يرمي · المدى بيغطي الجملة الصح.
 * **غير مقيس:** إن الخلفية بتبان على الشاشة — بصري وعلى جهاز.
 */
class ReaderHighlightTest {

    @Test fun encodeAndDecodeRoundTrip() {
        assertEquals("3:10-24", ReaderHighlight.encode(3, 10..24))
        assertEquals(Pair(3, 10..24), ReaderHighlight.decode("3:10-24"))
    }

    @Test fun anEmptyRangeMeansClear() {
        assertEquals("", ReaderHighlight.encode(2, null))
        assertNull(ReaderHighlight.decode(""))
        assertNull(ReaderHighlight.decode("   "))
    }

    @Test fun garbageDecodesToNullInsteadOfThrowing() {
        assertNull(ReaderHighlight.decode("خربان"))
        assertNull(ReaderHighlight.decode("3:"))
        assertNull(ReaderHighlight.decode("3:10"))
        assertNull(ReaderHighlight.decode("-1:0-4"))
        assertNull(ReaderHighlight.decode("3:24-10"))
    }

    @Test fun aNegativeParagraphIsNotStored() {
        assertEquals("", ReaderHighlight.encode(-1, 0..4))
    }

    @Test fun theSentenceRangeCoversTheSentenceUnderTheOffset() {
        val t = "الجملة الأولى هنا. الجملة التانية هناك."
        val r1 = SentenceSplit.rangeAt(t, 2)!!
        assertEquals("الجملة الأولى هنا.", t.substring(r1.first, r1.last + 1))
        val r2 = SentenceSplit.rangeAt(t, 25)!!
        assertEquals("الجملة التانية هناك.", t.substring(r2.first, r2.last + 1))
    }

    @Test fun anOffsetBeyondTheEndFallsInTheLastSentence() {
        val t = "أولى. تانية."
        val r = SentenceSplit.rangeAt(t, 999)!!
        assertEquals("تانية.", t.substring(r.first, r.last + 1))
    }

    @Test fun emptyTextHasNoRange() {
        assertNull(SentenceSplit.rangeAt("", 0))
    }

    @Test fun theLastSentenceInAParagraphWinsSoThereIsNoAccumulation() {
        val a = ReaderHighlight.encode(4, 0..10)
        val b = ReaderHighlight.encode(4, 20..30)
        assertEquals(Pair(4, 20..30), ReaderHighlight.decode(b))
        assertEquals(a, ReaderHighlight.encode(4, 0..10))
    }
}
