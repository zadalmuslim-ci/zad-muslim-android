/* © زاد المسلم · 2026 */
package com.zadmuslim.app2

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 2026-12-21: الساعة · دفتر الميزانية · جدول المدرسة — المنطق النقي على JVM بلا جهاز.
 * القاعدة اللي بنقيسها: الرقم بيتحسب من الطابع الزمني، فالتطبيق في الخلفية ما بيضيّعش وقت.
 */
class NewToolsTest {

    @Test fun stopwatchKeepsRunningWhileAppIsInBackground() {
        assertEquals(90_000L, Stopwatch.elapsedMs(1_000L, 91_000L, 0L))
        assertEquals(12_345L, Stopwatch.elapsedMs(0L, 999_999L, 12_345L))
        assertEquals(15_000L, Stopwatch.elapsedMs(20_000L, 25_000L, 10_000L))
        assertEquals(5_000L, Stopwatch.elapsedMs(50_000L, 40_000L, 5_000L))
    }

    @Test fun stopwatchFormatsMilliseconds() {
        assertEquals("00:00.000", Stopwatch.format(0L))
        assertEquals("00:09.500", Stopwatch.format(9_500L))
        assertEquals("01:00.000", Stopwatch.format(60_000L))
        assertEquals("1:00:00.001", Stopwatch.format(3_600_001L))
    }

    @Test fun budgetParsesAmountsWithoutFloatingPoint() {
        assertEquals(4575L, BudgetBook.parseCents("45.75"))
        assertEquals(4500L, BudgetBook.parseCents("45"))
        assertEquals(4500L, BudgetBook.parseCents("45."))
        assertEquals(50L, BudgetBook.parseCents(".5"))
        assertEquals(0L, BudgetBook.parseCents("0"))
        assertNull(BudgetBook.parseCents(""))
        assertNull(BudgetBook.parseCents("abc"))
        assertNull(BudgetBook.parseCents("1.2.3"))
        assertNull(BudgetBook.parseCents("-5"))
        assertEquals("45.75", BudgetBook.money(4575L))
        assertEquals("0.05", BudgetBook.money(5L))
    }

    @Test fun budgetTotalsAddIncomeAndSubtractExpenses() {
        val rows = listOf(
            UDRow("راتب", BudgetBook.encode("راتب", 120_000L, true), 1L),
            UDRow("عيش", BudgetBook.encode("عيش", 1_500L, false), 1L),
            UDRow("مواصلات", BudgetBook.encode("مواصلات", 2_050L, false), 2L),
        )
        val moves = BudgetBook.moves(rows)
        assertEquals(3, moves.size)
        assertEquals(120_000L to 3_550L, BudgetBook.totals(moves))
        assertEquals(116_450L, BudgetBook.balance(moves))
        assertEquals(0, BudgetBook.moves(listOf(UDRow("x", "مالوش صيغة", 0L))).size)
    }

    @Test fun schoolGridGroupsByDayAndFindsNextPeriod() {
        val rows = listOf(
            UDRow("السبت", SchoolTable.encode(0, 1, "رياضيات"), 0L),
            UDRow("السبت", SchoolTable.encode(0, 2, "عربي"), 0L),
            UDRow("الأحد", SchoolTable.encode(1, 1, "علوم"), 0L),
        )
        val grid = SchoolTable.grid(rows)
        assertEquals(listOf(1 to "رياضيات", 2 to "عربي"), grid[0])
        assertEquals(listOf(1 to "علوم"), grid[1])
        assertEquals(3, SchoolTable.nextPeriod(grid, 0))
        assertEquals(2, SchoolTable.nextPeriod(grid, 1))
        assertEquals(1, SchoolTable.nextPeriod(grid, 4))
        assertNull(SchoolTable.decode(UDRow("x", "9|1|مادة", 0L)))
        assertNull(SchoolTable.decode(UDRow("x", "0|13|مادة", 0L)))
    }

    @Test fun schoolSaysWhyItRefusesInsteadOfSwallowingTheTap() {
        // العطل اللي اتصلّح: الزرار كان شغّال والضغطة بتعمل لا شىء لو المادة فاضية أو اليوم كمل حصصه.
        val full = (1..SchoolTable.MAX).map { it to "مادة" }
        val almost = full.dropLast(1)
        assertEquals("اكتب اسم المادة الأول", SchoolTable.blockReason("", mapOf(0 to full), 0))
        assertEquals("اكتب اسم المادة الأول", SchoolTable.blockReason("   ", mapOf(0 to full), 0))
        assertEquals("اليوم كمل " + ar(SchoolTable.MAX.toString()) + " حصة",
            SchoolTable.blockReason("عربي", mapOf(0 to full), 0))
        assertNull(SchoolTable.blockReason("عربي", mapOf(0 to almost), 0))
        assertNull(SchoolTable.blockReason("عربي", emptyMap(), 3))
    }

    @Test fun schoolRemovesTheExactPeriodNotAnotherDays() {
        val rows = listOf(
            UDRow("السبت", SchoolTable.encode(0, 1, "رياضيات"), 0L),
            UDRow("السبت", SchoolTable.encode(0, 2, "عربي"), 0L),
            UDRow("الأحد", SchoolTable.encode(1, 1, "علوم"), 0L),
        )
        assertEquals(1, SchoolTable.indexOfPeriod(rows, 0, 2))
        val after = SchoolTable.withoutPeriod(rows, 0, 2)
        assertEquals(2, after.size)
        assertEquals("رياضيات", SchoolTable.decode(after[0])?.third)
        assertEquals("علوم", SchoolTable.decode(after[1])?.third)
        // اللي مش موجود مايتلمسش، والصفر بيرجع صفر صفوف مش يرمي.
        assertEquals(3, SchoolTable.withoutPeriod(rows, 0, 9).size)
        assertEquals(0, SchoolTable.withoutPeriod(emptyList(), 0, 1).size)
    }

    @Test fun tarbiyaReadsTheShippedAdabMufradNotAuthoredText() {
        // الشاشة بتحيل على كتاب المكتبة المشحون بمفتاحه، ومصدرها مكتوب — مش نص مؤلّف.
        val b = Tarbiya.book()
        assertEquals("admuf", b.key)
        assertEquals("الأدب المفرد للبخاري", b.name)
        assertEquals(1, b.n)
        assertEquals(null, b.idxGroup)
        assertTrue(Tarbiya.SOURCE.contains("الأدب المفرد"))
    }

    @Test fun libIndexIsBuiltFromTheShippedCatalogueNotAHandWrittenList() {
        // القايمة بتتولّد من الكتالوج: كل كتاب في الفهرس بيظهر، والاقتراحات أول كتاب في كل تصنيف،
        // ومفيش قايمة ثابتة في الكود (لو الكتالوج فاضي، الشاشة بتقول كده مش بتعرض قايمة قديمة).
        val a = OiBook("a1", "fiqh", "كتاب أ", "", "", "", 1, null)
        val a2 = OiBook("a2", "fiqh", "كتاب ب", "", "", "", 2, null)
        val b = OiBook("b1", "sira", "كتاب ج", "", "", "", 1, null)
        val lib = OiLib(cats = emptyList(), catOrder = emptyList(), tibbStrip = "", books = listOf(a, a2, b))
        assertEquals(3, LibIndex.books(lib).size)
        assertEquals(2, LibIndex.countIn(lib, "fiqh"))
        assertEquals(listOf("a1", "b1"), LibIndex.suggested(lib).map { it.key })
        assertEquals(0, LibIndex.books(null).size)
    }
}
