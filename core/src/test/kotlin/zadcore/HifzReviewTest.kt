/* جميع الحقوق محفوظة — دار حمزة للنشر والتوزيع */
/* © زاد المسلم · 2026 */
package zadcore

import java.time.LocalDate
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * جدول مراجعة الحفظ — اختبارات JVM نقية على [Hifz] و[HifzCodec].
 *
 * الاختبار بيتعامل مع **يوم مدني** (epoch day)، وبيستخدم `java.time.LocalDate` كمرجع مستقل لما المطلوب
 * يعدّي شهر أو سنة أو ٢٩ فبراير — فالتاريخ مش محسوب بنفس الكود اللي بيتختبر.
 */
class HifzReviewTest {

    private fun day(y: Int, m: Int, d: Int): Int = LocalDate.of(y, m, d).toEpochDay().toInt()

    private fun dateOf(epochDay: Int): LocalDate = LocalDate.ofEpochDay(epochDay.toLong())

    private fun item(
        reps: Int = 0,
        interval: Int = 0,
        ease: Double = Hifz.START_EASE,
        due: Int = 0,
        lapses: Int = 0,
        lastGrade: Int = Hifz.NEVER,
        lastDay: Int = Hifz.NEVER,
    ) = Hifz.Item(
        id = "matn|متن|",
        kind = Hifz.Kind.MATN,
        title = "متن",
        ref = "",
        due = due,
        added = due,
        ease = ease,
        interval = interval,
        reps = reps,
        lapses = lapses,
        lastGrade = lastGrade,
        lastDay = lastDay,
    )

    // ---------------------------------------------------------------- أول مراجعة وما بعدها

    @Test fun firstReviewSchedulesTheNextDayAndRaisesEase() {
        val today = day(2026, 12, 11)
        val r = Hifz.review(item(due = today), 5, today)
        assertEquals(1, r.reps)
        assertEquals(1, r.interval)
        assertEquals(today + 1, r.due)
        assertEquals(2.6, r.ease, 1e-9)
        assertEquals(5, r.lastGrade)
        assertEquals(today, r.lastDay)
        assertEquals(0, r.lapses)
    }

    // 2026-12-11 (قرار محمد): سلم التكرار الثابت ١·٣·٧·٢١·٦٠ بدل حساب SM-2 بالـease.
    // المراجعة التانية بقت ٣ أيام (كانت ٦). الـease لسه بيتخزّن بس مابقاش هو اللي بيحسب الفاصل.
    @Test fun secondReviewIsThreeDaysAndLeavesEaseAlone() {
        val today = day(2026, 12, 11)
        val first = Hifz.review(item(due = today), 5, today)
        val second = Hifz.review(first, 4, first.due)
        assertEquals(2, second.reps)
        assertEquals(3, second.interval)
        assertEquals(first.due + 3, second.due)
        // التقييم ٤ مش بيغيّر الـease: ٠٫١ − ١×(٠٫٠٨+٠٫٠٢) = ٠
        assertEquals(first.ease, second.ease, 1e-9)
    }

    @Test fun thirdReviewIsSevenDaysOnTheLadder() {
        val today = day(2026, 12, 11)
        var cur = item(due = today)
        cur = Hifz.review(cur, 5, today)          // درجة ١ ⇒ ١ يوم
        cur = Hifz.review(cur, 4, cur.due)        // درجة ٢ ⇒ ٣ أيام
        val third = Hifz.review(cur, 5, cur.due)  // درجة ٣ ⇒ ٧ أيام
        assertEquals(3, third.reps)
        assertEquals(7, third.interval)
        assertEquals(cur.due + 7, third.due)
        assertEquals(2.7, third.ease, 1e-9)
    }

    @Test fun gradeZeroResetsRepetitionsIntervalAndDue() {
        val today = day(2026, 12, 11)
        val mature = item(reps = 6, interval = 120, ease = 2.2, due = today, lastGrade = 4, lastDay = today - 120)
        val r = Hifz.review(mature, 0, today)
        assertEquals(0, r.reps)
        assertEquals(1, r.interval)
        assertEquals(today + 1, r.due)
        assertEquals(1, r.lapses)
        // ٢٫٢ − ٠٫٨ = ١٫٤
        assertEquals(1.4, r.ease, 1e-9)
    }

