/* جميع الحقوق محفوظة — دار حمزة للنشر والتوزيع */
/* © زاد المسلم · 2026 */
package zadcore

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * الورد اليومي لخطة الختمة: الصفحات، الدقايق، وتلات تواريخ هدف مختلفة، وتفويت ٣ أيام.
 * كل رقم محسوب من [KhatmaWard] نفسه، مش محفوظ.
 */
class KhatmaWardTest {

    private val today = 20_600L

    @Test fun theMushafIsSixHundredAndFourPages() {
        assertEquals(604, KhatmaWard.PAGES)
    }

    @Test fun thirtyDaysNeedsTwentyOnePagesADay() {
        assertEquals(30, KhatmaWard.daysLeft(today + 30, today))
        assertEquals("٦٠٤ ÷ ٣٠ = ٢٠٫١ ⇒ ٢١", 21, KhatmaWard.pagesPerDay(0, 30))
        assertEquals("٢١ صفحة × دقيقة ونص ⇒ ٣٢ دقيقة", 32, KhatmaWard.minutesFor(21))
    }

    @Test fun ninetyDaysNeedsSevenPagesADay() {
        assertEquals("٦٠٤ ÷ ٩٠ = ٦٫٧ ⇒ ٧", 7, KhatmaWard.pagesPerDay(0, 90))
        assertEquals("٧ × ١٫٥ = ١٠٫٥ ⇒ ١١ دقيقة", 11, KhatmaWard.minutesFor(7))
    }

    @Test fun aHundredEightyDaysNeedsFourPagesADay() {
        assertEquals("٦٠٤ ÷ ١٨٠ = ٣٫٤ ⇒ ٤", 4, KhatmaWard.pagesPerDay(0, 180))
        assertEquals("٤ × ١٫٥ = ٦ دقايق", 6, KhatmaWard.minutesFor(4))
    }

    @Test fun threeMissedDaysRaiseTheWardAndKeepTheTarget() {
        // هدف ٣٠ يوم: بعد ٣ أيام من غير قراءة فضل ٢٧ يوم.
        val tight = KhatmaWard.afterMissedDays(0, today + 30, today, 3)
        assertEquals(27, tight.daysLeft)
        assertEquals("٦٠٤ ÷ ٢٧ = ٢٢٫٤ ⇒ ٢٣", 23, tight.pagesPerDay)
        assertEquals(35, tight.minutesPerDay)
        // هدف ٩٠ يوم: ٦٠٤ ÷ ٨٧ = ٦٫٩ ⇒ ٧، الورد ما اتغيّرش لكن الأيام قلت.
        val roomy = KhatmaWard.afterMissedDays(0, today + 90, today, 3)
        assertEquals(87, roomy.daysLeft)
        assertEquals(7, roomy.pagesPerDay)
        // ومع تقدّم: صفحة ٢٠٠ وهدف ٩٠ وفوّت ٣ ⇒ ٤٠٤ ÷ ٨٧ = ٤٫٦ ⇒ ٥.
        val part = KhatmaWard.afterMissedDays(200, today + 90, today, 3)
        assertEquals(404, part.leftPages)
        assertEquals(5, part.pagesPerDay)
    }

    @Test fun theWardNeverDropsBelowOnePageWhilePagesRemain() {
        assertEquals("آخر صفحة باقية = صفحة واحدة", 1, KhatmaWard.pagesPerDay(603, 90))
        assertEquals("هدف بعيد جدًا = صفحة واحدة", 1, KhatmaWard.pagesPerDay(0, KhatmaWard.MAX_DAYS_AHEAD.toInt()))
    }

    @Test fun aFinishedKhatmaNeedsNoWard() {
        val p = KhatmaWard.plan(604, today + 30, today)
        assertTrue("خلص", p.done)
        assertEquals(0, p.pagesPerDay)
        assertEquals(0, p.minutesPerDay)
        assertEquals(0, p.leftPages)
        assertFalse("لسه فيه صفحات", KhatmaWard.plan(603, today + 30, today).done)
    }

    @Test fun sillyInputsStillGiveAWard() {
        assertEquals("هدف فات = يوم واحد", 1, KhatmaWard.daysLeft(today - 50, today))
        assertEquals("كل المصحف فى يوم", 604, KhatmaWard.pagesPerDay(0, 1))
        assertEquals("صفحة سالبة بتتعامل كصفر", 604, KhatmaWard.pagesPerDay(-20, 1))
        assertEquals("صفحة فوق المصحف = مفيش ورد", 0, KhatmaWard.pagesPerDay(9000, 30))
        assertEquals("وقت صفحة صفر بيتقيّد على عُشر دقيقة", 3, KhatmaWard.minutesFor(21, 0))
        assertEquals("وقت صفحة خرافي بيتقص على ٦٠ دقيقة", 1260, KhatmaWard.minutesFor(21, 99999))
    }

    @Test fun recomputingTheSamePlanTwiceGivesTheSameNumbers() {
        val a = KhatmaWard.plan(200, today + 90, today)
        val b = KhatmaWard.plan(200, today + 90, today)
        assertEquals(a, b)
        assertEquals(5, a.pagesPerDay)
        assertEquals(8, a.minutesPerDay)
    }

    @Test fun theFinishDateFollowsTheWardNotTheTarget() {
        assertEquals("١٠ صفحات × ٦١ يوم = ٦٠٤", today + 61, KhatmaWard.finishDay(0, 10, today))
        assertEquals("ورد ٢١ صفحة يخلص بعد ٢٩ يوم", today + 29, KhatmaWard.finishDay(0, 21, today))
        assertEquals("خلص خلاص = النهاردة", today, KhatmaWard.finishDay(604, 10, today))
        assertEquals("ورد صفر بيتعامل كصفحة", today + 604, KhatmaWard.finishDay(0, 0, today))
    }
}
