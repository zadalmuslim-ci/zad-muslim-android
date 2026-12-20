/* جميع الحقوق محفوظة — دار حمزة للنشر والتوزيع */
/* © زاد المسلم · 2026 */
package com.zadmuslim.app2

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import zadcore.Khatma

/** حالة الخطة كما بتوصل للمستخدم: النص والاقتراح، على JVM بلا أندرويد. */
class PlanStatusTest {

    private val today = Khatma.toEpochDay(2026, 12, 11)

    @Before fun reset() {
        HifzStore.forget()
        HifzStore.savePlan(null)
        HifzStore.forget()
    }

    /** هدف بعد [offset] يوم من النهاردة. نافذة ٣٠ يوم = offset ٢٩ (اليوم محسوب). */
    private fun planAt(offset: Int, page: Int = 1, ceiling: Int = 30) {
        HifzStore.savePlan(Khatma.start(today + offset, page, ceiling))
    }

    @Test fun noPlanSaysThereIsNoPlanAndOffersNothing() {
        val v = HifzStore.planView(today)
        assertTrue(v.text.contains("مفيش خطة"))
        assertFalse(v.canApply)
    }

    @Test fun theWardShownIsTheComputedWardNotTheCeiling() {
        planAt(29)
        val v = HifzStore.planView(today)
        // الورد المحسوب ٢١، والسقف ٣٠ — قبل الإصلاح كان النص بيقول «٣٠ صفحة».
        assertTrue("النص لازم يقول ٢١: " + v.text, v.text.contains("٢١ صفحة"))
        assertFalse("النص ما يقولش السقف كأنه الورد: " + v.text, v.text.contains("٣٠ صفحة"))
        assertTrue(v.text.contains("٣٢ دقيقة"))
        // العدّاد بالميلادى: الهدف بعد ٢٩ يوم من النهاردة، فالنص «باقي ٢٩ يوم» مش ٣٠.
        assertTrue("العدّاد: " + v.text, v.text.contains("٢٩ يوم"))
        assertFalse(v.canApply)
    }

    @Test fun aDeadlineOneDayLateIsSaidPlainlyWithASuggestion() {
        planAt(-1)
        val v = HifzStore.planView(today)
        assertTrue("النص: " + v.text, v.text.contains("فات"))
        assertTrue(v.canApply)
        assertEquals(30, v.suggestDays)
        assertEquals(today + 29, v.suggestTargetDay)
    }

    @Test fun aDeadlineThirtyDaysLateNeverShowsSixHundredPages() {
        planAt(-30)
        val v = HifzStore.planView(today)
        assertFalse("ما يعرضش ٦٠٤: " + v.text, v.text.contains("٦٠٤"))
        assertEquals(21, v.suggestPages)
        assertEquals(32, v.suggestMinutes)
        assertTrue(v.text.contains("٢١ صفحة"))
        assertTrue(v.canApply)
    }

    @Test fun aDeadlineAHundredAndEightyDaysLateStillLandsOnAWorkablePlan() {
        planAt(-180)
        val v = HifzStore.planView(today)
        assertTrue(v.canApply)
        assertEquals(21, v.suggestPages)
        assertTrue(HifzStore.applySuggestion(today))
        val after = HifzStore.planView(today)
        assertTrue("بعد الاقتراح: " + after.text, after.text.contains("وردك"))
        assertFalse(after.canApply)
        val saved = HifzStore.loadPlan()
        assertTrue(saved != null)
        assertEquals(today + 29, saved?.targetDay)
    }

    @Test fun aCeilingBelowTheRequiredPaceIsReportedNotHidden() {
        planAt(4)
        val v = HifzStore.planView(today)
        assertTrue("النص: " + v.text, v.text.contains("أكبر من سقفك"))
        assertTrue(v.canApply)
        assertEquals(21, v.suggestPages)
    }

    @Test fun theOneButtonKeepsThePageAndOnlyMovesTheTarget() {
        planAt(-30, page = 201)
        assertTrue(HifzStore.applySuggestion(today))
        val p = HifzStore.loadPlan()
        assertTrue(p != null)
        assertEquals(201, p?.nextPage)
        assertEquals(today + 29, p?.targetDay)
        assertEquals(30, p?.maxDailyPages)
    }

    @Test fun aFinishedKhatmaSaysSoAndOffersNothing() {
        planAt(29, page = Khatma.FINISHED_PAGE)
        val v = HifzStore.planView(today)
        assertTrue(v.text.contains("ختمت المصحف"))
        assertFalse(v.canApply)
    }

    @Test fun aCeilingThatAllowsTheWholeMushafIsAllowedToSayIt() {
        planAt(0, ceiling = Khatma.MAX_DAILY_PAGES)
        val v = HifzStore.planView(today)
        assertTrue("بسقفه هو: " + v.text, v.text.contains("٦٠٤"))
        assertFalse(v.canApply)
    }
}
