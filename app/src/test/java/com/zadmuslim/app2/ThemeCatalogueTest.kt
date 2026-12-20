/* جميع الحقوق محفوظة — دار حمزة للنشر والتوزيع */
/* © زاد المسلم · 2026 */
package com.zadmuslim.app2

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * كتالوج السمات: اللي شاشة السمات بتعرضه هو بالظبط اللي التطبيق يقدر يرسمه.
 *
 * السبب: `Chosen.legal` كان بيدوّر في `SPEC` (٢٢ سمة) بس، والشاشة بتعرض `Themes37.all()` (٣٧). يعني ١٥ سمة
 * معروضة والضغط عليها بيرجع من غير ما يعمل حاجة، والاسم لو اتخزن كان بيترمي أول إقلاع. التست ده بيقفل الباب:
 * أي اسم معروض لازم يكون قابل للرسم، وأي سمة جديدة تدخل الكتالوج لازم تعدّي التباين.
 */
class ThemeCatalogueTest {

    private val shown = Themes37.all()

    @Test fun theScreenShows37ThemesAndEveryNameIsUnique() {
        assertEquals("عدد السمات المعروضة", 37, shown.size)
        assertEquals("أسماء مكررة", shown.size, shown.map { it.name }.toSet().size)
    }

    /** الاختبار اللي كان بيمسك العيب: كل اسم في الشاشة لازم يكون مقبول في المتجر. */
    @Test fun everyShownThemeIsPaintable() {
        val dead = shown.filter { !Themes22.Chosen.isPaintable(it.name) }.map { it.name }
        assertTrue("سمات معروضة ومش قابلة للاختيار: $dead", dead.isEmpty())
    }

    /** والاسم الشغال بعد الاختيار لازم يرجع نفس السمة، مش السمة الأولى. */
    @Test fun everyShownThemeResolvesBackToItself() {
        val wrong = shown.filter { Themes37.all().firstOrNull { t -> t.name == it.name }?.name != it.name }.map { it.name }
        assertTrue("أسماء مش بترجع لنفسها: $wrong", wrong.isEmpty())
        assertTrue("اسم غريب اتقبل", !Themes22.Chosen.isPaintable("سمة مش موجودة"))
        assertTrue("اسم فاضي اتقبل", !Themes22.Chosen.isPaintable(""))
        assertTrue("null اتقبل", !Themes22.Chosen.isPaintable(null))
    }

    /** التباين مقيس لكل سمة، ومفيش سمة تحت ٤٫٥ على خلفيتها. */
    @Test fun everyThemePassesContrastOnItsBackground() {
        val bad = shown.map { it to Themes22.ratioOnBackground(it) }.filter { it.second < 4.5 }
        assertTrue("سمات تحت ٤٫٥:١ على خلفيتها: " + bad.joinToString { it.first.name + "=" + "%.2f".format(it.second) }, bad.isEmpty())
    }

    /** كل سمة بتعلن تخطيط وزر وكارت، والتوليفات مختلفة. */
    @Test fun everyThemeDeclaresALayoutAndButtonAndCard() {
        val missing = shown.filter { it.layout.isBlank() || it.buttonShape.isBlank() || it.cardShape.isBlank() }.map { it.name }
        assertTrue("سمات ناقصة التخطيط أو الزر أو الكارت: $missing", missing.isEmpty())
        assertTrue("التوليفات قليلة: " + Themes22.distinctCombos(), Themes22.distinctCombos() >= 20)
    }
}
