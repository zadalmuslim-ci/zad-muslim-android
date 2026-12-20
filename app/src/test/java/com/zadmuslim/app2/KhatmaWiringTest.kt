/* جميع الحقوق محفوظة — دار حمزة للنشر والتوزيع */
/* © زاد المسلم · 2026 */
package zadcore

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * إثبات إن الورد بيتحسب من الهدف كل مرة، مش من رقم مخزّن — على `Khatma` الحقيقى.
 * لو `reschedule` رجعت الرقم المخزّن بدل ما تحسب، التستات دى تفشل.
 */
class KhatmaWiringTest {

    private val today = Khatma.toEpochDay(2026, 12, 11)

    @Test fun theWardComesFromTheTargetNotFromTheStoredCeiling() {
        // نافذة ٣٠ يوم = هدف يوم ٢٩ (اليوم محسوب داخل المدة: daysLeft = target - today + 1)
        val plan = Khatma.start(today + 29, 1, 30)
        val s = Khatma.reschedule(plan, today) as Khatma.State.Planned
        assertEquals(30, s.plan.maxDailyPages)   // السقف زى ما هو
        assertEquals(21, s.portion)              // الورد محسوب: ٦٠٤ ÷ ٣٠
        assertEquals(30, s.daysLeft)
    }

    @Test fun aPlanSavedBeforeThreeMissedDaysComesBackWithTheBiggerWard() {
        val plan = Khatma.start(today + 29, 1, 30)
        assertEquals(21, (Khatma.reschedule(plan, today) as Khatma.State.Planned).portion)
        val later = Khatma.reschedule(plan, today + 3) as Khatma.State.Planned
        assertEquals(27, later.daysLeft)
        assertEquals(23, later.portion)
        assertEquals("الهدف ما بيتغيّرش", today + 29, later.plan.targetDay)
    }

    @Test fun aPassedDeadlineIsReportedWithItsEarliestFinish() {
        val s = Khatma.reschedule(Khatma.start(today - 1, 1, 30), today) as Khatma.State.Impossible
        assertEquals(Khatma.Reason.DEADLINE_PASSED, s.reason)
        assertEquals(21, s.minDays)
        assertEquals(today + 20, s.earliestDay)
    }

    @Test fun aPaceAboveTheCeilingIsReported() {
        val s = Khatma.reschedule(Khatma.start(today + 4, 1, 30), today) as Khatma.State.Impossible
        assertEquals(Khatma.Reason.PACE_ABOVE_CEILING, s.reason)
        assertEquals(21, s.minDays)
    }

    @Test fun aFinishedPlanIsDoneNotImpossible() {
        val s = Khatma.reschedule(Khatma.start(today - 5, Khatma.FINISHED_PAGE, 30), today)
        assertTrue(s is Khatma.State.Done)
    }
}
