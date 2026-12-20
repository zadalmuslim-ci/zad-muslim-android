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

    // 2026-12-12: الـfixture كان بيبني الجسم = العنوان بالحرف (e.value[0])، و`isHeadingOnly` بيرمي
    // أي قسم جسمه ≤٨٠ حرف وبيبدأ بعنوانه بلا زيادة — فهو صح بيرميهم، والتستات كانت بتحمر على الفيوتشر.
    // الجسم بقى سطرين زي [LibFastRowsTest]، والعنوان فضل أول سطر.
    private val paras = mapOf(
        "olr5#32" to listOf("197 - ع: عبد الله بن يزيد، مولى الأسود المدني.", "قال أبو حاتم: ثقة."),
        "tqrb1#4216" to listOf("3716 عبد الله بن يزيد أو بن أبي يزيد المعافري.", "ذكره ابن حبان في الثقات."),
        "ry12014#2069" to listOf("باب فضل الصلاة على النبي، عن أبي هريرة.", "رواه مسلم في الصلاة.")
    )

    private fun index(dir: File): SearchIndex {
        val docs = paras.entries.mapIndexed { i, e ->
            DocText(e.key.substringBefore('#'), "كتاب", e.key.substringAfter('#').toInt(), e.value[0], e.value.joinToString(" "))
        }
        return SearchIndex.build(docs.iterator(), File(dir, "t.idx"), File(dir, "tmp"), 8, 8, 1, storeTitle = true)
            .let { SearchIndex.open(File(dir, "t.idx")) }
    }

    private fun resolve(bk: String, ord: Int): LibSearch.Doc? =
        paras["$bk#$ord"]?.let { LibSearch.Doc(bk, "قسم", it) }

    @Test fun withAWorkingIndexTheResultsComeFromZsi1() {
        val dir = createTempDir()
        val r = LibFastRoute.search(index(dir), "عبد الله بن يزيد مولى", 5, ::resolve) { "FALLBACK" }
        assertEquals("index", r.source)
        assertTrue("مفيش بديل لما الفهرس شغّال", r.fallback == null)
    }

    /** 2026-12-12: الصفوف كانت بتتحسب وتترمي — الـOut كان بيرجّع قايمة فاضية في مسار الفهرس. */
    @Test fun theIndexPathHandsBackTheRowsItFound() {
        val dir = createTempDir()
        val r = LibFastRoute.search(index(dir), "عبد الله بن يزيد مولى", 5, ::resolve) { "FALLBACK" }
        assertTrue("مسار الفهرس لازم يرجّع صفوف مش قايمة فاضية", r.rows.isNotEmpty())
        assertTrue(r.rows.any { it.bookKey == "olr5" && it.ordinal == 32 })
    }

    @Test fun aMissingIndexFallsBackInsteadOfReturningNothing() {
        val r = LibFastRoute.search(null, "عبد الله بن يزيد", 5, ::resolve) { "FALLBACK" }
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
        assertEquals("index", r.source)
        assertEquals("البديل ما يتنداش والفهرس كفاية", 0, called)
        assertTrue(r.fallback == null)
    }

    /**
     * كاناري للفلتر نفسه (2026-12-12): قسم عنوانه = جسمه بالحرف لازم **يتم رميه**.
     * لو الفلتر اتشال، الكتاب بيبان فيه أقسام بتفتح على سطر واحد مكرر — والصف ده بيحمي [LibFastRows.isHeadingOnly].
     */
    @Test fun aSectionWhoseBodyIsItsOwnTitleIsDropped() {
        val dir = createTempDir()
        // العنوان «أبواب صلاة الجماعة» والجسم «أبواب صلاة الجماعة #» — نفس مثال olo3#42 المقيس.
        val one = mapOf("olr5#32" to listOf("أبواب صلاة الجماعة", "#"))
        val docs = one.entries.map { e ->
            DocText(e.key.substringBefore('#'), "كتاب", e.key.substringAfter('#').toInt(), e.value[0], e.value.joinToString(" "))
        }
        SearchIndex.build(docs.iterator(), File(dir, "t.idx"), File(dir, "tmp"), 8, 8, 1, storeTitle = true)
        val idx = SearchIndex.open(File(dir, "t.idx"))
        assertTrue("الفلتر لازم يقول عنوان بلا متن",
            LibFastRows.isHeadingOnly("أبواب صلاة الجماعة", "أبواب صلاة الجماعة #"))
        val r = LibFastRoute.search(idx, "أبواب صلاة الجماعة", 5,
            { bk, ord -> one["$bk#$ord"]?.let { LibSearch.Doc(bk, "قسم", it) } }) { "FALLBACK" }
        assertTrue("قسم عنوانه جسمه لازم يتم رميه", r.rows.isEmpty())
        assertEquals("scan", r.source)
        assertEquals("index-empty", r.why)
    }

    /**
     * 2026-12-12: فشل قراءة الفهرس كان بيتبلع في `LibFastRows.rows` ويرجع قايمة فاضية،
     * فالسبب اللي بيطلع للشاشة «index-empty» — يعني «مفيش نتايج» بدل «الفهرس فشل».
     * الفشل لازم يطلع باسمه، والبديل يشتغل معاه.
     */
    @Test fun anIndexReadFailureIsNamedInsteadOfLookingEmpty() {
        val dir = createTempDir()
        val r = LibFastRoute.search(index(dir), "عبد الله بن يزيد مولى", 5,
            { _, _ -> throw IllegalStateException("boom") }) { "FALLBACK" }
        assertEquals("scan", r.source)
        assertTrue("السبب لازم يسمّي الفشل: " + r.why, r.why.startsWith("index-failed:"))
        assertTrue("السبب لازم يحمل اسم الاستثناء: " + r.why, r.why.contains("IllegalStateException"))
        assertEquals("FALLBACK", r.fallback)
    }

    @Test fun aQueryWithNoHitsFallsBackInsteadOfAnEmptyScreen() {
        val dir = createTempDir()
        val r = LibFastRoute.search(index(dir), "زلزلة اليابان", 5, ::resolve) { "FALLBACK" }
        assertEquals("scan", r.source)
        assertEquals("index-empty", r.why)
        assertEquals("FALLBACK", r.fallback)
    }
}
