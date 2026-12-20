/* © زاد المسلم · 2026 */
package com.zadmuslim.app2

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * السبعة توكنز — تست على نظام التصميم نفسه، مش على شاشة.
 *
 * اللي بيثبته:
 *  ١. كل سمة معروضة (٣٧) بتطلّع الأدوار السبعة كاملة وبقيم hex صحيحة — مفيش دور ناقص ولا سمة بلا حبر.
 *  ٢. **الذهبي مقروء في الوضعين**: ٤٫٥:١ على أرضية السمة، سواء كانت فاتحة أو غامقة. ده البند اللي
 *     كان بيخلي الذهبي غير مقروء على الورق الفاتح (‏#B48E50 على #FFFFFF = ٢٫٦٦:١).
 *  ٣. **اللكنة كنص صغير** ٤٫٥:١ في الـ٣٧ — قبل كده كانت ٣٫٠:١ (حد الرقم الكبير) وبتترسم تسمية ١٢sp.
 *  ٤. **الأرقام**: فوق ٢٤sp لاتينية، وعندها وتحت عربي-هندي، والتحويل في الاتجاهين صح.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [33, 34])
class Tokens7Test {

    private val catalogue = Themes41.all()

    @Test fun theCatalogueIs41AndEveryThemeExposesSevenRoles() {
        assertEquals("عدد السمات المعروضة", 41, catalogue.size)
        for (t in catalogue) {
            val r = ThemeTokens.roles(t)
            val roles = r.all()
            assertEquals("عدد الأدوار في «${t.name}»", 7, roles.size)
            for ((name, value) in roles) {
                assertTrue("دور فاضي «$name» في «${t.name}»", value.isNotBlank())
                assertTrue("قيمة مش hex «$name» = $value في «${t.name}»", Regex("^#[0-9A-Fa-f]{6}$").matches(value))
            }
            // الأدوار الستة المعلنة لازم تطلع من صف السمة نفسه، مش من نسخة تانية من البيانات.
            assertEquals("الحبر", t.text, r.text)
            assertEquals("اللكنة", t.primary, r.accent)
            assertEquals("السطح", t.surface, r.surface)
            assertEquals("الخلفية", t.background, r.bg.flat)
            assertEquals("الحد مشتق من الحبر", ThemeTokens.lineOf(t.text, t.background), r.line)
            assertEquals("الحبر الثانوي مشتق", ThemeTokens.mutedOf(t.text, t.background), r.muted)
        }
    }

    /** الذهبي: درجة للغامق ودرجة أغمق للفاتح، والاتنين مقيسين على أرضية السمة. */
    @Test fun goldIsReadableInBothModes() {
        var worst = 99.0
        var worstAt = ""
        for (t in catalogue) {
            val r = ThemeTokens.roles(t)
            val ratio = Themes22.contrast(r.gold, r.bg.flat)
            if (ratio < worst) { worst = ratio; worstAt = t.name }
            assertTrue("الذهبي على «${t.name}» = %.2f:1".format(ratio), ratio >= ThemeTokens.FLOOR_TEXT)
        }
        println("GOLD worst=%.2f at %s (floor %.1f)".format(worst, worstAt, ThemeTokens.FLOOR_TEXT))
        // الدرجتين مختلفتين فعلًا: توحيدهم كان بيرجّع عيب الوضع الفاتح.
        assertTrue("درجة الذهبي الفاتح لازم تكون أغمق من الغامق", Themes22.luminance(ThemeTokens.GOLD_LIGHT) < Themes22.luminance(ThemeTokens.GOLD_DARK))
    }

    @Test fun accentAsSmallTextClearsSmallTextFloor() {
        var worst = 99.0
        var worstAt = ""
        for (t in catalogue) {
            val r = ThemeTokens.roles(t)
            val ratio = Themes22.contrast(r.accentInk, r.bg.flat)
            if (ratio < worst) { worst = ratio; worstAt = t.name }
            assertTrue("اللكنة-كنص على «${t.name}» = %.2f:1".format(ratio), ratio >= ThemeTokens.FLOOR_TEXT)
        }
        println("ACCENT-INK worst=%.2f at %s".format(worst, worstAt))
    }

    /** الحبر الثانوي ثانوي فعلًا: أفتح من الأساسي، ومظبوط على ٤٫٥:١ في الـ٣٧. */
    @Test fun mutedIsActuallySecondaryAndStillReadable() {
        var worst = 99.0
        var worstAt = ""
        for (t in catalogue) {
            val r = ThemeTokens.roles(t)
            val ratio = Themes22.contrast(r.muted, r.bg.flat)
            if (ratio < worst) { worst = ratio; worstAt = t.name }
            assertTrue("الحبر الثانوي على «${t.name}» = %.2f:1".format(ratio), ratio >= ThemeTokens.FLOOR_TEXT)
            assertTrue("الحبر الثانوي = الحبر الأساسي في «${t.name}»", r.muted != r.text)
        }
        println("MUTED worst=%.2f at %s".format(worst, worstAt))
    }

    @Test fun everyInkOnItsGroundClearsTheBodyFloor() {
        val bad = catalogue.filter { Themes22.contrast(it.text, it.background) < 4.5 }.map { it.name }
        assertTrue("حبر تحت ٤٫٥ على أرضيته: $bad", bad.isEmpty())
    }

    // ---------------------------------------------------------------- الأرقام

    @Test fun bigNumbersAreLatinAndSmallOnesAreArabicIndic() {
        assertEquals("٠ فوق الحد", "٠", Digits.at(0, Digits.LATIN_ABOVE_SP))
        assertEquals("٠ تحته", "٠", Digits.at(0, 12f))
        assertEquals("٢٤ عند الحد (القاعدة: أكبر من ٢٤)", "٢٤", Digits.at(24, 24f))
        assertEquals("٢٥ فوق الحد", "25", Digits.at(25, 25f))
        assertEquals("٣٠ على ٥٧sp", "30", Digits.at(30, 57f))
        assertEquals("٠ على ٥٧sp — مش نقطة", "0", Digits.at(0, 57f))
    }

    @Test fun formattedTextFollowsTheSameRule() {
        assertEquals("وقت كبير", "05:12", Digits.at("٠٥:١٢", 34f))
        assertEquals("وقت صغير", "٠٥:١٢", Digits.at("٠٥:١٢", 12f))
        assertEquals("صفر كبير", "0 صفحة", Digits.at("٠ صفحة", 34f))
        assertEquals("تحويل لاتيني", "12/3", Digits.latin("١٢/٣"))
        assertEquals("مفيش أرقام", "الورد", Digits.latin("الورد"))
    }

    /** الحد نفسه معلن مرة واحدة: أي شاشة بتقراه من [Digits]، مش بتحسبه. */
    @Test fun theThresholdIsOneNumber() {
        assertEquals(24f, Digits.LATIN_ABOVE_SP, 0.001f)
        assertTrue("الحد لازم يكون أكبر من أكبر نص عادي (١٨) وأصغر من أصغر دور بطل (٣٠)", Digits.LATIN_ABOVE_SP > 18f && Digits.LATIN_ABOVE_SP < 30f)
    }
}
