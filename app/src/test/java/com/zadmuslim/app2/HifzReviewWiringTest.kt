/* جميع الحقوق محفوظة — دار حمزة للنشر والتوزيع */
/* © زاد المسلم · 2026 */
package zadcore

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * السلّم متوصل بـ`Hifz.review` الحقيقى — مش بس موجود فى ملف جانبى.
 * كل تست هنا بينادى الدالة الإنتاجية نفسها وبيقيس `due - today`.
 */
class HifzReviewWiringTest {

    private val today = Khatma.toEpochDay(2026, 12, 11)

    private fun fresh(): Hifz.Item = Hifz.newItem(Hifz.Kind.SURAH, "الفاتحة", "١", today)

    private fun gap(item: Hifz.Item, day: Int): Int = item.due - day

    @Test fun productionReviewWalksOneThreeSevenTwentyOneSixty() {
        var item = fresh()
        val gaps = ArrayList<Int>()
        var day = today
        repeat(6) {
            item = Hifz.review(item, Hifz.TOP_GRADE, day)
            gaps.add(gap(item, day))
            day = item.due
        }
        assertEquals(listOf(1, 3, 7, 21, 60, 60), gaps)
    }

    @Test fun aPassingGradeBelowTopStillAdvancesTheLadder() {
        var item = fresh()
        item = Hifz.review(item, 3, today)
        assertEquals(1, gap(item, today))
        val second = Hifz.review(item, 4, item.due)
        assertEquals(3, gap(second, item.due))
    }

    @Test fun oneWrongAnswerAtTheTopGoesBackToTomorrow() {
        var item = fresh()
        var day = today
        repeat(5) {
            item = Hifz.review(item, Hifz.TOP_GRADE, day)
            day = item.due
        }
        assertEquals(60, gap(item, day - 60))
        val failed = Hifz.review(item, Hifz.PASS - 1, day)
        assertEquals(1, failed.due - day)
        assertEquals(0, failed.reps)
        assertEquals(1, failed.lapses)
    }

    @Test fun anOldSixDayRecordSnapsDownToTheThreeDayRung() {
        val old = fresh().copy(interval = 6, reps = 1, due = today)
        val after = Hifz.review(old, Hifz.TOP_GRADE, today)
        assertEquals(3, after.due - today)
    }

    @Test fun aHugeStoredRecordStopsAtTheSixtyDayRungNotAtTheYearCap() {
        // سجل قديم بـ٥٠٠٠ يوم و٤٠ نجاح: السلّم بيسقفه عند ٦٠، فالسقف ٣٦٥ بقى مش بيتلمس أبدًا.
        val old = fresh().copy(interval = 5000, reps = 40, due = today)
        val after = Hifz.review(old, Hifz.TOP_GRADE, today)
        assertEquals(60, after.due - today)
        assertTrue(after.due - today <= Hifz.MAX_INTERVAL_DAYS)
    }
}