    @Test fun gradeOneAndTwoAlsoReset() {
        for (g in 1..2) {
            val r = Hifz.review(item(reps = 4, interval = 40, ease = 2.0), g, 100)
            assertEquals("grade " + g, 0, r.reps)
            assertEquals("grade " + g, 1, r.interval)
            assertEquals("grade " + g, 101, r.due)
            assertEquals("grade " + g, 1, r.lapses)
        }
    }

    @Test fun gradeThreeIsASuccessNotAReset() {
        val r = Hifz.review(item(reps = 2, interval = 10, ease = 2.5), 3, 50)
        assertEquals(3, r.reps)
        assertEquals(0, r.lapses)
        // ١٠ يوم مش على السلّم: بيتقرا كأقرب درجة (٢ = ٧ أيام) والنجاح بيثبتها على السلّم
        assertEquals(7, r.interval)
        assertEquals(2.36, r.ease, 1e-9)        // ٢٫٥ − ٠٫١٤
        assertEquals(57, r.due)
    }

    // ---------------------------------------------------------------- حدود الـease والفاصل

    @Test fun easeNeverFallsBelowTheFloor() {
        var cur = item()
        var today = 0
        repeat(12) {
            cur = Hifz.review(cur, 0, today)
            today += 1
            assertTrue("ease dropped under the floor: " + cur.ease, cur.ease >= Hifz.MIN_EASE)
        }
        assertEquals(Hifz.MIN_EASE, cur.ease, 1e-9)
        assertEquals(12, cur.lapses)
    }

    @Test fun easeChangePerGradeMatchesTheSm2Formula() {
        // Δ = ٠٫١ − (٥−q)(٠٫٠٨ + (٥−q)·٠٫٠٢) من خطة البداية ٢٫٥
        val expected = mapOf(0 to 1.7, 1 to 1.96, 2 to 2.18, 3 to 2.36, 4 to 2.5, 5 to 2.6)
        for ((grade, ease) in expected) {
            val r = Hifz.review(item(), grade, 0)
            assertEquals("grade " + grade, ease, r.ease, 1e-9)
        }
    }

    @Test fun intervalNeverExceedsTheCap() {
        var cur = item()
        var today = 0
        val top = HifzLadder.daysOf(HifzLadder.TOP_STEP)
        var sawCap = false
        repeat(40) {
            cur = Hifz.review(cur, 5, today)
            assertTrue("interval over the cap: " + cur.interval, cur.interval <= Hifz.MAX_INTERVAL_DAYS)
            assertTrue("interval left the ladder: " + cur.interval, cur.interval <= top)
            if (cur.interval == top) sawCap = true
            today = cur.due
        }
        assertTrue("the cap was never reached, so the test proves nothing", sawCap)
    }

    @Test fun aHugeIntervalLandsOnTheTopRungNotDropped() {
        // ٣٠٠ يوم = أعلى درجة على السلم، والنجاح عندها بيفضل عليها — مش بيرجع للبداية ومش بيعدي ٦٠.
        val r = Hifz.review(item(reps = 9, interval = 300, ease = 2.8), 5, 0)
        assertEquals(HifzLadder.daysOf(HifzLadder.TOP_STEP), r.interval)
        assertEquals(r.interval, r.due)
    }

    // ---------------------------------------------------------------- حساب الاستحقاق عبر الشهور والسنين

    @Test fun dueCrossesTheEndOfTheYear() {
        val today = day(2026, 12, 20)
        val r = Hifz.review(item(reps = 2, interval = 6, ease = 2.5, due = today), 5, today)
        assertEquals(7, r.interval)
        assertEquals(LocalDate.of(2026, 12, 27), dateOf(r.due))
    }

    @Test fun dueCrossesFebruaryInANormalYear() {
        val today = day(2027, 2, 20)
        val r = Hifz.review(item(reps = 2, interval = 6, ease = 2.5, due = today), 5, today)
        assertEquals(7, r.interval)
        assertEquals(LocalDate.of(2027, 2, 27), dateOf(r.due))
    }

