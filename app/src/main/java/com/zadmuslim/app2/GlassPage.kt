package com.zadmuslim.app2

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.ui.Modifier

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
    content: @Composable () -> Unit,
) {
    if (LocalInGlassPage.current) {
        content()
        return
    }
    val c = zadPalette(ZadIdentity.current)
    val theme = Theme22Material.active()
    val lvl = level ?: (id?.let { ZadChrome.levelFor(it) } ?: DesignTokens.GLASS.getOrNull(1) ?: DesignTokens.GLASS[0])
    CompositionLocalProvider(LocalInGlassPage provides true) {
        Box(
            Modifier
                .fillMaxSize()
                .padding(horizontal = dpx(ZadIdentity.space(3)), vertical = dpx(ZadIdentity.space(1)))
                .zadGlass(lvl, radiusDp ?: theme.cardRadiusDp, c.surface, c.primary)
                .padding(dpx(ZadIdentity.space(3))),
        ) {
            content()
        }
    }
}
