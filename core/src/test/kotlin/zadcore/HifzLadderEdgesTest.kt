/* جميع الحقوق محفوظة — دار حمزة للنشر والتوزيع */
/* © زاد المسلم · 2026 */
package zadcore

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * الحالات اللي ما كانتش مغطاة فى [HifzLadderTest]: فواصل قديمة مش على السلّم، درجات بره المدى،
 * الرجوع بعد الغلط، سلوك طويل متكرر، وحد النجاح عند كل درجة مش عند الأولى بس.
 *
 * و`stepFor` هى القاعدة اللي `Hifz.review()` بيقرا بيها سجل قديم: الأعلى بين عدد النجاحات وأقرب
 * درجة للفاصل المخزّن. التستات هنا بتثبت الحالتين اللي بتفرق: سجل فاصله ٦ ونجاحاته صفر، وسجل
 * فاصله يوم ونجاحاته كتير.
 */
class HifzLadderEdgesTest {

    @Test fun theRungsAreStrictlyIncreasingWithNoDuplicates() {
        for (i in 1..HifzLadder.TOP_STEP) {
            assertTrue(
                "الدرجة $i (${HifzLadder.STEPS[i]}) لازم تكون أكبر من ${HifzLadder.STEPS[i - 1]}",
                HifzLadder.STEPS[i] > HifzLadder.STEPS[i - 1]
            )
        }
        assertEquals("مفيش تكرار", HifzLadder.STEPS.size, HifzLadder.STEPS.toSet().size)
    }

    @Test fun storedDaysBetweenRungsSnapDownToTheRungBelow() {
        assertEquals("٢ يوم ⇒ أول درجة", 0, HifzLadder.stepOf(2))
        assertEquals("٦ أيام (الفاصل القديم) ⇒ الدرجة التانية", 1, HifzLadder.stepOf(6))
        assertEquals("١٠ أيام ⇒ ٧", 2, HifzLadder.stepOf(10))
        assertEquals("٢٠ يوم ⇒ ٧", 2, HifzLadder.stepOf(20))
        assertEquals("٣٠ يوم ⇒ ٢١", 3, HifzLadder.stepOf(30))
        assertEquals("٥٩ يوم ⇒ ٢١", 3, HifzLadder.stepOf(59))
        assertEquals("٦١ يوم ⇒ ٦٠", 4, HifzLadder.stepOf(61))
    }

    @Test fun negativeOrHugeStoredDaysAreClamped() {
        assertEquals("فاصل سالب = أول درجة", 0, HifzLadder.stepOf(-1))
        assertEquals(0, HifzLadder.stepOf(-99999))
        assertEquals("فاصل خرافي = آخر درجة", HifzLadder.TOP_STEP, HifzLadder.stepOf(Int.MAX_VALUE))
        assertEquals(0, HifzLadder.stepOf(Int.MIN_VALUE))
    }

    @Test fun anOldRecordWithSixDaysAndNoSuccessesStartsAtTheSecondRung() {
        // ده بالظبط سجل الإنتاج القديم: فاصله ٦ أيام ونجاحاته صفر. لازم يبدأ من درجة ٣ أيام،
        // وأول نجاح ياخده لـ٧ — مش يرجع لأول السلّم.
        val step = HifzLadder.stepFor(successes = 0, storedDays = 6)
        assertEquals(1, step)
        assertEquals("أول نجاح بعد سجل قديم = ٧ أيام", 7, HifzLadder.nextDays(step, true))
        assertEquals("ولو غلط = بكرة", 1, HifzLadder.nextDays(step, false))
    }

    @Test fun manySuccessesWithAShortStoredIntervalKeepTheSuccesses() {
        assertEquals("٤ نجاحات وفاصل يوم ⇒ الدرجة الرابعة", 4, HifzLadder.stepFor(4, 1))
        assertEquals("نجاحات أكتر من السلّم بتتقص", HifzLadder.TOP_STEP, HifzLadder.stepFor(99, 1))
        assertEquals("نجاحات سالبة مش بترجّع لورا", 3, HifzLadder.stepFor(-4, 30))
        assertEquals("صفر وصفر = أول درجة", 0, HifzLadder.stepFor(0, 0))
        assertEquals("فاصل ٣٠٠ يوم ⇒ الدرجة الرابعة", 4, HifzLadder.stepFor(0, 300))
    }

    @Test fun aFailAtTheTopRungIsFollowedByASingleStepOfThree() {
        val afterFail = HifzLadder.onFail(HifzLadder.TOP_STEP)
        assertEquals(1, HifzLadder.daysOf(afterFail))
        assertEquals("الرجوع بعد الغلط درجة واحدة بس، مش قفزة", 3, HifzLadder.nextDays(afterFail, true))
    }

    @Test fun aHundredAlternatingReviewsNeverLeaveTheLadder() {
        var step = HifzLadder.FIRST_STEP
        repeat(100) { i ->
            step = if (i % 3 == 2) HifzLadder.onFail(step) else HifzLadder.onPass(step)
            val d = HifzLadder.daysOf(step)
            assertTrue("خرج عن السلّم عند $i: $d", HifzLadder.STEPS.any { it == d })
            assertTrue("تعدّى أطول درجة: $d", d <= HifzLadder.STEPS.max())
        }
    }

    @Test fun theGradeMarkMapsToPassOrFailAtEveryRungNotOnlyTheFirst() {
        val pass = 3
        for (step in 0..HifzLadder.TOP_STEP) {
            for (g in 0..5) {
                val days = HifzLadder.nextDays(step, g >= pass)
                val expected = if (g >= pass) HifzLadder.daysOf(HifzLadder.onPass(step)) else 1
                assertEquals("درجة $step بتقييم $g", expected, days)
            }
        }
    }

    @Test fun everyRungCanBePassedAndFailedIntoAValidRung() {
        for (step in 0..HifzLadder.TOP_STEP) {
            val up = HifzLadder.onPass(step)
            val down = HifzLadder.onFail(step)
            assertTrue("pass من $step طلع $up", up in 0..HifzLadder.TOP_STEP)
            assertTrue("fail من $step طلع $down", down in 0..HifzLadder.TOP_STEP)
            assertTrue("النجاح ما بينزلش لتحت", up >= step)
            assertEquals("الغلط بيرجّع لأول درجة", HifzLadder.FIRST_STEP, down)
        }
    }
}
