/*
 * زاد المسلم — © 2026
 * جميع الحقوق محفوظة لصاحب المشروع. الكود ده ملكه الشخصي، ومينسخش ولا يتوزع من غير إذنه.
 */
package com.zadmuslim.app2

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 2026-12-13: مصفوفة التباين الكاملة — ٢٢ سمة × (background · surface · paper · gold) × (نص · نص خفيف).
 *
 * **ليه التست ده موجود:** `Themes22Test` كان بيقيس حبر على `background` و`surface` بس. يعني الورق
 * (`paper` = تدرّج أعلى الخلفية) والذهبي (تعبئة الشيبس اللي النص بيقعد فوقها) كانوا **بره القياس** —
 * وده بالظبط المكان اللي محمد بيقرا فيه.
 *
 * **القاعدة:** أي تركيبة تحت حدها ⇒ FAIL بالاسم: السمة · الأرضية · الدور · اللون · النسبة · الحد.
 * صفر استثناءات وصفر قائمة بيضاء.
 *
 * **الذهبي مش أرضية نص بالحبر:** الشجرة بترسم على الذهبي النص بلون `p.bg` (١٠ مواضع: `if (on) p.bg
 * else p.inkSoft` في AdhanSettingsUi · AdhkarScreen · HajjGuideUi · PrayerTrackUi · ReadingSection ·
 * SkinC). فالصف الذهبي بيقيس اللي بيترسم فعلًا. وحبر على ذهبي مستحيل رياضيًا مع `bg` على نفس الذهبي:
 * الاتنين مش بيحصلوا مع بعض، فالمقاس هو اللي بيحصل.
 *
 * **الأرقام قبل الإصلاح (مقيسة على الشجرة):** ٥ سمات بتكتب نص على الذهبي تحت ٤٫٥ (ليمون ٣٫٠١ ·
 * ربيع ٣٫٣٩ · يشم ٣٫٥١ · محيط ٤٫٠٠ · ليل ٤٫٤٦)، والذهبي كنص/أيقونة على `surface` ٢٫٧٠ في ليمون.
 * الحساب بقى في `Themes22.goldFor` بحد `GOLD_MIN`، والتست ده بيقيس نفس الدالة اللي الشاشات بتستخدمها.
 */
class Themes22ContrastMatrixTest {

    private class Row(
        val theme: String, val ground: String, val role: String,
        val ink: String, val ratio: Double, val min: Double,
    )

    /** المصفوفة على الكتالوج اللي التطبيق بيرسم منه فعلًا (`Themes41.all()`، وفيه الـ٢٢). */
    private fun matrix(themes: List<Themes22.Theme22>): List<Row> {
        val rows = ArrayList<Row>()
        for (t in themes) {
            val ink = Themes22.inkFor(t)
            val soft = Themes22.inkSoftFor(t)
            val gold = Themes22.goldFor(t)
            val grounds = listOf("background" to t.background, "surface" to t.surface, "paper" to Themes22.paperFor(t))
            for ((gn, g) in grounds) {
                rows.add(Row(t.name, gn, "نص", ink, Themes22.contrast(ink, g), Themes22.INK_MIN))
                rows.add(Row(t.name, gn, "نص خفيف", soft, Themes22.contrast(soft, g), Themes22.SOFT_MIN))
            }
            // على الذهبي: النص اللي بيترسم هو bg (مش الحبر) — بنفس دورين: تسمية (٤٫٥) ووصفي (٣٫٠).
            rows.add(Row(t.name, "gold", "نص", t.background, Themes22.contrast(t.background, gold), Themes22.INK_MIN))
            rows.add(Row(t.name, "gold", "نص خفيف", t.background, Themes22.contrast(t.background, gold), Themes22.SOFT_MIN))
        }
        return rows
    }

    @Test fun everyThemeByGroundByInkMeetsItsThreshold() {
        val themes = Themes41.all()
        val rows = matrix(themes)
        val bad = rows.filter { it.ratio < it.min }
        val table = rows.joinToString("\n") {
            "CONTRAST|%s|%s|%s|%s|%.2f|%.1f".format(it.theme, it.ground, it.role, it.ink, it.ratio, it.min)
        }
        println(table)
        println("CONTRAST_ROWS=%d THEMES=%d FAILED=%d".format(rows.size, themes.size, bad.size))
        val worst = rows.minByOrNull { it.ratio - it.min }
        if (worst != null) {
            println("CONTRAST_WORST=%s|%s|%s|%.2f|min=%.1f".format(worst.theme, worst.ground, worst.role, worst.ratio, worst.min))
        }
        assertEquals(
            "تباين تحت الحد: " + bad.joinToString(" · ") {
                "%s/%s/%s %s = %.2f < %.1f".format(it.theme, it.ground, it.role, it.ink, it.ratio, it.min)
            },
            0, bad.size,
        )
        // ٤ أرضيات × ٢ دور = ٨ صفوف لكل سمة — العدد نفسه اتقيس، مش عيّنة.
        assertEquals("عدد الصفوف لازم يكون ٨ × عدد السمات", themes.size * 8, rows.size)
    }

    /** الذهبي بيتعبّى وراه، فحدوده: النص اللي فوقه ٤٫٥، وكتعبئة/نص على الورق ٣٫٠ (مكوّن غير نصي). */
    @Test fun goldClearsItsOwnTwoUses() {
        val bad = ArrayList<String>()
        for (t in Themes41.all()) {
            val gold = Themes22.goldFor(t)
            val onGold = Themes22.contrast(t.background, gold)
            val goldOnSurface = Themes22.contrast(gold, t.surface)
            val goldOnPaper = Themes22.contrast(gold, Themes22.paperFor(t))
            if (onGold < Themes22.INK_MIN) bad.add("${t.name}: bg on gold = $onGold")
            if (goldOnSurface < Themes22.SOFT_MIN) bad.add("${t.name}: gold on surface = $goldOnSurface")
            if (goldOnPaper < Themes22.SOFT_MIN) bad.add("${t.name}: gold on paper = $goldOnPaper")
        }
        assertEquals("الذهبي تحت حده: $bad", 0, bad.size)
    }

    /** كاناري: المصفوفة نفسها لازم تحمر على تركيبة سيئة — وإلا التست أخضر بلا معنى. */
    @Test fun theMatrixReddensOnABadPair() {
        val white = "#FFFFFF"
        assertTrue("أبيض على أبيض لازم يفشل", Themes22.contrast(white, white) < Themes22.INK_MIN)
        val inkOnWhite = Themes22.inkFor(Themes22.Theme22("كاناري", "#000000", white, white, text = white))
        assertTrue("حبر أبيض على خلفية بيضاء مش المفروض يفضل أبيض", inkOnWhite != white)
        assertTrue("الحبر المشتق لازم يعدّي الحد", Themes22.contrast(inkOnWhite, white) >= Themes22.INK_MIN)
    }
}