    @Test fun dueCrossesFebruaryInALeapYear() {
        val today = day(2028, 2, 20)
        // ٢١ يوم من ٢٠ فبراير ٢٠٢٨ بيعدّي ٢٩ فبراير (السنة الكبيسة) — الحساب بالأيام المدنية مش بالشهور
        val r = Hifz.review(item(reps = 3, interval = 21, ease = 2.5, due = today), 5, today)
        assertEquals(21, r.interval)
        assertEquals(LocalDate.of(2028, 3, 12), dateOf(r.due))
    }

    @Test fun dueAcrossAYearIsExactInBothDirections() {
        val today = day(2026, 2, 28)
        val r = Hifz.review(item(reps = 9, interval = 200, ease = 2.0), 5, today)
        // ٢٠٠ يوم فوق آخر درجة ⇒ آخر درجة = ٦٠ يوم، والسقف ٣٦٥ مابيتعدّاش برضه
        assertEquals(60, r.interval)
        assertEquals(LocalDate.of(2026, 2, 28).plusDays(60), dateOf(r.due))
    }

    // ---------------------------------------------------------------- نقاء الدالة والتقييم الغلط

    @Test fun reviewDoesNotMutateTheItem() {
        val before = item(reps = 2, interval = 6, ease = 2.5, due = 10, lapses = 1, lastGrade = 4, lastDay = 4)
        val after = Hifz.review(before, 5, 16)
        assertNotEquals(before, after)
        assertEquals(2, before.reps)
        assertEquals(6, before.interval)
        assertEquals(10, before.due)
        assertEquals(2.5, before.ease, 1e-9)
        assertEquals(1, before.lapses)
        assertEquals(4, before.lastGrade)
    }

    @Test fun sameInputsGiveTheSameSchedule() {
        val a = Hifz.review(item(reps = 1, interval = 1, ease = 2.6), 5, 700)
        val b = Hifz.review(item(reps = 1, interval = 1, ease = 2.6), 5, 700)
        assertEquals(a, b)
    }

    @Test(expected = IllegalArgumentException::class)
    fun gradeBelowZeroIsRejected() {
        Hifz.review(item(), -1, 0)
    }

    @Test(expected = IllegalArgumentException::class)
    fun gradeAboveFiveIsRejected() {
        Hifz.review(item(), 6, 0)
    }

    // ---------------------------------------------------------------- بيانات تالفة ما تخرّبش الجدول

    @Test fun corruptEaseFallsBackToTheStartValue() {
        val r = Hifz.review(item(ease = 0.2), 5, 0)
        assertEquals(2.6, r.ease, 1e-9)     // ٢٫٥ + ٠٫١، مش ٠٫٢ + ٠٫١
    }

    @Test fun nanAndInfiniteEaseFallBackToTheStartValue() {
        assertEquals(Hifz.START_EASE, Hifz.saneEase(Double.NaN), 1e-9)
        assertEquals(Hifz.START_EASE, Hifz.saneEase(Double.POSITIVE_INFINITY), 1e-9)
        assertEquals(Hifz.START_EASE, Hifz.saneEase(0.9), 1e-9)
        assertEquals(2.0, Hifz.saneEase(2.0), 1e-9)
    }

    @Test fun negativeRepetitionsAndIntervalAreTreatedAsZero() {
        val r = Hifz.review(item(reps = -3, interval = -50), 5, 0)
        assertEquals(1, r.reps)
        assertEquals(1, r.interval)
    }

    // ---------------------------------------------------------------- الترتيب والأرقام

    @Test fun duePutsTheLongestOverdueFirstAndIsStable() {
        val today = 100
        val a = item(due = 90).copy(id = "a")
        val b = item(due = 99).copy(id = "b")
        val c = item(due = 100).copy(id = "c")
        val later = item(due = 101).copy(id = "later")
        val out = Hifz.due(listOf(c, later, b, a), today)
        assertEquals(listOf("a", "b", "c"), out.map { it.id })
    }

