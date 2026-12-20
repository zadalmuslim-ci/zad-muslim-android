/* جميع الحقوق محفوظة — دار حمزة للنشر والتوزيع */
/* © زاد المسلم · 2026 */
package zadcore

import java.time.LocalDate
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * خطة الختمة — اختبارات JVM نقية على [Khatma].
 *
 * أهم اختبار هنا مش مثال، ده **مسح كامل**: كل تركيبة (متبقي × أيام باقية) بتتأكد إن الخطة لو قالت
 * «ممكن» فالختام مش بعد الهدف أبدًا، وإن الورد × الأيام بيغطي المتبقي. الخطة اللي بتوعد بتاريخ مستحيل
 * أسوأ من «مستحيل».
 *
 * والتواريخ بتتقارن بـ`java.time.LocalDate` كمرجع مستقل، على مدى سنين، فالحساب المدني مش بيتختبر بنفسه.
 */
class KhatmaPlanTest {

    private fun day(y: Int, m: Int, d: Int): Int = LocalDate.of(y, m, d).toEpochDay().toInt()

    private fun dateOf(epochDay: Int): LocalDate = LocalDate.ofEpochDay(epochDay.toLong())

    // ---------------------------------------------------------------- الحساب الأساسي

    @Test fun thePortionIsCeilingDivisionOfWhatIsLeft() {
        val today = day(2026, 12, 11)
        // بسقف ٢٠ صفحة، ٦٠٤ صفحة في ٣٠ يومًا مستحيلة (٢١ مطلوبة) — والحالة دي ليها اختبار لوحده تحت.
        val plan = Khatma.start(targetDay = today + 29, maxDailyPages = Khatma.MAX_DAILY_PAGES)
        val s = Khatma.reschedule(plan, today)
        assertTrue("expected a plan, got " + s.javaClass.simpleName, s is Khatma.State.Planned)
        s as Khatma.State.Planned
        assertEquals(30, s.daysLeft)
        assertEquals(604, s.remaining)
        assertEquals(21, s.portion)                                  // ⌈٦٠٤ ÷ ٣٠⌉
        assertEquals(0, s.progressPercent)
        assertTrue("finish " + s.finishDay + " after target " + plan.targetDay, s.finishDay <= plan.targetDay)
    }

    @Test fun theDefaultCeilingRefusesToPromiseTheWholeMushafInTwentyDays() {
        val today = day(2026, 12, 11)
        // ٦٠٤ ÷ ٢٠ = ٣١ صفحة في اليوم، أكبر من السقف الافتراضي ٣٠ ⇒ الحالة الصريحة، وأقل مدة ٢١ يومًا.
        val s = Khatma.reschedule(Khatma.start(targetDay = today + 19), today)
        assertTrue("٢١ يومًا لازمين بالسقف الافتراضي، فما ينفعش خطة", s is Khatma.State.Impossible)
        s as Khatma.State.Impossible
        assertEquals(Khatma.Reason.PACE_ABOVE_CEILING, s.reason)
        assertEquals(21, s.minDays)
        assertEquals(today + 20, s.earliestDay)
    }

    @Test fun aMonthLongKhatmaIsPlannedAtTheDefaultCeiling() {
        val today = day(2026, 12, 11)
        val s = Khatma.reschedule(Khatma.start(targetDay = today + 29), today)
        assertTrue("ختمة الشهر لازم تكون ممكنة بالسقف الافتراضي", s is Khatma.State.Planned)
        s as Khatma.State.Planned
        assertEquals(21, s.portion)
    }

    @Test fun aPlanWithNothingLeftIsDoneNotPlanned() {
        val today = 1000
        val s = Khatma.reschedule(Khatma.start(today + 10, nextPage = Khatma.FINISHED_PAGE), today)
        assertTrue("expected Done, got " + s.javaClass.simpleName, s is Khatma.State.Done)
    }

    @Test fun rescheduleDoesNotMutateThePlan() {
        val today = 500
        val plan = Khatma.start(today + 40, nextPage = 100, maxDailyPages = 30)
        Khatma.reschedule(plan, today)
        assertEquals(today + 40, plan.targetDay)
        assertEquals(100, plan.nextPage)
        assertEquals(30, plan.maxDailyPages)
    }

