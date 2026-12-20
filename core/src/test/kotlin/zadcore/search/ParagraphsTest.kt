/* جميع الحقوق محفوظة — دار حمزة للنشر والتوزيع */
/* © زاد المسلم · 2026 */
package zadcore.search

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * التقطيع: الفقرة = سطر القارئ. الأرقام هنا هي اللي بتخلي «الضغط على النتيجة» يفتح المكان الصح،
 * فأي غلط في الترقيم معناه نتيجة بتودّي المستخدم لسطر تاني.
 */
class ParagraphsTest {

    private fun texts(text: String, max: Int = Paragraphs.MAX_CHUNK): List<String> =
        Paragraphs.split(text, max).map { text.substring(it.start, it.end) }

    @Test fun eachLineIsAParagraph() {
        val text = "السطر الأول\nالسطر الثاني\nالسطر الثالث"
        val chunks = Paragraphs.split(text)
        assertEquals(3, chunks.size)
        assertEquals(listOf(0, 1, 2), chunks.map { it.line })
        assertEquals(listOf("السطر الأول", "السطر الثاني", "السطر الثالث"), texts(text))
    }

    @Test fun blankLinesAreSkippedButLineNumbersStay() {
        val text = "أول\n\n\nرابع\n  \nسادس"
        val chunks = Paragraphs.split(text)
        assertEquals(3, chunks.size)
        // الأرقام مطابقة لـ text.split("\n"): أول=0، رابع=3، سادس=5
        assertEquals(listOf(0, 3, 5), chunks.map { it.line })
        assertEquals(listOf("أول", "رابع", "سادس"), texts(text))
    }

    @Test fun offsetsPointAtTheTrimmedText() {
        val text = "   كلام مضبوط   "
        val c = Paragraphs.split(text).single()
        assertEquals("كلام مضبوط", text.substring(c.start, c.end))
    }

    @Test fun veryShortLinesAreNotIndexed() {
        assertEquals(0, Paragraphs.split("—").size)
        assertEquals(0, Paragraphs.split("  \n ").size)
        assertEquals(1, Paragraphs.split("لا").size)
    }

    @Test fun aLongLineIsSplitIntoWindowsOnWordBoundaries() {
        val word = "كلمة"
        val line = (1..400).joinToString(" ") { "$word$it" }
        val chunks = Paragraphs.split(line, 100)
        assertTrue("السطر الطويل لازم يتقطّع", chunks.size > 1)
        for (c in chunks) {
            assertTrue("مقطع أطول من الحد: ${c.length}", c.length <= 100)
            assertEquals(0, c.line)
            val piece = line.substring(c.start, c.end)
            assertTrue("المقطع بيبدأ بمسافة", !piece.startsWith(" "))
            assertTrue("المقطع بينتهي بمسافة", !piece.endsWith(" "))
            assertTrue("المقطع فاضي", piece.isNotEmpty())
        }
        // التغطية: كل كلمة في السطر ظهرت في مقطع واحد بالظبط
        val joined = chunks.joinToString(" ") { line.substring(it.start, it.end) }
        for (i in 1..400) assertTrue("الكلمة $word$i ضاعت", joined.contains("$word$i"))
    }

    @Test fun aSingleHugeWordIsCutAtTheLimitNotDropped() {
        val line = "ا".repeat(300)
        val chunks = Paragraphs.split(line, 100)
        assertEquals(3, chunks.size)
        assertEquals(300, chunks.sumOf { it.length })
    }

    @Test fun chunksNeverOverlapOrGoBackwards() {
        val text = (1..50).joinToString("\n") { "سطر رقم $it فيه كلام كتير شوية" }
        var lastEnd = -1
        var lastLine = -1
        for (c in Paragraphs.split(text)) {
            assertTrue("ترتيب السطر", c.line >= lastLine)
            if (c.line == lastLine) assertTrue("تراكب داخل نفس السطر", c.start >= lastEnd)
            assertTrue("مقطع سالب", c.end > c.start)
            lastEnd = c.end
            lastLine = c.line
        }
    }
}
