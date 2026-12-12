/* © زاد المسلم · 2026 */
package com.zadmuslim.app2

import androidx.compose.material3.Typography
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight

/**
 * سطر الرجوع بتاع الخط: حطّه `false` والنص كله يرجع لخط المنصة، **والمقاسات تفضل زي ما هي**.
 * عشان لو Readex Pro كسر تخطيط (نص أطول/أقصر في صف فيه أيقونة)، الرجوع يبقى سطر واحد
 * مش تراجع عن الپاتش كله.
 */
private const val ZAD_FONT_ON = true

/**
 * تعريف الـTypography الواحد للتطبيق: أنماط Material3 كلهم بيقروا من سلّم الاتجاه نفسه
 * ([ZadIdentity.TypeScale]) — نفس الصفوف اللي [ZadType] و[ZadStyle] بيقروا منها.
 *
 * **ليه:** الشجرة مكانش فيها `Typography(` خالص، فـ٢٣٢ موضع `MaterialTheme.typography` كانوا
 * بيرسموا بمقاسات Material الافتراضية (١١ · ٢٢ · ٢٨ · ٥٧) جنب سلّم التطبيق — سلّمين في نفس الشاشة.
 * الوحدة اللي بتتقفل هنا **نمط واحد لكل نمط**، مش ٢٣٢ موضع.
 *
 * **التحويل (قرار المالك 2026-12-12):** كل نمط بياخد **دور** من الأدوار السبعة، والحجم والارتفاع
 * والوزن من صف الدور في الاتجاه المختار — على اتجاه ب: HEADLINE ٢٦ و LABEL ١٤ (الأرقام المطلوبة
 * بالحرف)، وعلى أ: ٢٤ و١٣، وعلى ج: ٢٥ و١٤. يعني النمط بيتنفّس مع الاتجاه زي باقي النظام،
 * مش رقم مثبّت على اتجاه واحد.
 */
@Composable
fun zadTypography(d: ZadIdentity.Direction = ZadIdentity.current): Typography {
    val ctx = LocalContext.current
    val theme = Theme22Material.active()
    val map = remember(ctx, theme.font, d.id) {
        // الخط بيتختار من وزن الدور: ٦٠٠+ بياخد ملف البولد (محور wght)، تحته العادي.
        // **والسلسلة كاملة**: Readex Pro **مش بيغطي ٧ من ٩ علامات في الرسم العثماني**
        // (مقيس بـfontTools: 0x6E2 · 0x6DF · 0x6DA · 0x6D6 · 0x6E5 …)، فلو مرّرنا الوجه
        // الأول لوحده نص الآية هيطلع مربعات. السلسلة هي `AppFont.chain` نفسها.
        // 2026-12-12: `FontFamily(Typeface, vararg Typeface)` مش موجود — الـresolver كان بيقع على
        // الـconstructor المحمي `FontFamily(canLoadSynchronously)`. الصح: `Font` من مسار الأصل،
        // والسلسلة كلها بتتحط في `FontFamily(vararg Font)` بالترتيب.
        fun familyFor(bold: Boolean): FontFamily {
            val fonts = AppFont.chain(theme).map { f ->
                Font(
                    path = if (bold) f.bold else f.regular,
                    assetManager = ctx.assets,
                    weight = if (bold) FontWeight.Bold else FontWeight.Normal,
                )
            }
            return FontFamily(*fonts.toTypedArray())
        }
        val regular = familyFor(false)
        val heavy = familyFor(true)
        fun style(r: ZadIdentity.Role): TextStyle {
            val s = d.type.of(r)
            val family: FontFamily? = if (ZAD_FONT_ON) (if (s.weight >= 600) heavy else regular) else null
            return TextStyle(
                fontFamily = family,
                fontSize = spx(s.size),
                lineHeight = spx(s.line),
                fontWeight = FontWeight(s.weight),
            )
        }
        Typography(
            displayLarge = style(ZadIdentity.Role.DISPLAY),
            displayMedium = style(ZadIdentity.Role.DISPLAY),
            displaySmall = style(ZadIdentity.Role.DISPLAY),
            headlineLarge = style(ZadIdentity.Role.HEADLINE),
            headlineMedium = style(ZadIdentity.Role.HEADLINE),
            headlineSmall = style(ZadIdentity.Role.HEADLINE),
            titleLarge = style(ZadIdentity.Role.HEADLINE),
            titleMedium = style(ZadIdentity.Role.BODY),
            titleSmall = style(ZadIdentity.Role.LABEL),
            bodyLarge = style(ZadIdentity.Role.BODY),
            bodyMedium = style(ZadIdentity.Role.LABEL),
            bodySmall = style(ZadIdentity.Role.CAPTION),
            labelLarge = style(ZadIdentity.Role.LABEL),
            labelMedium = style(ZadIdentity.Role.CAPTION),
            labelSmall = style(ZadIdentity.Role.CAPTION),
        )
    }
    return map
}
