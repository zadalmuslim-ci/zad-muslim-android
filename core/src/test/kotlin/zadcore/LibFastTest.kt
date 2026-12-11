package zadcore

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/** المسار السريع: بيرجّع مسار واحد (فهرس أو مسح)، ومبيخلطش، وبيرجّع القسم الصح بمقتطف من النص الأصلي. */
class LibFastTest {

    private fun corpus(): List<DocText> = listOf(
        DocText("olr", "التراجم", 0, "إبراهيم بن علي", "إبراهيم بن علي بن إبراهيم وكان ثقة صالحا. العمري الموصلي، أبو إسحاق."),
        DocText("olr", "التراجم", 1, "زيد بن وهب الجهني الكوفي", "زيد بن وهب الجهني الكوفي، روى عن عمر وعلي، وكان ثقة."),
        DocText("shifa", "الشفا", 2, "القول في عصمة الملائكة", "أجمع المسلمون على أن الملائكة مؤمنون فضلاء، واتفق أئمة المسلمين على ذلك.")
    )

    private fun index(): Pair<SearchIndex, File> {
        val docs = corpus()
        val out = File.createTempFile("libfast", ".bin")
        val tmp = File.createTempFile("libfasttmp", ""); tmp.delete(); tmp.mkdirs()
        SearchIndex.build(docs.iterator(), out, tmp, buckets = 4, sparseStep = 8)
        return SearchIndex.open(out) to out
    }

    @Test fun findsSectionAndSnippetFromSourceText() {
        val (idx, f) = index()
        try {
            val docs = corpus()
            val r = LibFast.search(idx, "زيد بن وهب الجهني", limit = 5) { bk, ord ->
                docs.firstOrNull { it.bookKey == bk && it.ordinal == ord }
                    ?.let { LibSearch.Doc(it.bookName, it.title, it.text.split("\n")) }
            }
            assertEquals("index", r.source)
            assertTrue("لازم نتيجة واحدة على الأقل", r.hits.isNotEmpty())
            assertTrue("المقتطف لازم يطلع من النص الأصلي", r.hits[0].snippet.contains("زيد بن وهب"))
        } finally { idx.close(); f.delete() }
    }

    @Test fun emptyWhenNoTermMatches() {
        val (idx, f) = index()
        try {
            val docs = corpus()
            val r = LibFast.search(idx, "زلزلة اليابان", limit = 5) { bk, ord ->
                docs.firstOrNull { it.bookKey == bk && it.ordinal == ord }
                    ?.let { LibSearch.Doc(it.bookName, it.title, it.text.split("\n")) }
            }
            assertEquals("scan", r.source)
            assertTrue("القايمة لازم تفضل فاضية عشان الشاشة تكمّل بالمسح", r.hits.isEmpty())
        } finally { idx.close(); f.delete() }
    }

    @Test fun neverMixesSources() {
        val (idx, f) = index()
        try {
            val docs = corpus()
            val r = LibFast.search(idx, "إبراهيم", limit = 5) { bk, ord ->
                docs.firstOrNull { it.bookKey == bk && it.ordinal == ord }
                    ?.let { LibSearch.Doc(it.bookName, it.title, it.text.split("\n")) }
            }
            assertEquals("index", r.source)
            assertTrue(r.hits.isNotEmpty())
            // مفيش نتايج مسح متحطّة وسط نتايج الفهرس: كلها من نفس المصدر
            assertTrue(r.hits.all { it.book == "التراجم" || it.book == "الشفا" })
        } finally { idx.close(); f.delete() }
    }
}
