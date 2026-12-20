/* © زاد المسلم · 2026 */
package com.zadmuslim.app2

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * نظام التصميم v2 — كل قاعدة صارمة في DESIGN_V2.md لها قياس هنا، بنفس الأرقام اللي بوابة
 * `tools/design_v2_gate.py` بتقيسها على الكود. الاتنين مش نسختين من نفس الحاجة: البوابة بتقرا
 * المصدر (ألوان مكتوبة بإيدي، مسافات برّه الشبكة، ذهبي زيادة)، والتست بيمسك القيم المحسوبة
 * (التباين، الحدود، الحركة) جوه التطبيق نفسه.
 *
 * التباين محسوب بـ[V2.contrast] — نفس صيغة WCAG 2.1 اللي في البوابة بالحرف — فالرقم في التقرير
 * والرقم في التست واحد.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [33])
class DesignV2Test {

    @Test
    fun twoPalettesAndEveryRoleMeetsItsContrastFloor() {
        assertEquals("لوحات v2 لازم اتنين: ليل ونهار", 2, V2.ALL.size)
        for (p in V2.ALL) {
            val ink = V2.contrast(p.ink, p.bg0)
            val ink2 = V2.contrast(p.ink2, p.bg0)
            val ink3 = V2.contrast(p.ink3, p.bg0)
            val gold = V2.contrast(p.gold, p.bg0)
            val goldOnCard = V2.contrast(p.gold, p.card)
            val onGoldFill = V2.contrast(p.goldInk, p.gold)
            assertTrue("${p.name}: حبر على الأرضية $ink < 4.5", ink >= V2.Rules.CONTRAST_INK)
            assertTrue("${p.name}: حبر٢ $ink2 < 4.5", ink2 >= V2.Rules.CONTRAST_INK)
            assertTrue("${p.name}: حبر٣ (تسميات) $ink3 < 3.0", ink3 >= V2.Rules.CONTRAST_LABEL)
            assertTrue("${p.name}: الذهبي كنص $gold < 4.5", gold >= V2.Rules.CONTRAST_INK)
            assertTrue("${p.name}: الذهبي على البطاقة $goldOnCard < 4.5", goldOnCard >= V2.Rules.CONTRAST_INK)
            assertTrue("${p.name}: النص على تعبئة ذهبية $onGoldFill < 4.5", onGoldFill >= V2.Rules.CONTRAST_INK)
        }
    }

    @Test
    fun everyThemeMapsOntoV2WithoutLosingContrast() {
        // الـ٢٢ سمة بتتحوّل لـv2: الوضع يحدد الأدوار، والسمة تحدد الخلفية واللكنة. اللكنة اللي
        // ما بتعديش ٤٫٥:١ على أرضية السمة بترجع لذهبي v2 المقيس، فمفيش سمة بتطلع نص مش مقروء.
        for (t in Themes22.SPEC) {
            val p = V2.forTheme(t)
            val ink = V2.contrast(p.ink, p.bg0)
            assertTrue("${t.name}: الحبر على أرضيتها $ink < 4.5", ink >= V2.Rules.CONTRAST_INK)
            assertTrue("${t.name}: الحبر على بطاقتها < 4.5", V2.contrast(p.ink, p.card) >= V2.Rules.CONTRAST_INK)
            assertEquals("${t.name}: الوضع لازم يفضل زي ما هو", t.mode == "dark", p.dark)
        }
    }

    @Test
    fun bridgeKeepsTheStrictestDirectionInkFloor() {
        // الاتجاهات التلاتة بتطلب أدنى تباين حبر ٧ / ١٠ / ٨ — يعني ١٠٫٠ هو السقف الصارم.
        // الجسر بيبني ZadIdentity.Palette من v2 بلا تعديل اتجاه، فلازم يعدّي الـ١٠ من نفسه.
        for (t in Themes22.SPEC) {
            val r = v2PaletteOf(t).roles
            assertTrue("${t.name}: حبر الجسر ${r.inkContrast} < ١٠٫٠", r.inkContrast >= 10.0)
            assertTrue("${t.name}: الحبر الباهت ${r.mutedContrast} < ٣٫٠", r.mutedContrast >= V2.Rules.CONTRAST_LABEL)
            assertTrue("${t.name}: الحبر على السطح المرفوع ${r.raiseContrast} < ٤٫٥", r.raiseContrast >= V2.Rules.CONTRAST_INK)
            assertTrue("${t.name}: صفحة مش hex: ${r.page}", r.page.length == 7 && r.page.startsWith("#"))
            assertTrue("${t.name}: سطح مش hex: ${r.surface}", r.surface.length == 7 && r.surface.startsWith("#"))
        }
    }