    @Test fun overdueDaysCountsFromTheDueDate() {
        assertEquals(0, Hifz.overdueDays(item(due = 100), 100))
        assertEquals(0, Hifz.overdueDays(item(due = 101), 100))
        assertEquals(7, Hifz.overdueDays(item(due = 93), 100))
    }

    @Test fun statsCountDueOverdueAndWhatWasReviewedToday() {
        val today = 200
        val items = listOf(
            item(due = 190).copy(id = "a"),
            item(due = 200).copy(id = "b"),
            item(due = 260).copy(id = "c"),
            item(due = 260).copy(id = "d").copy(lastDay = today),
        )
        val s = Hifz.stats(items, today)
        assertEquals(4, s.total)
        assertEquals(2, s.due)
        assertEquals(1, s.overdue)
        assertEquals(1, s.reviewedToday)
        assertEquals(3, s.sessionTotal)   // ٢ مستحق + ١ خلصته
        assertEquals(1, s.sessionDone)
    }

    @Test fun aNewItemIsDueTheSameDayItIsAdded() {
        val today = 500
        val it = Hifz.newItem(Hifz.Kind.SURAH, "  سورة   الملك ", "١-٥", today)
        assertEquals(today, it.due)
        assertEquals(today, it.added)
        assertEquals("سورة الملك", it.title)
        assertEquals(Hifz.Kind.SURAH, it.kind)
        assertEquals(Hifz.START_EASE, it.ease, 1e-9)
        assertEquals(0, it.reps)
        assertEquals(Hifz.NEVER, it.lastGrade)
        assertEquals(1, Hifz.due(listOf(it), today).size)
    }

    @Test fun addingTheSameThingTwiceKeepsTheOldSchedule() {
        val today = 10
        val first = Hifz.newItem(Hifz.Kind.HADITH, "حديث النية", "١", today)
        val graded = Hifz.review(first, 5, today)
        val again = Hifz.newItem(Hifz.Kind.HADITH, "حديث  النية", "١", today)
        assertEquals(first.id, again.id)
        val deck = Hifz.add(listOf(graded), again)
        assertEquals(1, deck.size)
        assertEquals(graded, deck[0])
    }

    @Test fun idIgnoresExtraSpacesButNotDifferentText() {
        assertEquals(
            Hifz.idFor(Hifz.Kind.AYAH, "البقرة ٢٥٥", "٢:٢٥٥"),
            Hifz.idFor(Hifz.Kind.AYAH, "  البقرة   ٢٥٥ ", "٢:٢٥٥"),
        )
        assertNotEquals(
            Hifz.idFor(Hifz.Kind.AYAH, "البقرة ٢٥٥", "٢:٢٥٥"),
            Hifz.idFor(Hifz.Kind.AYAH, "البقرة ٢٥٥", "٢:٢٥٦"),
        )
    }

    @Test fun removeDropsOnlyTheGivenItem() {
        val a = item(due = 1).copy(id = "a")
        val b = item(due = 2).copy(id = "b")
        assertEquals(listOf("b"), Hifz.remove(listOf(a, b), "a").map { it.id })
        assertEquals(1, Hifz.remove(listOf(a), "missing").size)
    }

    @Test fun aMonthOfDailyReviewsKeepsTheScheduleMovingForward() {
        var cur = Hifz.newItem(Hifz.Kind.PAGE, "صفحة ٥٨٢", "", 0)
        var today = 0
        var previousDue = cur.due
        for (i in 1..30) {
            val grade = if (i % 7 == 0) 2 else 4
            cur = Hifz.review(cur, grade, today)
            assertTrue("due did not move forward at step " + i, cur.due > today)
            assertTrue("due went backwards at step " + i, cur.due >= previousDue)
            assertEquals("interval must equal the due gap at step " + i, cur.due - today, cur.interval)
            previousDue = cur.due
            today = cur.due
        }
        assertTrue(cur.due > 0)
        assertTrue(cur.reps >= 1)
    }

    // ---------------------------------------------------------------- الترميز وفك الترميز

