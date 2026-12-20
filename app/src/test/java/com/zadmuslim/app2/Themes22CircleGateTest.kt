/* © زاد المسلم · 2026 */
package com.zadmuslim.app2

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/**
 * بوابة «دايرة مركزية مش بلاطات متزحلقة» — المواصفة اللي اتقالت لمحمد.
 *
 * قبل 2026-12-13 الكود كان بيرسم `RoundedCornerShape(dpx(sh.radiusDp))` — **مستطيل بزوايا مدوّرة**،
 * ومفيش `CircleShape` في الملف خالص. يعني المواصفة كانت مخالفة في الكود، والاختبارات ماكانتش بتشوفها
 * لأنها بتقيس عدد السمات مش الشكل.
 *
 * البوابة دي بتقيس الشكل نفسه من المصدر: دايرة (`CircleShape`) · **عنصر مركزي واحد** جواها ·
 * والقطر مشتق من `radiusDp` (الـband = radius*2 + tile*2) · ومفيش رجوع للمستطيل في المعاينة.
 */
class Themes22CircleGateTest {

    private val src = File("src/main/java/com/zadmuslim/app2/Themes22Screen.kt").readText()

    @Test fun thePreviewIsACircleNotARoundedRectangle() {
        assertTrue("المعاينة لازم تستعمل CircleShape", src.contains("CircleShape"))
        assertTrue("الدايرة لازم تتقص بـclip(CircleShape)", src.contains(".clip(CircleShape)"))
    }

    @Test fun thereIsExactlyOneCentralElementInsideTheCircle() {
        assertEquals("عنصر مركزي واحد لكل صف", 1, Regex("_circle_center_").findAll(src).count())
        // 2026-12-14: الوسم في المصدر `${tag}_circle_$i` (بلا أقواس حوالين `i`)، والنمط القديم
        // كان بيدوّر على `_circle_${i}` فبقى صفر على كود سليم. النمط بقى على النص اللي بيتكتب فعلًا.
        assertEquals("دايرة واحدة لكل صف", 1, src.split("_circle_\$i").size - 1)
        // العنصر المركزي لازم يكون جوه حاوية الدايرة (contentAlignment = Center مرتين: الحاوية والدايرة).
        assertTrue("الدايرة بتوسّط اللي جواها", Regex("contentAlignment = Alignment\\.Center").findAll(src).count() >= 2)
    }

    @Test fun theDiameterComesFromTheThemeRadius() {
        assertTrue("الـband = radius*2 + tile*2 من radiusDp نفسه",
            src.contains("sh.radiusDp * 2 + tileDp * 2"))
        assertTrue("القطر بيتحسب من radiusDp مش رقم مكتوب بالإيد", src.contains("val band = dpx("))
    }

    @Test fun theSwatchPreviewIsNoLongerTheOnlyShape() {
        // 2026-12-14: الحظر على **الملف كله** بقى يحمرّ على استخدام سليم — حدود الصف وبلاطات اللون
        // (`Box(primary, shape, …)`) لسه بتستعمل `RoundedCornerShape(radiusDp)` عن قصد.
        // المقيس هنا هو المعاينة وحدها: البلوك اللي بيبدأ من `val band = dpx(` لحد سطر `t.layout`.
        val from = src.indexOf("val band = dpx(")
        assertTrue("بلوك المعاينة مش موجود — راجع البوابة قبل ما تعدّي", from >= 0)
        val block = src.substring(from).substringBefore("Text(t.layout")
        assertFalse("المعاينة رجعت مستطيل بزوايا مدوّرة", block.contains("RoundedCornerShape"))
        assertTrue("المعاينة مش دايرة", block.contains(".clip(CircleShape)"))
    }
}