    @Test fun samePlanAndSameDayGiveTheSameNumbers() {
        val today = 700
        val p = Khatma.start(today + 17, nextPage = 301)
        val a = Khatma.reschedule(p, today) as Khatma.State.Planned
        val b = Khatma.reschedule(p, today) as Khatma.State.Planned
        assertEquals(a.portion, b.portion)
        assertEquals(a.finishDay, b.finishDay)
        assertEquals(a.daysLeft, b.daysLeft)
    }

    // ---------------------------------------------------------------- المسح الكامل: الصدق

    @Test fun aPlannedFinishIsNeverAfterTheTarget() {
        var checked = 0
        for (remaining in 1..Khatma.TOTAL_PAGES) {
            val nextPage = Khatma.FINISHED_PAGE - remaining
            for (daysLeft in 1..400) {
                val today = 20000
                val plan = Khatma.start(targetDay = today + daysLeft - 1, nextPage = nextPage, maxDailyPages = Khatma.MAX_DAILY_PAGES)
                when (val s = Khatma.reschedule(plan, today)) {
                    is Khatma.State.Planned -> {
                        assertTrue(
                            "remaining=$remaining daysLeft=$daysLeft portion=${s.portion} finish=${s.finishDay} target=${plan.targetDay}",
                            s.finishDay <= plan.targetDay,
                        )
                        assertTrue(
                            "the portion does not cover the remaining pages: remaining=$remaining daysLeft=$daysLeft portion=${s.portion}",
                            s.portion.toLong() * daysLeft >= remaining,
                        )
                        assertTrue("portion is zero for remaining=$remaining", s.portion >= 1)
                        assertEquals("daysLeft mismatch", daysLeft, s.daysLeft)
                        assertEquals("remaining mismatch", remaining, s.remaining)
                        checked++
                    }
                    is Khatma.State.Impossible -> {
                        // مستحيل معناها ورد أكبر من السقف فعلًا، مش مجرد تاريخ قريب.
                        assertTrue(
                            "impossible without a reason: remaining=$remaining daysLeft=$daysLeft",
                            Khatma.ceilDiv(remaining, daysLeft) > Khatma.MAX_DAILY_PAGES,
                        )
                    }
                    is Khatma.State.Done -> throw AssertionError("done with remaining=$remaining")
                }
            }
        }
        assertTrue("the sweep checked nothing", checked > 100000)
    }

    @Test fun readingThePortionEveryDayFinishesOnOrBeforeTheTarget() {
        // محاكاة حقيقية: المستخدم بيقرا الورد كل يوم بالظبط. لازم يوصل لآخر صفحة في الهدف أو قبله.
        for (days in listOf(1, 7, 30, 90, 365)) {
            val today = day(2026, 12, 11)
            val target = today + days - 1
            var plan = Khatma.start(targetDay = target, maxDailyPages = Khatma.MAX_DAILY_PAGES)
            var d = today
            var days = 0
            while (true) {
                when (val s = Khatma.reschedule(plan, d)) {
                    is Khatma.State.Done -> break
                    is Khatma.State.Planned -> {
                        plan = Khatma.advance(plan, s.portion)
                        days++
                    }
                    is Khatma.State.Impossible -> throw AssertionError("impossible at day $d: " + s.reason)
                }
                d++
                assertTrue("the simulation ran past the target by " + (d - target) + " days", d <= target + 1)
            }
            assertTrue("$days days finished after the target", d <= target + 1)
            // d بقى اليوم اللي بعد آخر قراءة، فآخر يوم قراءة لازم يكون الهدف نفسه.
            assertEquals("the plan must finish on the target day itself", target, d - 1)
            assertEquals("page count", Khatma.FINISHED_PAGE, plan.nextPage)
        }
    }

    // ---------------------------------------------------------------- تفويت الأيام

