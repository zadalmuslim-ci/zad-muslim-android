/* جميع الحقوق محفوظة — دار حمزة للنشر والتوزيع */
/* © زاد المسلم · 2026 */
package zadcore

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * سلّم ١ · ٣ · ٧ · ٢١ · ٦٠: كل درجة بتتأكد لوحدها. التستات بتقرا [HifzLadder.STEPS] نفسه، فلو حد
 * غيّر السلّم بيفشل هنا — والرسالة بتقول الدرجة اللي اتغيّرت.
 */
class HifzLadderTest {

    @Test fun everyRungIsOneThreeSevenTwentyOneSixty() {
        assertEquals("درجات السلّم", listOf(1, 3, 7, 21, 60), HifzLadder.STEPS.toList())
        assertEquals("عدد الدرجات", 5, HifzLadder.STEPS.size)
        assertEquals("آخر درجة ٦٠", 60, HifzLadder.STEPS[HifzLadder.TOP_STEP])
    }

    @Test fun aNewItemStartsAtOneDay() {
        assertEquals(1, HifzLadder.daysOf(HifzLadder.FIRST_STEP))
        assertEquals("أول نجاح بينقل للدرجة التانية", 3, HifzLadder.nextDays(HifzLadder.FIRST_STEP, true))
    }

    @Test fun passingWalksTheWholeLadderUpToSixty() {
        var step = HifzLadder.FIRST_STEP
        val seen = ArrayList<Int>()
        repeat(HifzLadder.STEPS.size) {
            step = HifzLadder.onPass(step)
            seen.add(HifzLadder.daysOf(step))
        }
        assertEquals("كل نجاح بيطلع درجة: ٣ ثم ٧ ثم ٢١ ثم ٦٠ ثم ٦٠", listOf(3, 7, 21, 60, 60), seen)
    }

    @Test fun passingAtTheTopRungStaysAtSixty() {
        var step = HifzLadder.TOP_STEP
        repeat(4) { step = HifzLadder.onPass(step) }
        assertEquals("مافيش درجة بعد ٦٠", HifzLadder.TOP_STEP, step)
        assertEquals(60, HifzLadder.daysOf(step))
    }

    @Test fun oneWrongAnswerSendsItBackToOneDay() {
        assertEquals(1, HifzLadder.nextDays(HifzLadder.TOP_STEP, false))
        assertEquals(HifzLadder.FIRST_STEP, HifzLadder.onFail(HifzLadder.TOP_STEP))
    }

    @Test fun failingAtEveryRungGoesBackToOneDay() {
        for (step in 0..HifzLadder.TOP_STEP) {
            assertEquals("الغلط عند درجة $step لازم يرجّع ليوم", 1, HifzLadder.nextDays(step, false))
        }
    }

    @Test fun theIntervalNeverExceedsTheYearCap() {
        for (step in 0..HifzLadder.TOP_STEP) {
            val d = HifzLadder.daysOf(step)
            assertTrue("درجة $step طلعت $d يوم", d in 1..HifzLadder.MAX_INTERVAL_DAYS)
        }
        assertEquals("أطول فاصل ٦٠ يوم، يعني السقف مش بيتلمس أصلًا", 60, HifzLadder.STEPS.max())
    }

    @Test fun aGradeBecomesAPassOrAFailAtTheMark() {
        // نفس حد النجاح المعلن فى Hifz: PASS = 3 من ٠..٥.
        val pass = 3
        val marks = (0..5).map { g -> if (g >= pass) HifzLadder.onPass(0) else HifzLadder.onFail(0) }
        assertEquals("٠ و١ و٢ غلط ⇒ أول درجة", listOf(0, 0, 0, 1, 1, 1), marks)
    }

    @Test fun theStepAndDayMappingsAgreeInBothDirections() {
        for (step in 0..HifzLadder.TOP_STEP) {
            assertEquals("درجة $step", step, HifzLadder.stepOf(HifzLadder.daysOf(step)))
        }
        assertEquals("يوم مش على السلّم بينزل لأقرب درجة تحته", 1, HifzLadder.stepOf(5))
        assertEquals("صفر يوم = أول درجة", 0, HifzLadder.stepOf(0))
        assertEquals("سنة كاملة = آخر درجة", HifzLadder.TOP_STEP, HifzLadder.stepOf(365))
    }

    @Test fun anUnknownStepIsClampedNotThrown() {
        assertEquals(HifzLadder.daysOf(HifzLadder.FIRST_STEP), HifzLadder.daysOf(-7))
        assertEquals(HifzLadder.daysOf(HifzLadder.TOP_STEP), HifzLadder.daysOf(99))
        assertEquals(HifzLadder.TOP_STEP, HifzLadder.onPass(99))
        assertEquals(HifzLadder.FIRST_STEP, HifzLadder.onFail(-3))
    }

    @Test fun sixtyDaysIsReachedFromZeroInFourSuccesses() {
        var step = 0
        var passes = 0
        while (HifzLadder.daysOf(step) < 60 && passes < 20) {
            step = HifzLadder.onPass(step)
            passes++
        }
        assertEquals("٤ نجاحات من أول درجة للـ٦٠ يوم", 4, passes)
        assertEquals(60, HifzLadder.daysOf(step))
    }
}
