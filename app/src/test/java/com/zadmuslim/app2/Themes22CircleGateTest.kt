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
        assertEquals("دايرة واحدة لكل صف", 1, Regex("_circle_\\$\\{i\\}").findAll(src).count())
        // العنصر المركزي لازم يكون جوه حاوية الدايرة (contentAlignment = Center مرتين: الحاوية والدايرة).
        assertTrue("الدايرة بتوسّط اللي جواها", Regex("contentAlignment = Alignment\\.Center").findAll(src).count() >= 2)
    }

    @Test fun theDiameterComesFromTheThemeRadius() {
        assertTrue("الـband = radius*2 + tile*2 من radiusDp نفسه",
            src.contains("sh.radiusDp * 2 + tileDp * 2"))
        assertTrue("القطر بيتحسب من radiusDp مش رقم مكتوب بالإيد", src.contains("val band = dpx("))
    }

    @Test fun theSwatchPreviewIsNoLongerTheOnlyShape() {
        // الشكل القديم كان بيستخدم radiusDp في مستطيل؛ لو رجع للمعاينة يبقى المواصفة اتكسرت تاني.
        assertFalse("مفيش مستطيل بزوايا مدوّرة في المعاينة",
            src.contains("RoundedCornerShape(dpx(sh.radiusDp.toFloat()))"))
    }
}
