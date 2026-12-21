package com.zadmuslim.app2

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext

/**
 * بند M4: اللوح الزجاجى اللى بيشيل محتوى الشاشات المبنية بالإيد.
 *
 * كل شاشة غير قارئة بتتفتح جوه الـhost الموحّد (خلفية السمة + البلوب المميّع + الشريط العلوى الزجاجى)،
 * واللوح ده هو الطبقة الزجاجية اللى تحمل المحتوى نفسه: نفس مواصفات الزجاج المشحونة في
 * [DesignTokens.GLASS] (المستوى التانى «raised») ونفس صبغة السمة ونفس نصف قطر الكروت.
 *
 * مفيش blur جوه اللوح (الطبقة المميّعة هى الـbackdrop)، فمش بيستهلك من ميزانية
 * [DesignTokens.MAX_BLUR_LAYERS].
 *
 * القارئات مش بتستعمله: نصوصها الشرعية بتفضل على سطح مصمت (G33)، والحراسة في `glassFor`.
 */
/** هل احنا جوه لوح زجاج بالفعل؟ اللوح بيتحط مرة واحدة لكل شاشة، مش مرة لكل طبقة. */
private val LocalInGlassPage = compositionLocalOf { false }

/**
 * اللوح الزجاجي الوحيد اللي بيشيل محتوى الشاشة — مكوّن واحد بمعاملات، مش نسخة لكل شاشة.
 *
 * [id] بيحدّد المستوى تلقائيًا من [ZadChrome.levelFor]: القارئات بتاخد `blurDp = 0` وصبغة ٠٫٣٤ (شكل
 * الزجاج موجود، والتمويه غايب — فالنص الشرعي على أرضية مصمتة، قاعدة G33)، وغير القارئة المستوى الأول.
 *
 * **صفر blur جوه اللوح:** الطبقة المميّعة هي الـbackdrop اللي وراه في [ZadScreenHost]، فاللوح بيضيف
 * صبغة + إطار + لمعة بس. يعني استخدامه على ٩١ شاشة مش بيزوّد أي RenderEffect.
 *
 * **اللوح مش بيتكرر:** لو [ZadGlassPage] اتنادت جوه لوح تاني، بترسم المحتوى على طول — فالـ٣٠ شاشة
 * اللي ملفوفة صريح في `Screens.kt` واللف الجديد في الـhost مبيعملوش لوحين فوق بعض.
 */
@Composable
fun ZadGlassPage(
    id: String? = null,
    level: DesignTokens.Glass? = null,
    radiusDp: Int? = null,
    /** بطانة الصفحة حول اللوح. الرئيسية بتاخده `false`: لوحها بيغطي الشاشة زي ما كانت قبل كده،
     *  فالدوك والشريط بيفضلوا على الحرف ومفيش تغيير في التخطيط — الزجاج بس هو اللي بيتغيّر. */
    pageInset: Boolean = true,
    content: @Composable () -> Unit,
) {
    if (LocalInGlassPage.current) {
        content()
        return
    }
    val ctx = LocalContext.current
    val c = zadPalette(ZadIdentity.current)
    val theme = Theme22Material.active()
    val lvl = level ?: (id?.let { ZadChrome.levelFor(it) } ?: DesignTokens.GLASS.getOrNull(1) ?: DesignTokens.GLASS[0])
    val radius = radiusDp ?: theme.cardRadiusDp
    val padH = if (pageInset) dpx(ZadIdentity.space(3)) else dpx(0f)
    val padV = if (pageInset) dpx(ZadIdentity.space(1)) else dpx(0f)
    CompositionLocalProvider(LocalInGlassPage provides true) {
        if (Glass.powerSave(ctx)) {
            // توفير الطاقة: نفس السطح المصمت القديم بالحرف — مفيش زجاج بيتكلف رسم، ومفيش تغيير سلوك.
            Box(
                Modifier
                    .fillMaxSize()
                    .padding(horizontal = padH, vertical = padV)
                    .zadGlass(lvl, radius, c.surface, c.primary)
                    .padding(padH),
            ) {
                content()
            }
        } else {
            // الزجاج السائل: السطح بقى [GlassV2] (تلات طبقات: صبغة + لمعة + حافة ذهبية) واللوحة
            // بتوصل من [LocalV2] مشتقة من سمة الشاشة نفسها ([V2.Palette.withTheme])، فالحبر واللكنة
            // بيفضلوا بتوع السمة المقيسة (٤٫٥:١) مش بتوع لوحة v2 الافتراضية.
            val base = if (V2.luminance(V2.hex(theme.bgBottom)) < 0.4) V2.NIGHT else V2.DAY
            CompositionLocalProvider(LocalV2 provides base.withTheme(theme).withGlass(lvl.tintAlpha, lvl.rimAlpha)) {
                GlassV2(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(horizontal = padH, vertical = padV),
                    shape = RoundedCornerShape(dpx((if (radius >= 999) ZadIdentity.DOCK_RADIUS_DP else radius).toFloat())),
                    innerPadding = padH,
                    shadow = false,
                ) {
                    content()
                }
            }
        }
    }
}
