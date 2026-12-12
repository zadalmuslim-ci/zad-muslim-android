/* © زاد المسلم · 2026 */
package zadcore

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/**
 * عقد المسار: الفهرس موجود وشغّال ⇒ ZSI1 · فهرس ناقص/تالف ⇒ المحرك البديل، **ومش شاشة فاضية**.
 * الدالة [LibFastRoute.search] هي اللي بتقرر، فالعقد ده بيتست على الـJVM بلا جهاز.
 */
class LibFastRouteTest {

    private val paras = mapOf(
        "olr5#32" to listOf("ع: عبد الله بن يزيد، مولى الأسود المدني"),
        "tqrb1#4216" to listOf("عبد الله بن يزيد أو بن أبي يزيد"),
        "ry12014#2069" to listOf("باب فضل الصلاة على النبي")
    )

    private fun index(dir: File): SearchIndex {
        val docs = paras.entries.mapIndexed { i, e ->
            DocText(e.key.substringBefore('#'), "كتاب", e.key.substringAfter('#').toInt(), e.value[0], e.value[0])
        }
        return SearchIndex.build(docs.iterator(), File(dir, "t.idx"), File(dir, "tmp"), 8, 8, 1, storeTitle = true)
            .let { SearchIndex.open(File(dir, "t.idx")) }
    }

    private fun resolve(bk: String, ord: Int): LibSearch.Doc? =
        paras["$bk#$ord"]?.let { LibSearch.Doc(bk, "قسم", it) }

    @Test fun withAWorkingIndexTheResultsComeFromZsi1() {
        val dir = createTempDir()
        val r = LibFastRoute.search(index(dir), "عبد الله بن يزيد مولى", 5, ::resolve) { "FALLBACK" }
        println("WHY=" + r.why + " SRC=" + r.source + " ROWS=" + r.rows.size + " ALIAS=" + SearchAliases.expand("اختبار"))
        assertEquals("index", r.source)
        assertTrue("مفيش بديل لما الفهرس شغّال", r.fallback == null)
    }

    /** 2026-12-12: الصفوف كانت بتتحسب وتترمي — الـOut كان بيرجّع قايمة فاضية في مسار الفهرس. */
    @Test fun theIndexPathHandsBackTheRowsItFound() {
        val dir = createTempDir()
        val r = LibFastRoute.search(index(dir), "عبد الله بن يزيد مولى", 5, ::resolve) { "FALLBACK" }
        println("WHY=" + r.why + " SRC=" + r.source + " ROWS=" + r.rows.size + " ALIAS=" + SearchAliases.expand("اختبار"))
        assertTrue("مسار الفهرس لازم يرجّع صفوف مش قايمة فاضية", r.rows.isNotEmpty())
        assertTrue(r.rows.any { it.bookKey == "olr5" && it.ordinal == 32 })
    }

    @Test fun aMissingIndexFallsBackInsteadOfReturningNothing() {
        val r = LibFastRoute.search(null, "عبد الله بن يزيد", 5, ::resolve) { "FALLBACK" }
        println("WHY=" + r.why + " SRC=" + r.source + " ROWS=" + r.rows.size + " ALIAS=" + SearchAliases.expand("اختبار"))
        assertEquals("scan", r.source)
        assertEquals("no-index", r.why)
        assertEquals("FALLBACK", r.fallback)
    }

    /**
     * البديل لما الفهرس يرجّع أقل من ٣: لازم يتنادى فعلًا، والصفوف اللي الفهرس لاقاها تفضل معاه —
     * مش نرميها ومش نعرض قايمة ناقصة من غير ما نقول.
     */
    @Test fun aThinIndexResultPullsInTheFallbackAndKeepsItsRows() {
        val dir = createTempDir()
        var called = 0
        val r = LibFastRoute.search(index(dir), "عبد الله بن يزيد مولى", 5, ::resolve, thin = 3) { called++; "FALLBACK" }
        println("WHY=" + r.why + " SRC=" + r.source + " ROWS=" + r.rows.size + " ALIAS=" + SearchAliases.expand("اختبار"))
        assertEquals("index+scan", r.source)
        assertTrue("السبب لازم يقول إن النتايج قليلة: " + r.why, r.why.startsWith("thin:"))
        assertTrue("النتايج أقل من ٣ في التست ده", r.rows.size < 3)
        assertEquals("البديل لازم يتنادى مرة واحدة", 1, called)
        assertTrue("صفوف الفهرس تفضل موجودة", r.rows.isNotEmpty())
        assertEquals("FALLBACK", r.fallback)
    }

    @Test fun aFatIndexResultDoesNotTouchTheFallback() {
        val dir = createTempDir()
        var called = 0
        val r = LibFastRoute.search(index(dir), "عبد الله بن يزيد مولى", 5, ::resolve, thin = 1) { called++; "FALLBACK" }
        println("WHY=" + r.why + " SRC=" + r.source + " ROWS=" + r.rows.size + " ALIAS=" + SearchAliases.expand("اختبار"))
        assertEquals("index", r.source)
        assertEquals("البديل ما يتنداش والفهرس كفاية", 0, called)
        assertTrue(r.fallback == null)
    }

    @Test fun aQueryWithNoHitsFallsBackInsteadOfAnEmptyScreen() {
        val dir = createTempDir()
        val r = LibFastRoute.search(index(dir), "زلزلة اليابان", 5, ::resolve) { "FALLBACK" }
        println("WHY=" + r.why + " SRC=" + r.source + " ROWS=" + r.rows.size + " ALIAS=" + SearchAliases.expand("اختبار"))
        assertEquals("scan", r.source)
        assertEquals("index-empty", r.why)
        assertEquals("FALLBACK", r.fallback)
    }
}
