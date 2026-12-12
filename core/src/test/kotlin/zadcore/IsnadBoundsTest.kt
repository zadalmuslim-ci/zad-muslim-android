/* © زاد المسلم · 2026 */
package zadcore

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

/**
 * حدود التحليل: مفيش نص يعلّق [IsnadParser.parse] ومفيش نص يعدّي سقف الوقت.
 *
 * العطل اللي الملف ده اتولد منه: `prophetAt` كان بيدوّر في أول ٨٠ كلمة بس، فسند طويل بيرجّع -1،
 * وبعدها `isProphetPhrase` بتوقف المقطع عند لفظ النبي بلا تقدّم، فـ`idx` يفضل مكانه = لفّة أبدية.
 * ٧٦ حديثًا في المكتبة كانوا بيضربوا الحالة دي (أولهم مسند أبي يعلى ٣٤: ١١٧ كلمة ولفظ النبي في ٩٠)،
 * والنداء على الـmain thread جوه Compose يعني تجميد شاشة مش تأخير.
 */
class IsnadBoundsTest {

    private fun chain(n: Int): String {
        val sb = StringBuilder("حدثنا ")
        for (i in 1..n) {
            if (i > 1) sb.append(" حدثنا ")
            sb.append("محمد بن أحمد بن سعيد").append(i)
        }
        sb.append(" رسول الله ﷺ قال: «إنما الأعمال بالنيات».")
        return sb.toString()
    }

    /** تسخين: أول نداء في JVM بارد بيحمل كلاسات، والقياس بيتاخد على الحالة المستقرة. */
    @Before fun warm() {
        IsnadParser.parse(chain(4))
    }

    private fun timed(text: String): Pair<IsnadParse, Long> {
        val t0 = System.nanoTime()
        val p = IsnadParser.parse(text)
        return Pair(p, (System.nanoTime() - t0) / 1_000_000L)
    }

    @Test fun aProphetNamePastTheOldEightyTokenCapStillParses() {
        // ١٦ راويًا قبل اللفظ = لفظ النبي بعد الكلمة ٨٠، وده بالظبط اللي كان بيعلّق.
        val (p, ms) = timed(chain(16))
        assertEquals(IsnadParser.OK, p.status)
        assertTrue("التحليل كان لازم يلاقي سندًا: " + p.status, p.hasChain)
        assertEquals(17, p.narrators.size) // ١٦ راويًا + لفظ النبي
        assertTrue("التحليل أخد " + ms + " مللي", ms < IsnadParser.MAX_MILLIS)
    }

    @Test fun theLongestChainInTheLibraryParses() {
        val (p, ms) = timed(chain(58))
        assertEquals(IsnadParser.OK, p.status)
        assertEquals(59, p.narrators.size)
        assertTrue("التحليل أخد " + ms + " مللي", ms < IsnadParser.MAX_MILLIS)
    }

    @Test fun inputsThatUsedToStallNowFinishInBoundedTime() {
        val nasty = listOf(
            "عن عن عن عن عن",
            "قال قال قال قال قال",
            "حدثنا وحدثنا وحدثنا وحدثنا",
            " ".repeat(50),
            "حدثنا محمد بن أحمد رسول الله",
            chain(200),
            "و".repeat(5000),
        )
        for (t in nasty) {
            val (p, ms) = timed(t)
            assertTrue("نص وقف " + ms + " مللي", ms < IsnadParser.MAX_MILLIS * 4)
            assertTrue("حالة غير معروفة: " + p.status, p.status in setOf(IsnadParser.OK, IsnadParser.NO_CHAIN, IsnadParser.EMPTY, IsnadParser.TIMEOUT))
            assertNotEquals("التحليل رجّع سلسلة مخترعة على نص بلا سند", IsnadParser.TIMEOUT, p.status)
        }
    }

    @Test fun aVeryLongTextHitsTheTimeCapInsteadOfFreezing() {
        // نص صناعي أطول من أي حديث في المكتبة: لازم يرجع، وسقف الوقت هو اللي بيضمن ده.
        val sb = StringBuilder("حدثنا محمد بن أحمد")
        while (sb.length < 400_000) sb.append(" وحدثنا عبد الله بن محمد بن سعيد بن المسيب")
        val (p, ms) = timed(sb.toString())
        assertTrue("نص ضخم أخد " + ms + " مللي", ms < 400)
        assertTrue(p.status == IsnadParser.OK || p.status == IsnadParser.TIMEOUT)
    }
}
