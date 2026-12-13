/* © زاد المسلم · 2026 */
package com.zadmuslim.app2

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate

/**
 * ربط السجل بالمحرّك: الحقول المعلنة في [UDSpec] هي نفس مفاتيح [Calc]، والمعادلة معلنة نصًّا.
 *
 * ليه ملف منفصل؟ [UserDataSpecs] جوه `UserData.kt` اللي بيعتمد على `CryptoStore`/`Guard` (أندرويد)،
 * فمش بيتجمّع على JVM لوحده. [CalcTest] بيتجمّع وبيتشغّل هنا بالمترجم؛ الملف ده بيتجمّع في موديول
 * التطبيق. الاختباران مكمّلان: الأول يثبت الحساب، والتاني يثبت إن الشاشة بتغذّيه بالمفاتيح الصح.
 */
class CalcSpecTest {

    @Test fun theSpecFeedsTheEngineWithTheSameKeys() {
        val spec = UserDataSpecs.BY_ID["hijriage"]!!
        assertEquals("حقول التاريخ التلاتة", 3, spec.fields.size)
        assertTrue("المعادلة لازم تكون معلنة نصًّا", spec.rule.isNotBlank())
        val filled = spec.fields.associateWith { 0L }
        val c = Calc.compute(spec.id, filled, LocalDate.of(2026, 1, 1))
        assertTrue("الحقول لازم توصل للمحرّك وتوقف بسبب تاريخ غير موجود، مش ترجع null", c != null && c.gate.isNotBlank())
    }

    /** الحاسبات الستة التانية لسه معادلاتها مش معلنة — والقاعدة إنها تفضل كده لحد ما ييجي مصدرها. */
    @Test fun theOtherSixStayDeclaredButUncomputed() {
        val calcs = UserDataSpecs.ALL.filter { it.kind == UDKind.CALC }
        assertEquals("سبع حاسبات", 7, calcs.size)
        for (s in calcs.filter { it.id != "hijriage" }) {
            assertNull("لسه بلا معادلة: ${s.id}", Calc.compute(s.id, s.fields.associateWith { 1L }))
        }
    }
}
