/* © زاد المسلم · 2026 */
package com.zadmuslim.app2

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate

/**
 * حاسبة «عمرك بالهجري» — **تست لكل ثابت**، والحالات من الثابت المنشور نفسه لا من تقديري.
 *
 * الثابت: دورة ٣٠ سنة هجرية = ١٠٦٣١ يومًا = (١٩ × ٣٥٤) + (١١ × ٣٥٥)، ومتوسط الشهر = ١٠٦٣١ ÷ ٣٦٠.
 * المصدر: Robert van Gent (جامعة أوتريخت)، «Origin and Mathematics of the 30-Year Cycle».
 *
 * الحالة المرجعية: ١ يناير ٢٠٠٠ → ١ يناير ٢٠٢٦ = ٩٤٩٧ يومًا = ٢٦ سنة و٩ أشهر و١٧ يومًا هجرية.
 * (٩٤٩٧ × ٣٦٠ = ٣٤١٨٩٢٠ · ÷ ١٠٦٣١ = ٣٢١ شهرًا و٦٣٦٩/٣٦٠ يومًا · ٣٢١ ÷ ١٢ = ٢٦ سنة و٩ أشهر.)
 */
class CalcTest {

    private val base = LocalDate.of(1996, 1, 1)

    private fun line(o: CalcOut, tag: String): CalcLine = o.lines.first { it.tag == tag }

    @Test fun daysBetweenBirthAndTodayAreExact() {
        val o = Calc.hijriAge(LocalDate.of(2000, 1, 1), LocalDate.of(2026, 1, 1))
        assertEquals("عدد الأيام", "٩٤٩٧", line(o, "total_days").value)
    }

    @Test fun hijriAgeMatchesTheDocumentedMeanYear() {
        val o = Calc.hijriAge(LocalDate.of(2000, 1, 1), LocalDate.of(2026, 1, 1))
        assertEquals("العمر الهجري", "٢٦ سنة و٩ شهرًا و١٧ يومًا", line(o, "hijri_age").value)
        assertEquals("بالعشري", "٢٦٫٨٠", line(o, "hijri_years").value)
    }

    /** الدورة نفسها: ١٠٦٣١ يومًا = ٣٠ سنة هجرية بالضبط، صفر شهر صفر يوم. لو الثابت اتغيّر التست ده بيحمر. */
    @Test fun thirtyHijriYearsAreExactlyTheCycle() {
        val o = Calc.hijriAge(base, base.plusDays(Calc.HIJRI_CYCLE_DAYS))
        assertEquals("دورة كاملة", "٣٠ سنة و٠ شهرًا و٠ يومًا", line(o, "hijri_age").value)
    }

    @Test fun oneOrdinaryHijriYearIsThreeHundredFiftyFourDays() {
        val o = Calc.hijriAge(base, base.plusDays(354))
        assertEquals("سنة هجرية عادية", "٠ سنة و١١ شهرًا و٢٩ يومًا", line(o, "hijri_age").value)
    }

    @Test fun sameDayIsZero() {
        val o = Calc.hijriAge(base, base)
        assertEquals("نفس اليوم", "٠ سنة و٠ شهرًا و٠ يومًا", line(o, "hijri_age").value)
        assertEquals("نفس اليوم عشري", "٠٫٠٠", line(o, "hijri_years").value)
    }

    @Test fun futureBirthDateIsRefusedNotComputed() {
        val o = Calc.hijriAge(LocalDate.of(2027, 1, 1), LocalDate.of(2026, 1, 1))
        assertTrue("لازم تقف", o.gate.isNotBlank())
        assertEquals("مفيش سطور نتيجة", 0, o.lines.size)
    }

    @Test fun impossibleDateIsNotADate() {
        assertNull("٣١ فبراير مش تاريخ", Calc.dateOf(2026, 2, 31))
        assertNull("٢٩ فبراير في سنة بسيطة مش تاريخ", Calc.dateOf(2023, 2, 29))
        assertEquals(LocalDate.of(2024, 2, 29), Calc.dateOf(2024, 2, 29))
    }

    @Test fun missingFieldStopsInsteadOfGuessing() {
        val c = Calc.compute("hijriage", mapOf(Calc.F_BIRTH_YEAR to 2000L), LocalDate.of(2026, 1, 1))
        assertTrue("ناقص شهر ويوم = وقوف", c!!.gate.isNotBlank())
    }

    @Test fun screenWiringGoesThroughTheEngine() {
        val c = Calc.compute(
            "hijriage",
            mapOf(Calc.F_BIRTH_YEAR to 2000L, Calc.F_BIRTH_MONTH to 1L, Calc.F_BIRTH_DAY to 1L),
            LocalDate.of(2026, 1, 1),
        )
        assertEquals("٢٦ سنة و٩ شهرًا و١٧ يومًا", line(c!!, "hijri_age").value)
    }

    /** الحاسبة اللي معادلتها لسه مش معلنة بترجع null — الشاشة تقول «محتاجة مصدر»، مش تحسب صفر. */
    @Test fun undeclaredCalculatorReturnsNullNotANumber() {
        for (id in listOf("b20Mawarith", "b7Calc", "b8MirathTree", "budget", "budgetPlan", "qada")) {
            assertNull("لسه مش معلنة: $id", Calc.compute(id, emptyMap()))
        }
    }

    @Test fun everyDisplayedNumberCarriesItsSource() {
        val o = Calc.hijriAge(LocalDate.of(2000, 1, 1), LocalDate.of(2026, 1, 1))
        for (tag in listOf("hijri_age", "hijri_years")) {
            assertTrue("السطر $tag بلا مصدر", line(o, tag).src.isNotEmpty())
            assertTrue("المرجع فاضي في $tag", line(o, tag).src.all { it.ref.isNotBlank() })
        }
    }

    @Test fun theConstantsThemselves() {
        assertEquals(10631L, Calc.HIJRI_CYCLE_DAYS)
        assertEquals(30L, Calc.HIJRI_CYCLE_YEARS)
        assertEquals(360L, Calc.HIJRI_CYCLE_MONTHS)
        assertEquals("354.366667", String.format("%.6f", Calc.meanHijriYear()))
        assertEquals("29.530556", String.format("%.6f", Calc.meanLunation()))
        // متوسط السنة = متوسط الشهر × ١٢ — اتساق داخلي بين الثابتين
        assertEquals(Calc.meanHijriYear(), Calc.meanLunation() * 12, 0.0000001)
    }

}