    @Test fun missingDaysRaisesThePortionAndKeepsTheTarget() {
        val today = day(2026, 12, 11)
        val plan = Khatma.start(targetDay = today + 29, maxDailyPages = Khatma.MAX_DAILY_PAGES)
        val first = Khatma.reschedule(plan, today) as Khatma.State.Planned
        val afterFiveDays = Khatma.reschedule(plan, today + 5) as Khatma.State.Planned
        assertEquals("the target must not move", plan.targetDay, afterFiveDays.plan.targetDay)
        assertTrue("the portion must grow after five missed days", afterFiveDays.portion > first.portion)
        assertEquals("nothing was read, so the remaining must be the same", first.remaining, afterFiveDays.remaining)
        assertEquals(25, afterFiveDays.daysLeft)
        assertEquals(25, Khatma.ceilDiv(afterFiveDays.remaining, afterFiveDays.portion))
    }

    @Test fun thePortionAfterMissedDaysStillFitsTheTarget() {
        val today = day(2026, 12, 11)
        val plan = Khatma.start(targetDay = today + 29, maxDailyPages = Khatma.MAX_DAILY_PAGES)
        for (missed in 1..29) {
            val s = Khatma.reschedule(plan, today + missed)
            assertTrue("missed=$missed must still be planned", s is Khatma.State.Planned)
            s as Khatma.State.Planned
            assertTrue("missed=$missed finish after target", s.finishDay <= plan.targetDay)
            assertTrue("missed=$missed portion", s.portion.toLong() * s.daysLeft >= s.remaining)
        }
        // اليوم اللي الهدف فيه نفسه: باقي يوم واحد و٦٠٤ صفحات ⇒ مستحيل بالسقف الافتراضي.
        val last = Khatma.reschedule(plan, today + 30)
        assertTrue(last is Khatma.State.Impossible)
    }

    @Test fun aFastReaderWhoReadsAheadFinishesEarlier() {
        val today = 30000
        val plan = Khatma.start(targetDay = today + 59)
        val ahead = Khatma.advance(plan, 300)
        val s = Khatma.reschedule(ahead, today) as Khatma.State.Planned
        assertEquals(304, s.remaining)
        assertTrue("reading ahead must not push the finish past the target", s.finishDay <= plan.targetDay)
        assertEquals(49, s.progressPercent)   // ٣٠٠ من ٦٠٤ = ٤٩٫٦٪ مقصوصة لتحت
    }

    // ---------------------------------------------------------------- الحالات المستحيلة

    @Test fun aTargetInThePastIsImpossibleWithTheMinimumDays() {
        val today = day(2026, 12, 11)
        val plan = Khatma.start(targetDay = today - 3, nextPage = 1, maxDailyPages = 20)
        val s = Khatma.reschedule(plan, today)
        assertTrue(s is Khatma.State.Impossible)
        s as Khatma.State.Impossible
        assertEquals(Khatma.Reason.DEADLINE_PASSED, s.reason)
        assertEquals(604, s.remaining)
        assertEquals(31, s.minDays)                       // ⌈٦٠٤ ÷ ٢٠⌉
        assertEquals(today + 30, s.earliestDay)
        assertTrue(s.earliestDay > plan.targetDay)
    }

    @Test fun aWholeMushafOnTheLastDayIsImpossibleAtTheDefaultCeiling() {
        val today = day(2026, 12, 11)
        val plan = Khatma.start(targetDay = today)        // الهدف النهاردة
        val s = Khatma.reschedule(plan, today)
        assertTrue(s is Khatma.State.Impossible)
        s as Khatma.State.Impossible
        assertEquals(Khatma.Reason.PACE_ABOVE_CEILING, s.reason)
        assertEquals(21, s.minDays)
    }

    @Test fun aHigherCeilingCanTurnImpossibleIntoPossible() {
        val today = 40000
        val tight = Khatma.start(targetDay = today, maxDailyPages = 20)
        assertTrue(Khatma.reschedule(tight, today) is Khatma.State.Impossible)
        val generous = Khatma.start(targetDay = today, maxDailyPages = Khatma.TOTAL_PAGES)
        val s = Khatma.reschedule(generous, today)
        assertTrue(s is Khatma.State.Planned)
        s as Khatma.State.Planned
        assertEquals(Khatma.TOTAL_PAGES, s.portion)
        assertEquals(today, s.finishDay)
    }

