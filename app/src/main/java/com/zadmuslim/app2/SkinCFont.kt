/* © زاد المسلم · 2026 */
package com.zadmuslim.app2

import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalContext

/**
 * خطوط شاشات اتجاه ج من [AppFont] — نفس الخطوط اللي التطبيق بيرسم بيها، من `assets/fonts`.
 *
 * **ليه الملف ده منفصل:** [SkinC] بلا أي API خاص بأندرويد، فبيترجم في التطبيق وفي الرندر من نفس
 * البايت. اللي بيربطه بسطح أندرويد هو الملف ده: Readex Pro للعرض والمتن (وزنين)، ونسخ مصحف فهد للنص
 * القرآني. `null` بيرجع لو الخط مش موجود، والشاشة بتقع على خط المنصة بدل ما تقع.
 */
@Composable
fun rememberSkinCFonts(): SkinCFonts {
    val ctx = LocalContext.current
    return remember(ctx) {
        SkinCFonts(
            regular = runCatching { AppFont.familyOf(ctx, AppFont.Face.SANS, false) }.getOrNull(),
            bold = runCatching { AppFont.familyOf(ctx, AppFont.Face.SANS, true) }.getOrNull(),
            quran = runCatching { AppFont.familyOf(ctx, AppFont.Face.QURAN, false) }.getOrNull(),
        )
    }
}