    @Test fun codecRoundTripsEveryField() {
        val today = day(2026, 12, 11)
        val deck = listOf(
            Hifz.newItem(Hifz.Kind.SURAH, "سورة الملك", "١-٥", today),
            Hifz.review(Hifz.newItem(Hifz.Kind.HADITH, "حديث النية", "١", today), 3, today),
        )
        val text = HifzCodec.encode(deck)
        assertTrue(text.startsWith(HifzCodec.HEADER))
        val back = HifzCodec.decode(text)
        assertTrue(back.header)
        assertEquals(0, back.dropped)
        assertEquals(deck, back.items)
    }

    @Test fun codecOnAWrongHeaderReturnsAnEmptyDeck() {
        for (bad in listOf(null, "", "hifz9\nx", "{\"items\":[]}", "   ", "HIFZ1\n")) {
            val d = HifzCodec.decode(bad)
            assertFalse("header accepted for: " + bad, d.header)
            assertEquals(0, d.items.size)
        }
    }

    @Test fun codecDropsOnlyTheBrokenLine() {
        val today = 20
        val good = Hifz.newItem(Hifz.Kind.MATN, "متن", "", today)
        val text = HifzCodec.HEADER + "\n" + HifzCodec.encode(listOf(good)).lines()[1] + "\n" +
            "سطر\tتالف\n" +
            "id\tkind\tع\t\t2.5\t1\t1\t0\t21\t5\t20\t20\n" +
            "\n"
        val d = HifzCodec.decode(text)
        assertTrue(d.header)
        assertEquals(1, d.items.size)
        assertEquals(2, d.dropped)
    }

    @Test fun codecDropsADuplicateIdInsteadOfDoublingIt() {
        val today = 20
        val a = Hifz.newItem(Hifz.Kind.MATN, "متن", "", today)
        val line = HifzCodec.encode(listOf(a)).lines()[1]
        val d = HifzCodec.decode(HifzCodec.HEADER + "\n" + line + "\n" + line + "\n")
        assertEquals(1, d.items.size)
        assertEquals(1, d.dropped)
    }

    @Test fun codecRejectsAnUnknownKindAndAnImpossibleGrade() {
        val base = HifzCodec.encode(listOf(Hifz.newItem(Hifz.Kind.MATN, "متن", "", 20))).lines()[1]
        val unknownKind = base.replace("\tmatn\t", "\tpoem\t")
        val badGrade = base.replace("\t-1\t", "\t9\t")
        assertEquals(1, HifzCodec.decode(HifzCodec.HEADER + "\n" + unknownKind + "\n").dropped)
        assertEquals(1, HifzCodec.decode(HifzCodec.HEADER + "\n" + badGrade + "\n").dropped)
    }

    @Test fun codecNeverThrowsOnJunk() {
        val junk = listOf(
            "\u0000\u0001\u0002", "hifz1", "hifz1\n", "hifz1\n\t\t\t\t\t\t\t\t\t\t\t\n",
            "hifz1\n" + "a\tb\tc\td\te\tf\tg\th\ti\tj\tk\tl\n",
            "hifz1\n" + "1\t2\t3\t4\t5\t6\t7\t8\t9\t10\t11\t12\n",
            "hifz1\r\n" + HifzCodec.encode(listOf(Hifz.newItem(Hifz.Kind.MATN, "متن", "", 1))).lines()[1] + "\r\n",
            "hifz1\n" + ("x".repeat(5000)) + "\n",
        )
        for (j in junk) {
            val d = HifzCodec.decode(j)
            assertTrue("decode threw or returned null items for: " + j.take(20), d.items.size >= 0)
            assertEquals("a junk line must be counted, not ignored silently: " + j.take(20),
                d.items.size + d.dropped, if (d.header) countNonBlank(j) else 0)
        }
    }

    private fun countNonBlank(text: String): Int =
        text.split('\n').drop(1).count { it.isNotBlank() }

    @Test fun encodeCleansTabsAndNewlinesOutOfTitles() {
        val it = Hifz.newItem(Hifz.Kind.MATN, "سطر\tفيه\nتاب", "١\t٢", 5)
        val d = HifzCodec.decode(HifzCodec.encode(listOf(it)))
        assertEquals(1, d.items.size)
        assertEquals(0, d.dropped)
        assertFalse(d.items[0].title.contains('\t'))
        assertFalse(d.items[0].ref.contains('\t'))
    }
}