    @Test fun theCeilingIsClampedIntoTheAllowedRange() {
        assertEquals(1, Khatma.start(0, maxDailyPages = 0).maxDailyPages)
        assertEquals(1, Khatma.start(0, maxDailyPages = -5).maxDailyPages)
        assertEquals(Khatma.MAX_DAILY_PAGES, Khatma.start(0, maxDailyPages = 9999).maxDailyPages)
    }

    // ---------------------------------------------------------------- الموضع والتقدم

    @Test fun advanceClampsAtTheEndAndIgnoresNonPositive() {
        val p = Khatma.start(1000, nextPage = 600)
        assertEquals(Khatma.FINISHED_PAGE, Khatma.advance(p, 50).nextPage)
        assertEquals(600, Khatma.advance(p, 0).nextPage)
        assertEquals(600, Khatma.advance(p, -10).nextPage)
        assertEquals(605, Khatma.FINISHED_PAGE)
        assertEquals(0, Khatma.advance(Khatma.start(1000, nextPage = 605), 5).remaining)
    }

    @Test fun moveToKeepsThePositionInsideTheMushaf() {
        val p = Khatma.start(1000)
        assertEquals(1, Khatma.moveTo(p, 0).nextPage)
        assertEquals(605, Khatma.moveTo(p, 9000).nextPage)
        assertEquals(200, Khatma.moveTo(p, 200).nextPage)
    }

    @Test fun progressIsWholePercentRoundedDown() {
        assertEquals(0, Khatma.start(0, nextPage = 1).progressPercent)
        assertEquals(50, Khatma.start(0, nextPage = 303).progressPercent)
        assertEquals(99, Khatma.start(0, nextPage = 604).progressPercent)
        assertEquals(100, Khatma.start(0, nextPage = 605).progressPercent)
        assertEquals(604, Khatma.start(0, nextPage = 1).remaining)
        assertEquals(0, Khatma.start(0, nextPage = 605).remaining)
    }

    @Test fun juzOfTurnsPagesIntoJuz() {
        assertEquals(20 / (Khatma.TOTAL_PAGES.toDouble() / 30), Khatma.juzOf(20), 1e-9)
        assertEquals(30.0, Khatma.juzOf(Khatma.TOTAL_PAGES), 1e-9)
        assertEquals(0.0, Khatma.juzOf(0), 1e-9)
    }

    // ---------------------------------------------------------------- الحساب المدني للتواريخ

    @Test fun epochDayMatchesJavaTimeOverFortyYears() {
        // ١٩٧٠ ⇒ ٢٠١٠، خطوة ٧ أيام + كل حدود الشهور والسنين الكبيسة في المدى.
        var d = day(1970, 1, 1)
        var checked = 0
        while (d <= day(2010, 1, 1)) {
            val ld = dateOf(d)
            val mine = Khatma.civil(d)
            assertEquals("civil year at " + ld, ld.year, mine[0])
            assertEquals("civil month at " + ld, ld.monthValue, mine[1])
            assertEquals("civil day at " + ld, ld.dayOfMonth, mine[2])
            assertEquals("epoch day at " + ld, d, Khatma.toEpochDay(ld.year, ld.monthValue, ld.dayOfMonth))
            d += 7
            checked++
        }
        assertTrue("checked only $checked days", checked > 2000)
    }

    @Test fun everyDayOfTwoLeapYearsAndTheYearBetweenMapsExactly() {
        for (y in listOf(2027, 2028, 2029)) {
            var d = day(y, 1, 1)
            val end = day(y, 12, 31)
            while (d <= end) {
                val ld = dateOf(d)
                val c = Khatma.civil(d)
                assertEquals(y, c[0])
                assertEquals(ld.monthValue, c[1])
                assertEquals(ld.dayOfMonth, c[2])
                assertEquals(d, Khatma.toEpochDay(c[0], c[1], c[2]))
                d++
            }
        }
    }

