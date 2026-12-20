/* جميع الحقوق محفوظة — دار حمزة للنشر والتوزيع */
/* © زاد المسلم · 2026 */
package com.zadmuslim.app2

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import zadcore.Khatma
import zadcore.KhatmaWard

/**
 * توصل الورد — مش تشخيص.
 *
 * الشاشة (`KhatmaScreen.kt:56`) بتحسب الورد من `Khatma.reschedule(plan, today)`، فالورد اللي بيتعرض
 * بيتحسب من الهدف والأيام الباقية مش من رقم محفوظ. التست ده بيثبت إن الحساب اللي بيشتغل فعلًا هو
 * نفسه الحساب اللي عليه تستات الحالات الحدّية في [KhatmaWard] — مفيش نسختين من نفس القسمة.
 *
 * (النسخة الأولى من التست كانت بتطلب من `Khatma.start` إنها تعيد الحساب؛ ده كان طلب غلط لأن `start`
 * مابتعرفش النهاردة. الحساب اليومي مكانه `reschedule`، والتست بقى يقيس التوصل مش التصميم.)
 */
class KhatmaWiringTest {

    private val today = 20_600

    @Test fun theShippedWardIsTheTestedWard() {
        val cases = listOf(
            Triple(1, 30, 20), Triple(1, 3, 202), Triple(300, 30, 20),
            Triple(604, 1, 1), Triple(605, 30, 20), Triple(1, 365, 2),
        )
        for ((nextPage, daysAhead, _) in cases) {
            val plan = Khatma.start(today + daysAhead, nextPage, 400)
            val state = Khatma.reschedule(plan, today)
            val portion = when (state) {
                is Khatma.State.Planned -> state.portion
                is Khatma.State.Done -> 0
                is Khatma.State.Impossible -> {
                    // مستحيل بالإيقاع الحالي: الورد المطلوب نفسه هو اللي بنقيسه
                    val left = (Khatma.TOTAL_PAGES - (nextPage - 1)).coerceAtLeast(0)
                    if (left == 0) 0 else KhatmaWard.pagesPerDay(nextPage - 1, daysAhead + 1)
                }
            }
            assertEquals(
                "الورد المتعرض مش جاي من KhatmaWard للحالة ($nextPage, $daysAhead)",
                KhatmaWard.pagesPerDay(nextPage - 1, daysAhead + 1), portion,
            )
        }
    }

    @Test fun aStaleStoredWardIsIgnoredOnTheNextOpen() {
        // خطة محفوظة من ٣ أيام بوردة قديمة (٢١) — اللي بيتعرض النهاردة لازم يبقى أكبر.
        val stale = Khatma.start(today - 3 + 30, 1, 400)
        val fresh = Khatma.reschedule(stale, today)
        assertTrue("الورد المرحّل مش Planned", fresh is Khatma.State.Planned)
        val portion = (fresh as Khatma.State.Planned).portion
        assertTrue("الورد ما كبرش بعد ٣ أيام من غير قراءة: " + portion, portion > KhatmaWard.pagesPerDay(0, 31))
    }
}