    @Test
    fun typeRolesStayInsideElevenAndThirty() {
        for (r in V2.Role.values()) {
            if (r.display) continue
            assertTrue("${r.name}: حجم ${r.size} برّه ١١..٣٠", r.size >= V2.Rules.TEXT_MIN && r.size <= V2.Rules.TEXT_MAX)
            assertTrue("${r.name}: ارتفاع سطر ${r.lineHeight} مش منطقي", r.lineHeight in 1.0f..2.1f)
        }
        // أرقام العرض هي الاستثناء الوحيد المسموح: ٣٠
        assertEquals(30f, V2.Role.DISPLAY.size, 0.01f)
        assertTrue(V2.Role.DISPLAY.display)
        // سطر المصحف ١٫٩٥ من المصدر
        assertEquals(1.95f, V2.Role.QURAN.lineHeight, 0.001f)
    }

    @Test
    fun spacingAndRadiiAreTheDocumentedScale() {
        assertArrayEqualsInt(intArrayOf(8, 12, 16, 24, 32), V2.Space.ALL)
        assertTrue("٧ مش على الشبكة", !V2.Space.onGrid(7))
        assertTrue("١٦ على الشبكة", V2.Space.onGrid(16))
        assertEquals(24, V2.Space.nearest(23))
        assertEquals(22, V2.Shape.CARD)
        assertEquals(999, V2.Shape.PILL)
        assertEquals(14, V2.Shape.ICON)
        assertTrue("استدارة ٢٣ برّه المقياس", !V2.Shape.ok(23))
    }

    @Test
    fun glassIsThreeLayersWithACapOfTwoNested() {
        assertEquals(18, V2.Glass.BLUR_DP)
        assertEquals(2, V2.Glass.MAX_NESTED)
        assertEquals(0.06f, V2.Glass.HIGHLIGHT_ALPHA, 0.0001f)
        assertEquals(0.08f, V2.Glass.BOTTOM_GOLD_ALPHA, 0.0001f)
        assertEquals(1, V2.Glass.RIM_DP)
        assertEquals(0.5f, V2.Glass.HIGHLIGHT_FRACTION, 0.0001f)
    }

    @Test
    fun motionIsCappedAtTwoHundredFiftyWithOneEasing() {
        assertTrue(V2.Motion.MAX_MS <= 250)
        for (ms in intArrayOf(V2.Motion.PRESS_MS, V2.Motion.ENTER_MS, V2.Motion.SWITCH_MS)) {
            assertTrue("مدة $ms > ${V2.Motion.MAX_MS}", V2.Motion.ok(ms))
        }
        assertTrue("٣٠٠ms مرفوضة", !V2.Motion.ok(300))
    }

    @Test
    fun dockAndGoldRulesAreTheDocumentedNumbers() {
        assertEquals(2, V2.Rules.GOLD_MAX)
        assertEquals(66, V2.Rules.DOCK_HEIGHT)
        assertEquals(18, V2.Rules.DOCK_MARGIN)
        assertEquals(18, V2.Rules.DOCK_INDICATOR_W)
        assertEquals(3, V2.Rules.DOCK_INDICATOR_H)
        assertEquals(11f, V2.Rules.TEXT_MIN, 0.001f)
        assertEquals(30f, V2.Rules.TEXT_MAX, 0.001f)
    }

    @Test
    fun iconGridIsTwentyFourAtStrokeOnePointNine() {
        assertEquals(24, V2.Icon.GRID)
        assertEquals(1.9f, V2.Icon.STROKE, 0.0001f)
        // كل أيقونة قسم معروفة لازم تلاقي أيقونتها من المجموعة الواحدة
        for (id in listOf("quran", "azkar", "settings", "tools", "library", "qibla", "prayer", "calendars")) {
            assertTrue("القسم $id مالوش أيقونة v2", V2Icon.forSection(id) != null)
        }
    }

    private fun assertArrayEqualsInt(expected: IntArray, actual: IntArray) {
        assertEquals("الطول", expected.size, actual.size)
        for (i in expected.indices) assertEquals("العنصر $i", expected[i], actual[i])
    }
}
