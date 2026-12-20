/* جميع الحقوق محفوظة — دار حمزة للنشر والتوزيع */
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
        // كل وجه بيرجع للخط الافتراضي لو فشل — وده مقصود، بس بلا تسجيل كان الفشل بيبان كأن الخط «مختار».
        fun face(f: AppFont.Face, bold: Boolean) = try {
            AppFont.familyOf(ctx, f, bold)
        } catch (e: Throwable) {
            ErrLog.log("FONT", "familyOf " + f + " bold=" + bold + " failed: " + e.javaClass.simpleName)
            null
        }
        SkinCFonts(
            regular = face(AppFont.Face.SANS, false),
            bold = face(AppFont.Face.SANS, true),
            quran = face(AppFont.Face.QURAN, false),
        )
    }
}
