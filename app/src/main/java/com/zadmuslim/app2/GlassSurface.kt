/* جميع الحقوق محفوظة — دار حمزة للنشر والتوزيع */
/* © زاد المسلم · 2026 */
package com.zadmuslim.app2

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke

/**
 * الزجاج الحقيقي — نقطة الدخول اللي الشاشات بتستخدمها من الأول.
 *
 * عيب مقيس 2026-12-06: DesignTokens.GLASS كان مكتوب بـ٣ مستويات و`blurDp` جواه، والاستخدام الفعلي
 * في التطبيق كله = صفر. اتنفّذ بعدها طبقة واحدة. النهارده اتنقل لنظام v2 (DESIGN_V2.md §٢): **تلات
 * طبقات** — تدرّج الصبغة + حرف، لمعة داخلية ٦٪ من فوق لحد نص الارتفاع، وحرف سفلي ذهبي ١px بعتامة ٨٪.
 * الطبقات مرسومة في `drawBehind` واحد، مش في صناديق أطفال: صناديق الطبقات بتفرض قياس على الأب
 * (أول تنفيذ v2 ضخّم كل سطح زجاج لارتفاع الشاشة، والرندر مسكه).
 *
 * التنفيذ مبني على حاجة حقيقية: نفس الـbackdrop بيتـرسم مرتين، مرة حاد ومرة مموّه بـ`blurDp`
 * المأخوذ من التوكن، وبعدها الطبقات التلاتة.
 *
 * حد معروف ومعلن: `Modifier.blur` بيشتغل بـRenderEffect على أندرويد 12 (API 31) وما فوق؛
 * من 24 لـ30 الصبغة والحرف واللمعة بيظهروا والتمويه نفسه لأ. الرقم ده متسجل، مش متخمّن.
 */
/** المستوى بالاسم من التوكن الواحد؛ الاسم الغلط بيرجع "surface" ويسجّل، مش بيرمى. */
private fun glassLevel(name: String): DesignTokens.Glass =
    DesignTokens.GLASS.firstOrNull { it.level == name }
        ?: DesignTokens.GLASS.first().also { ErrLog.log("GLASS", "مستوى زجاج غير معروف: " + name) }

/**
 * @param level اسم مستوى الزجاج في DesignTokens.GLASS
 * @param backdrop اللي بيتـرسم ورا الزجاج؛ لو null الزجاج بيبقى صبغة بس (بدون تمويه) ومش بيتحسب زجاج حقيقي
 */
@Composable
fun GlassSurface(
    level: String = "surface",
    backdrop: (@Composable () -> Unit)? = null,
    modifier: Modifier = Modifier,
    cornerDp: Int = 24,
    content: @Composable BoxScope.() -> Unit
) {
    val g = glassLevel(level)
    // الزاوية من مقياس النظام (RADIUS_ALLOWED): أى قيمة برّه المقياس بترجع ٢٤ وبتتسجل،
    // زى مستوى الزجاج المجهول فوق. فالزاوية بقت معامل مقيس، مش رقم مدفون.
    val corner = if (DesignTokens.radiusOk(cornerDp)) cornerDp
        else 24.also { ErrLog.log("GLASS", "زاوية برّه مقياس النظام: " + cornerDp) }
    val shape = RoundedCornerShape(dpx(corner.toFloat()))
    val pal = zadPalette()
    val tint = pal.surface
    val rim = pal.border
    val hair = dpx(DesignTokens.HAIRLINE_DP.toFloat())

    Box(
        modifier
            .clip(shape)
            .drawBehind {
                val h = hair.toPx()
                // ١. السطح: تدرّج الصبغة فوق الخلفية.
                drawRect(
                    Brush.verticalGradient(
                        listOf(tint.copy(alpha = g.tintAlpha), tint.copy(alpha = g.tintAlpha * 0.6f))
                    )
                )
                // ٢. اللمعة الداخلية: ٦٪ من فوق بتخفت لصفر عند نص الارتفاع (تدرّج على السطح كله).
                drawRect(
                    Brush.verticalGradient(
                        0f to Color.White.copy(alpha = V2.Glass.HIGHLIGHT_ALPHA),
                        V2.Glass.HIGHLIGHT_FRACTION to Color.White.copy(alpha = 0f),
                        1f to Color.White.copy(alpha = 0f),
                    )
                )
                // ٣. الحافة السفلية: ذهبي ١px بعتامة ٨٪ — الحافة بس، مش عنصر تأكيد.
                drawRect(
                    pal.primary.copy(alpha = V2.Glass.BOTTOM_GOLD_ALPHA),
                    topLeft = Offset(0f, size.height - h),
                    size = Size(size.width, h),
                )
                // الحرف: ١px فوق كل الطبقات.
                drawRect(
                    rim.copy(alpha = g.rimAlpha),
                    topLeft = Offset(h / 2f, h / 2f),
                    size = Size(size.width - h, size.height - h),
                    style = Stroke(h),
                )
            }
    ) {
        if (backdrop != null) {
            Box(Modifier.matchParentSize()) { backdrop() }
            Box(Modifier.matchParentSize().clip(shape).blur(dpx(g.blurDp.toFloat()))) { backdrop() }
        }
        Box(Modifier.padding(dpx(DesignTokens.SCREEN_MARGIN.toFloat())), content = content)
    }
}
