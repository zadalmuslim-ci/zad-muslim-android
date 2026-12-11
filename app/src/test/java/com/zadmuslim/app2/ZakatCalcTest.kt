/* © زاد المسلم · 2026 */
package com.zadmuslim.app2

import org.junit.Assert.assertEquals
import org.junit.Test

/**
 * حاسبة الزكاة: الحساب بحت، فالتست بيتحقق من أرقام مقيسة مش من انطباع.
 * الأرقام دي اتولدت من تشغيل حقيقي للدالة نفسها قبل ما تتكتب هنا، فأي تراجع
 * في الحساب بيكسرها. صفر شبكة، وصفر سعر مكتوب في الكود — السعر دايماً معامل.
 */
class ZakatCalcTest {

    @Test
    fun caseA_goldAndCash_minusDebts_silverNisabIsTheLowerOne() {
        val r = ZakatCalc.compute(
            goldGrams = 100.0, karat = 21, goldPrice24 = 3000.0,
            silverGrams = 0.0, silverPrice = 35.0,
            cash = 50_000.0, business = 0.0, receivables = 0.0, debts = 10_000.0,
        )
        // ١٠٠ جم عيار ٢١ = ١٠٠ × ٣٠٠٠ × (٢١÷٢٤)
        assertEquals(262_500.0, r.goldValue, 0.01)
        assertEquals(302_500.0, r.net, 0.01)
        assertEquals(255_000.0, r.goldNisab, 0.01)
        // ٥٩٥ جم × ٣٥ = ٢٠٨٢٥ — الأقل هو المعتبر
        assertEquals(20_825.0, r.silverNisab, 0.01)
        assertEquals(20_825.0, r.nisab, 0.01)
        assertEquals(ZakatCalc.Status.DUE, r.status)
        assertEquals(7_562.50, r.due, 0.01)
    }

    @Test
    fun caseB_exactlyAboveNisab() {
        val r = ZakatCalc.compute(
            goldGrams = 0.0, karat = 24, goldPrice24 = 0.0,
            silverGrams = 0.0, silverPrice = 35.0,
            cash = 31_250.0, business = 0.0, receivables = 0.0, debts = 0.0,
        )
        assertEquals(ZakatCalc.Status.DUE, r.status)
        assertEquals(781.25, r.due, 0.01)
    }

    @Test
    fun caseC_noPrice_neverInventsANumber() {
        val r = ZakatCalc.compute(
            goldGrams = 500.0, karat = 24, goldPrice24 = 0.0,
            silverGrams = 500.0, silverPrice = 0.0,
            cash = 1_000_000.0, business = 0.0, receivables = 0.0, debts = 0.0,
        )
        assertEquals(ZakatCalc.Status.NEED_PRICE, r.status)
        assertEquals(0.0, r.due, 0.0)
        assertEquals(0.0, r.nisab, 0.0)
    }

    @Test
    fun caseD_silverAndBusiness_minusDebts() {
        val r = ZakatCalc.compute(
            goldGrams = 0.0, karat = 24, goldPrice24 = 0.0,
            silverGrams = 200.0, silverPrice = 30.0,
            cash = 0.0, business = 20_000.0, receivables = 5_000.0, debts = 3_000.0,
        )
        assertEquals(28_000.0, r.net, 0.01)
        assertEquals(17_850.0, r.nisab, 0.01)
        assertEquals(ZakatCalc.Status.DUE, r.status)
        assertEquals(700.0, r.due, 0.01)
    }

    @Test
    fun karatOutsideTheList_fallsBackToTwentyFourInsteadOfGuessing() {
        assertEquals(3_000.0, ZakatCalc.goldValue(1.0, 99, 3000.0), 0.01)
    }

    @Test
    fun rateTextIsComputedFromTheDenominator_notWrittenIn() {
        // ١ ÷ ٤٠ = ٢٫٥ — النص بيتحسب، فلو المقام اتغيّر النص بيتغيّر معاه.
        assertEquals(40.0, ZakatCalc.RATE_DENOMINATOR, 0.0)
        assertEquals("٢٫٥ بالمئة", ZakatCalc.rateText())
    }
}