    @Test fun knownDatesAreExact() {
        assertEquals(0, Khatma.toEpochDay(1970, 1, 1))
        assertEquals(-1, Khatma.toEpochDay(1969, 12, 31))
        assertEquals(day(2026, 12, 11), Khatma.toEpochDay(2026, 12, 11))
        assertEquals(day(2000, 2, 29), Khatma.toEpochDay(2000, 2, 29))
    }

    @Test fun leapYearsAndMonthLengths() {
        assertTrue(Khatma.isLeap(2028))
        assertTrue(Khatma.isLeap(2000))
        assertTrue(!Khatma.isLeap(2027))
        assertTrue(!Khatma.isLeap(1900))
        assertEquals(29, Khatma.daysInMonth(2028, 2))
        assertEquals(28, Khatma.daysInMonth(2027, 2))
        assertEquals(31, Khatma.daysInMonth(2027, 12))
        assertEquals(30, Khatma.daysInMonth(2027, 11))
        assertEquals(0, Khatma.daysInMonth(2027, 13))
    }

    // ---------------------------------------------------------------- إدخال التاريخ وعرضه

    @Test fun aDateIsReadFromLatinOrArabicDigits() {
        val want = day(2026, 3, 1)
        assertEquals(want, Khatma.parseDate("2026-03-01"))
        assertEquals(want, Khatma.parseDate("٢٠٢٦-٠٣-٠١"))
        assertEquals(want, Khatma.parseDate("2026/3/1"))
        assertEquals(want, Khatma.parseDate(" 2026.03.01 "))
        assertNotNull(Khatma.parseDate("٢٠٢٨-٠٢-٢٩"))
    }

    @Test fun anImpossibleDateIsRefusedNotRounded() {
        assertNull(Khatma.parseDate("2026-02-30"))
        assertNull(Khatma.parseDate("2027-02-29"))
        assertNull(Khatma.parseDate("2026-13-01"))
        assertNull(Khatma.parseDate("2026-00-10"))
        assertNull(Khatma.parseDate("2026-01-00"))
        assertNull(Khatma.parseDate("2026-01"))
        assertNull(Khatma.parseDate("abc"))
        assertNull(Khatma.parseDate(""))
        assertNull(Khatma.parseDate(null))
        assertNull(Khatma.parseDate("1200-01-01"))
    }

    @Test fun aDateIsShownWithArabicDigitsAndPadded() {
        assertEquals("٢٠٢٦-٠١-٠٩", Khatma.formatDate(day(2026, 1, 9)))
        assertEquals("٢٠٢٨-٠٢-٢٩", Khatma.formatDate(day(2028, 2, 29)))
        assertEquals("١٩٧٠-٠١-٠١", Khatma.formatDate(0))
        assertTrue(Khatma.formatDate(day(2026, 12, 31)).indexOf('-') > 0)
    }

    @Test fun aShortDateReadsDayThenMonth() {
        assertEquals("٩ يناير", Khatma.formatDayMonth(day(2026, 1, 9)))
        assertEquals("٣١ ديسمبر", Khatma.formatDayMonth(day(2026, 12, 31)))
    }

    @Test fun digitsConvertBothWays() {
        assertEquals("٦٠٤", Khatma.arDigits("604"))
        assertEquals("604", Khatma.latinDigits("٦٠٤"))
        assertEquals("2026-03-01", Khatma.latinDigits("٢٠٢٦-٠٣-٠١"))
        assertEquals("لا أرقام", Khatma.arDigits("لا أرقام"))
    }

    @Test fun formatAndParseRoundTrip() {
        for (d in listOf(day(2026, 1, 1), day(2026, 12, 31), day(2028, 2, 29), day(1999, 6, 15))) {
            assertEquals(d, Khatma.parseDate(Khatma.formatDate(d)))
        }
    }

    @Test fun ceilDivIsExactForPositiveInputs() {
        assertEquals(0, Khatma.ceilDiv(0, 5))
        assertEquals(1, Khatma.ceilDiv(1, 5))
        assertEquals(1, Khatma.ceilDiv(5, 5))
        assertEquals(2, Khatma.ceilDiv(6, 5))
        assertEquals(31, Khatma.ceilDiv(604, 20))
        assertEquals(0, Khatma.ceilDiv(5, 0))
    }
}
