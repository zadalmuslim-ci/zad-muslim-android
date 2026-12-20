/* جميع الحقوق محفوظة — دار حمزة للنشر والتوزيع */
/* © زاد المسلم · 2026 */
package zadcore

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class LibSearchTest {
    private fun doc(book: String, vararg paras: String) = LibSearch.Doc(book, "فصل", paras.toList())

    @Test fun blankQueryHasNoPlan() {
        assertNull(LibSearch.plan(""))
        assertNull(LibSearch.plan("   "))
        assertEquals(listOf("الصلاه"), LibSearch.plan("الصلاة")!!.terms)
    }

    @Test fun diacriticsDoNotStopAMatch() {
        val d = doc("bukhari", "الصَّلَاةُ في المسجد")
        val hits = ArrayList<LibSearch.Hit>()
        assertEquals(1, LibSearch.scan(sequenceOf(d), "الصلاة", 10, onBatch = { hits.addAll(it) }))
        assertEquals(1, hits.size)
        assertTrue("العبارة كاملة لازم تتعلّم", hits[0].phrase)
        assertEquals(0, hits[0].para)
    }

    @Test fun everyTermMustBeInTheParagraph() {
        val d = doc("riyad", "الصلاة في المسجد", "الزكاة في المال")
        val both = ArrayList<LibSearch.Hit>()
        LibSearch.scan(sequenceOf(d), "الصلاة المسجد", 10, onBatch = { both.addAll(it) })
        assertEquals(1, both.size)
        val none = ArrayList<LibSearch.Hit>()
        LibSearch.scan(sequenceOf(d), "الصلاة الزكاة", 10, onBatch = { none.addAll(it) })
        assertTrue("الفقرة اللي فيها كلمة واحدة ما تتطابقش", none.isEmpty())
    }

    @Test fun theParagraphWithTheWholePhraseRanksFirst() {
        val d = doc("muslim", "المسجد والصلاة فيه", "الصلاة المسجد")
        val hits = ArrayList<LibSearch.Hit>()
        LibSearch.scan(sequenceOf(d), "الصلاة المسجد", 10, onBatch = { hits.addAll(it) })
        assertEquals(2, hits.size)
        assertTrue("الأول لازم يكون العبارة الكاملة", hits[0].phrase)
        assertEquals(1, hits[0].para)
        assertFalse(hits[1].phrase)
    }

    @Test fun theLimitAndTheCancelBothStopTheScan() {
        val docs = (1..5).asSequence().map { doc("b$it", "الصلاة في المسجد") }
        val one = ArrayList<LibSearch.Hit>()
        assertEquals(1, LibSearch.scan(docs, "الصلاة", 1, onBatch = { one.addAll(it) }))
        assertEquals(1, one.size)
        assertEquals(0, LibSearch.scan(docs, "الصلاة", 10, isCancelled = { true }))
    }

    @Test fun theSnippetIsTheOriginalTextNotTheNormalisedOne() {
        val para = "قال رسول الله صلى الله عليه وسلم: الصَّلَاةُ نور، والزكاة برهان، والصبر ضياء، ومنازل الناس في الجنة على قدر أعمالهم"
        val d = doc("tirmidhi", para)
        val hits = ArrayList<LibSearch.Hit>()
        LibSearch.scan(sequenceOf(d), "الصلاة", 10, onBatch = { hits.addAll(it) })
        assertEquals(1, hits.size)
        val s = hits[0].snippet
        assertTrue("المقتطف لازم يكون من النص الأصلي بتشكيله: $s", s.contains("الصَّلَاةُ"))
        assertTrue("المقتطف مقطوع من الفقرة نفسها", para.contains(s.replace("…", "").trim()))
    }

    @Test fun emptyParagraphsAreSkipped() {
        val d = doc("b", "", "   ", "الصلاة")
        val hits = ArrayList<LibSearch.Hit>()
        LibSearch.scan(sequenceOf(d), "الصلاة", 10, onBatch = { hits.addAll(it) })
        assertEquals(1, hits.size)
        assertEquals(2, hits[0].para)
    }
}
