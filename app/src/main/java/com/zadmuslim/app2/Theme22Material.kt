/* © زاد المسلم · 2026 */
package com.zadmuslim.app2

import androidx.compose.material3.ColorScheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.ui.graphics.Color

/**
 * السمة المختارة بقت بتوصل للواجهة فعلًا. قبل كده `MaterialTheme {}` كان بلا لون، فاختيار السمة مكانش بيغيّر
 * حاجة بره شاشة السمات — يعني ٢٢ سمة معروضة وصفر سمة مطبقة.
 * كل الألوان جايه من `Themes22.SPEC` (المصدر الوحيد)، والوضع (فاتح/غامق) من حقل `mode` بتاع السمة نفسها.
 */
object Theme22Material {
    /**
     * السمة الشغالة. بتتحل من [Themes37.all] — الكتالوج اللي شاشة السمات بتعرضه فعلًا — مش من SPEC وALL بس.
     * قبل كده الاسم لو كان من الـ١٥ الجديدة كان بيرجع null ويرسم SPEC[0]، يعني تختار «فضة» وتشوف السمة الأولى.
     */
    fun active(): Themes22.Theme22 =
        Themes37.all().firstOrNull { it.name == Themes22.Chosen.name }
            ?: Themes22.specByName(Themes22.Chosen.name)
            ?: Themes22.byName(Themes22.Chosen.name)
            ?: Themes22.SPEC[0]

    /**
     * 2026-12-20: المخطط بقى من **الأدوار السبعة** ([ThemeTokens.roles]) مش من الألوان الخام.
     *
     * الفرق مش تجميلي: قبل كده `onSurfaceVariant` كان بياخد نص السمة زي `onSurface` بالظبط، و`outline`
     * مكانش متحدد خالص، فـMaterial كان بيرسم حدوده بلونه الافتراضي (رمادي من مكتبته) وسط نظام ملوّن.
     * دلوقتي الحبر الثانوي والحد بييجوا من نفس التوكنز اللي الشاشات بتقرا منها.
     */
    fun scheme(t: Themes22.Theme22): ColorScheme {
        val r = ThemeTokens.roles(t)
        val primary = hex(r.accent)
        val accentSoft = hex(r.accentSoft)
        val background = hex(r.bg.flat)
        val surface = hex(r.surface)
        val onSurface = hex(r.text)
        return if (r.dark) darkColorScheme(
            primary = primary, onPrimary = hex(Themes22.onPrimary(t)),
            secondary = accentSoft, onSecondary = onSurface,
            background = background, onBackground = onSurface,
            surface = surface, onSurface = onSurface,
            surfaceVariant = hex(r.bg.bottom), onSurfaceVariant = hex(r.muted),
            outline = hex(r.line),
        ) else lightColorScheme(
            primary = primary, onPrimary = hex(Themes22.onPrimary(t)),
            secondary = accentSoft, onSecondary = onSurface,
            background = background, onBackground = onSurface,
            surface = surface, onSurface = onSurface,
            surfaceVariant = hex(r.bg.bottom), onSurfaceVariant = hex(r.muted),
            outline = hex(r.line),
        )
    }

    private fun hex(h: String): Color = Color(android.graphics.Color.parseColor(h))

    // onPrimary is not a fixed white any more: Themes22.onPrimary picks white or black from the fill's luminance,
    // so a pale primary gets dark ink instead of white on pale green at 1.35:1.
}
