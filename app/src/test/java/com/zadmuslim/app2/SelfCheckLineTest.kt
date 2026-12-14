/* © زاد المسلم · 2026 */
package com.zadmuslim.app2

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * العدّاد اللي بيسيب سطر في **كل** دورة فحص — ناجحة أو فاشلة.
 *
 * ليه: `MainActivity` كان بيسجّل بس `if (failed > 0)`، فدورة عدّت نضيفة ما كانتش بتسيب أي أثر، و«الفحص
 * اشتغل» كان كلام مش إثبات. الاختبارات دي بتقيس السطر نفسه: الصيغة، وإن `problems=0` بيتكتب صريح،
 * وإن `pages` هو عدد الصفحات اللي مشت فعلًا مش رقم مكتوب في الكود.
 */
class SelfCheckLineTest {

    private fun result(cycles: Int, pages: Int, failed: Int, ms: Long): SelfCheck.Result =
        SelfCheck.Result(cycles, cycles, 0, failed, ms, emptyList(), pages = pages)

    /** الصيغة اللي main طلبها بالحرف: `CHECK startup cycles=1 pages=604 problems=0 ms=<الزمن>`. */
    @Test fun theLineHasTheRequestedShape() {
        assertEquals("startup cycles=1 pages=604 problems=0 ms=812", result(1, 604, 0, 812).checkLine("startup"))
    }

    /** دورة ناجحة مش صمت: `problems=0` مكتوب، مش سطر غايب. */
    @Test fun aCleanRunStillSaysProblemsZero() {
        val line = result(1, 604, 0, 1).checkLine("startup")
        assertTrue("سطر بدورة ناجحة لازم يقول problems=0 صريح: " + line, line.contains("problems=0"))
    }

    /** الزمن جزء من السطر: البند كله عن تكلفة الإقلاع، ورقم بلا زمن ما بيقيسش التكلفة. */
    @Test fun elapsedMillisecondsAreOnTheLine() {
        val line = result(1, 604, 0, 1234).checkLine("startup")
        assertTrue(line, line.contains("ms=1234"))
    }

    /** دورة فاشلة بتحمل عددها. */
    @Test fun aFailingRunCarriesItsProblemCount() {
        val line = result(1, 604, 3, 40).checkLine("startup")
        assertTrue(line, line.contains("problems=3"))
        assertTrue(line, line.contains("ms=40"))
    }

    /** `pages` عدد اللي مشي فعلًا: دورة وقفت عند ٧ ما تقولش ٦٠٤. */
    @Test fun pagesIsWhatWasWalkedNotAConstant() {
        assertTrue(result(1, 7, 0, 5).checkLine("startup").contains("pages=7"))
    }
}
