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
     * السمة الشغالة. بتتحل من [Themes41.all] — الكتالوج اللي شاشة السمات بتعرضه فعلًا — مش من SPEC وALL بس.
     * قبل كده الاسم لو كان من الـ١٥ الجديدة كان بيرجع null ويرسم SPEC[0]، يعني تختار «فضة» وتشوف السمة الأولى.
     */
    fun active(): Themes22.Theme22 =
        Themes41.all().firstOrNull { it.name == Themes22.Chosen.name }
            ?: Themes22.specByName(Themes22.Chosen.name)
            ?: Themes22.byName(Themes22.Chosen.name)
            ?: Themes22.SPEC[0]

    fun scheme(t: Themes22.Theme22): ColorScheme {
        val primary = hex(t.primary)
        val accent = hex(t.accent)
        val background = hex(t.background)
        val surface = hex(t.surface)
        val onSurface = hex(t.text)
        return if (t.mode == "dark") darkColorScheme(
            primary = primary, onPrimary = hex(Themes22.onPrimary(t)),
            secondary = accent, onSecondary = onSurface,
            background = background, onBackground = onSurface,
            surface = surface, onSurface = onSurface,
            surfaceVariant = hex(t.bgBottom), onSurfaceVariant = hex(t.muted),
            // 2026-12-12: الخانات دي كانت على قيم Material الافتراضية (سوداء) فكل فاصل في التطبيق
            // كان خط أسود مش من الثيم.
            outline = hex(t.line), outlineVariant = hex(t.bgBottom),
        ) else lightColorScheme(
            primary = primary, onPrimary = hex(Themes22.onPrimary(t)),
            secondary = accent, onSecondary = onSurface,
            background = background, onBackground = onSurface,
            surface = surface, onSurface = onSurface,
            surfaceVariant = hex(t.bgBottom), onSurfaceVariant = hex(t.muted),
            // 2026-12-12: الخانات دي كانت على قيم Material الافتراضية (سوداء) فكل فاصل في التطبيق
            // كان خط أسود مش من الثيم.
            outline = hex(t.line), outlineVariant = hex(t.bgBottom),
        )
    }

    private fun hex(h: String): Color = Color(android.graphics.Color.parseColor(h))

    // onPrimary is not a fixed white any more: Themes22.onPrimary picks white or black from the fill's luminance,
    // so a pale primary gets dark ink instead of white on pale green at 1.35:1.
}
