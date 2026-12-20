/* © زاد المسلم · 2026 */
package com.zadmuslim.app2

import org.junit.Assert.assertEquals
import org.junit.Test

/** المعادلتان بدليل: مدخل → مخرج متوقع، من غير أندرويد ومن غير مخزن. */
class CalcSimpleTest {

    @Test fun budgetSubtractsAndKeepsTheSign() {
        assertEquals(4000L to 80L, CalcSimple.budget(5000, 1000))
        assertEquals(0L to 0L, CalcSimple.budget(5000, 5000))
        assertEquals(-500L to -50L, CalcSimple.budget(1000, 1500))
    }

    @Test fun budgetWithZeroIncomeDoesNotDivideByZero() {
        assertEquals(0L to 0L, CalcSimple.budget(0, 0))
        assertEquals(-300L to 0L, CalcSimple.budget(0, 300))
    }

    @Test fun savingsIsAPercentAndNeverDividesByZero() {
        assertEquals(50L to "50٪", CalcSimple.savings(500, 1000))
        assertEquals(120L to "120٪", CalcSimple.savings(1200, 1000))
        assertEquals(0L to "مش محدد", CalcSimple.savings(500, 0))
        assertEquals(0L to "مش محدد", CalcSimple.savings(0, -5))
    }

    @Test fun qadaSubtractsAndNeverGoesNegative() {
        assertEquals(20L, CalcSimple.qada(30, 10))
        assertEquals(0L, CalcSimple.qada(5, 9))
        assertEquals(0L, CalcSimple.qada(0, 0))
    }
}
