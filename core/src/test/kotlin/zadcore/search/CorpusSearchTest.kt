/* جميع الحقوق محفوظة — دار حمزة للنشر والتوزيع */
/* © زاد المسلم · 2026 */
package zadcore.search

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * الترتيب والاستعلام المتعدد على نصوص مزروعة: كل فقرة هنا معروفة، فالنتيجة المتوقّعة مكتوبة بالحرف.
 * الفهرس نفسه ما بيحفظش نص، فالمقتطف بيتقرأ من [CorpusSearch.search] بـ`text` — وده اللي الشاشة بتعمله.
 */
class CorpusSearchTest {

    private class Corpus(lines: List<String>, budget: Long = 8L shl 20) {
        val lines = lines
        val index: CorpusIndex = IndexBuilder(budget).let { b ->
            lines.forEachIndexed { i, l -> b.add(0, 1, 0, i, 0, l.length, ArabicNorm.normalize(l)) }
            b.build()
        }
        val searcher = CorpusSearch(index)
        fun q(query: String, limit: Int = 20) = searcher.search(query, limit) { doc -> lines.getOrNull(doc) }
        fun texts(query: String, limit: Int = 20) = q(query, limit).hits.map { lines[it.doc] }
    }

    @Test fun theParagraphWithMoreOccurrencesRanksFirst() {
        val c = Corpus(listOf("الصلاة الصلاة الصلاة", "الصلاة في المسجد", "الزكاة في المال"))
        val hits = c.q("الصلاة").hits
        assertEquals(2, hits.size)
        assertEquals("الصلاة الصلاة الصلاة", c.lines[hits[0].doc])
        assertTrue("درجة الأول لازم تكون أعلى", hits[0].score > hits[1].score)
    }

    @Test fun aShorterParagraphWinsWhenTheCountIsTheSame() {
        val c = Corpus(
            listOf(
                "الصلاة في المسجد الحرام وفي كل مكان طاهر للمسلم",
                "الصلاة في المسجد",
            )
        )
        val hits = c.q("الصلاة").hits
        assertEquals("الصلاة في المسجد", c.lines[hits[0].doc])
    }

    @Test fun everyTermMustBePresent() {
        val c = Corpus(listOf("الصلاة في المسجد", "الزكاة في المال", "الصلاة والزكاة"))
        val hits = c.q("الصلاة المسجد").hits
        assertEquals(1, hits.size)
        assertEquals("الصلاة في المسجد", c.lines[hits[0].doc])
        assertFalse(c.q("الصلاة المسجد").partial)
    }

    @Test fun noFullMatchFallsBackToPartialWithTheClosest() {
        val c = Corpus(listOf("الصلاة في المسجد", "الصلاة والصيام", "الزكاة في المال"))
        val r = c.q("الصلاة الزكاة الصيام")
        assertTrue("لازم يرجع جزئي", r.partial)
        assertTrue(r.hits.isNotEmpty())
        // أقرب حاجة: الفقرة اللي فيها كلمتين من التلاتة، مش اللي فيها واحدة
        assertEquals(2, r.hits[0].matched)
        assertEquals("الصلاة والصيام", c.lines[r.hits[0].doc])
        assertEquals(emptyList<String>(), r.missing)
    }

    @Test fun aTermThatIsNotInTheIndexIsNamedInTheResult() {
        val c = Corpus(listOf("الصلاة في المسجد"))
        val r = c.q("الصلاة القمر")
        assertTrue(r.partial)
        assertEquals(listOf("القمر"), r.missing)
        assertEquals(1, r.hits.size)
        assertEquals(1, r.hits[0].matched)
    }

    @Test fun aQueryWithNothingInTheIndexReturnsNoHits() {
        val c = Corpus(listOf("الصلاة في المسجد"))
        val r = c.q("القمر")
        assertEquals(0, r.hits.size)
        assertEquals(0, r.total)
        assertEquals(listOf("القمر"), r.missing)
    }

    @Test fun theNormalizationMakesDifferentSpellingsMeet() {
        val c = Corpus(listOf("الصَّلَاةُ في المَسْجِد", "مصطفى بن عبد الله"))
        assertEquals(1, c.q("الصلاة").hits.size)
        assertEquals(1, c.q("مصطفي").hits.size)
        assertEquals(1, c.q("مسجد").hits.size)
    }

    @Test fun snippetCentresOnTheFirstMatchAndHighlightsIt() {
        val long = "باب في الصلاة " + "وذكر الله كثيرا ".repeat(40) + "وأقيمت الصلاة في المسجد"
        val c = Corpus(listOf(long))
        val hit = c.q("المسجد").hits.single()
        assertTrue("المقتطف لازم يكون أقصر من الفقرة", hit.snippet.length < long.length)
        assertTrue("المقتطف لازم يحتوي الكلمة", hit.snippet.contains("المسجد"))
        assertTrue("في كلمة ملوّنة", hit.ranges.isNotEmpty())
        val marked = hit.ranges.map { hit.snippet.substring(it.first, it.last + 1) }
        assertTrue("الكلمة الملوّنة هي المطابقة: $marked", marked.any { ArabicNorm.normalize(it).contains("المسجد") })
    }

    @Test fun theHitCarriesItsPosition() {
        val c = Corpus(listOf("أول سطر", "ثاني سطر فيه المسجد", "ثالث سطر"))
        val hit = c.q("المسجد").hits.single()
        assertEquals(0, hit.book)
        assertEquals(1, hit.volume)
        assertEquals(1, hit.line)
        assertEquals(0, hit.start)
        assertEquals(c.lines[1].length, hit.end)
    }

    @Test fun orderIsStableBetweenTwoIdenticalRuns() {
        val lines = (1..40).map { "الصلاة في المسجد رقم $it" }
        val c = Corpus(lines)
        val a = c.q("الصلاة المسجد").hits.map { it.doc }
        val b = c.q("الصلاة المسجد").hits.map { it.doc }
        assertEquals(a, b)
    }

    @Test fun theLimitIsRespectedButTheTotalIsNot() {
        val lines = (1..50).map { "الصلاة في المسجد رقم $it" }
        val c = Corpus(lines)
        val r = c.q("الصلاة", limit = 5)
        assertEquals(5, r.hits.size)
        assertEquals(50, r.total)
    }

    @Test fun emptyQueryReturnsNothing() {
        val c = Corpus(listOf("الصلاة في المسجد"))
        val r = c.q("   ")
        assertEquals(0, r.hits.size)
        assertEquals(0, r.total)
        assertTrue(r.terms.isEmpty())
    }

    @Test fun theBudgetCapStopsTheIndexAndSaysSo() {
        val lines = (1..2000).map { "الصلاة في المسجد رقم $it وذكر الله كثيرا في كل وقت" }
        val c = Corpus(lines, budget = 65536)
        assertTrue("الفهرس لازم يقول إنه وقف", c.index.capped)
        assertTrue("لازم يكون فهرس جزء مش الكل", c.index.docCount in 1 until lines.size)
        assertTrue(c.index.bytes() > 0)
    }
}
