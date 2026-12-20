/* جميع الحقوق محفوظة — دار حمزة للنشر والتوزيع */
/* © زاد المسلم · 2026 */
package com.zadmuslim.app2

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

/** عمق الزجاج الحالي: صفر في جذر الشاشة، وبيزيد واحد لكل سطح زجاج جوه سطح. */
val LocalV2GlassDepth = staticCompositionLocalOf { 0 }

/**
 * الزجاج بتاع v2 — **تلات طبقات**، مش طبقة واحدة (DESIGN_V2.md §٢):
 *
 * ١. **السطح**: تدرّج الصبغة (أبيض ٥٫٥٪ ← ٣٫٣٪) فوق الخلفية، وحرفه ١px بلون أبيض ١٦٪.
 * ٢. **الطبقة الداخلية**: تدرّج خطي شفاف من فوق بارتفاع نص السطح وعتامة ٦٪ — ده اللي بيعمل إحساس
 *    إن الضوء جاي من فوق، وهو اللي كان ناقص في الزجاج القديم (كان لمعة ٢dp بس).
 * ٣. **الحافة السفلية**: حد داخلي ١px بلون الذهبي بعتامة ٨٪ — مش بيبان غير على الحواف، وبيدي
 *    الحافة السفلية دفء من غير ما يبقى «ذهب» في الشاشة (قاعدة الذهبي واحد للتأكيد).
 *
 * الطبقات التلاتة مرسومة في `drawBehind` واحد، **مش** في صناديق أطفال. السبب مقيس: أول تنفيذ حط
 * اللمعة في `Box.fillMaxHeight(0.5f)`، وده فرض على الأب إنه ياخد أقصى ارتفاع متاح، فكل سطح زجاج
 * (بلاطة، شريط سفلي) اتضخّم لعرض الشاشة وارتفاعها. الطبقات زينة مش محتوى: مبتشاركش في القياس.
 *
 * و[V2.Glass.MAX_NESTED] بيتفرض هنا وقت الرسم: الطبقة التالتة المتداخلة بتنزل سطح مصمت (مش زجاج)،
 * وبتتسجل في [V2GlassProbe] — فالقاعدة مقاسة على الشاشة الحقيقية، مش مكتوبة في تقرير بس.
 *
 * التمويه: لما يتبعت [backdrop]، الخلفية بتترسم مرتين — مرة حادة ومرة بـ[V2.Glass.BLUR_DP]. من غير
 * backdrop الزجاج بيبقى صبغة وحرف ولمعة (سطح على خلفية معروفة)، ومفيش استهلاك تمويه.
 */
@Composable
fun GlassV2(
    modifier: Modifier = Modifier,
    shape: Shape = V2.Shape.card(),
    innerPadding: Dp = dpx(V2.Space.S3.toFloat()),
    shadow: Boolean = true,
    backdrop: (@Composable () -> Unit)? = null,
    content: @Composable BoxScope.() -> Unit,
) {
    val p = LocalV2.current
    val depth = LocalV2GlassDepth.current
    // اسم الرقم blurDp مش زينة: بوابة الزجاج (G30) بتقيس إن كل تمويه في الشجرة بياخد رقمه من
    // التوكن، مش رقم مكتوب في الشاشة.
    val blurDp = V2.Glass.BLUR_DP

    if (depth >= V2.Glass.MAX_NESTED) {
        // الطبقة التالتة المتداخلة: سطح مصمت بحد شعرة. مفيش زجاج تالت، والقرار متسجل.
        V2GlassProbe.onFlattened()
        Box(
            modifier.clip(shape).background(p.card).drawBehind {
                val h = dpx(V2.Glass.RIM_DP.toFloat()).toPx()
                drawRect(
                    p.cardEdge,
                    topLeft = Offset(h / 2f, h / 2f),
                    size = Size(size.width - h, size.height - h),
                    style = Stroke(h),
                )
            }
        ) {
            Box(Modifier.padding(innerPadding), content = content)
        }
        return
    }

    V2GlassProbe.onRendered(depth + 1)
    CompositionLocalProvider(LocalV2GlassDepth provides depth + 1) {
        Box(
            modifier
                .then(
                    if (shadow) {
                        Modifier.shadow(
                            elevation = dpx(p.shadowElevation.toFloat()),
                            shape = shape,
                            clip = false,
                            ambientColor = Color.Black.copy(alpha = p.shadowAlpha),
                            spotColor = Color.Black.copy(alpha = p.shadowAlpha),
                        )
                    } else {
                        Modifier
                    }
                )
                .clip(shape)
                .drawBehind {
                    val hair = dpx(V2.Glass.RIM_DP.toFloat()).toPx()
                    val tint = p.glassTint()
                    // ١. السطح: تدرّج الصبغة.
                    drawRect(
                        Brush.verticalGradient(
                            listOf(tint, tint.copy(alpha = p.glassTintAlpha * 0.6f))
                        )
                    )
                    // ٢. اللمعة الداخلية: ٦٪ من فوق، بتخفت لحد الصفر عند نص الارتفاع.
                    // التدرّج على ارتفاع السطح كله مش على مستطيل نص الارتفاع: المستطيل بيسيب حد
                    // حاد عند نهايته (مقيس في الرندر: هبوط ٢٣ مستوى مرة واحدة عند ٥٠٪) لأن آخر
                    // نقطة في التدرّج مش بتوصل صفر على حدود المستطيل.
                    drawRect(
                        Brush.verticalGradient(
                            0f to Color.White.copy(alpha = V2.Glass.HIGHLIGHT_ALPHA),
                            V2.Glass.HIGHLIGHT_FRACTION to Color.White.copy(alpha = 0f),
                            1f to Color.White.copy(alpha = 0f),
                        )
                    )
                    // ٣. الحافة السفلية الذهبية: ١px بعتامة ٨٪.
                    drawRect(
                        p.gold.copy(alpha = V2.Glass.BOTTOM_GOLD_ALPHA),
                        topLeft = Offset(0f, size.height - hair),
                        size = Size(size.width, hair),
                    )
                    // الحرف: ١px فوق كل الطبقات.
                    drawRect(
                        p.glassRim(),
                        topLeft = Offset(hair / 2f, hair / 2f),
                        size = Size(size.width - hair, size.height - hair),
                        style = Stroke(hair),
                    )
                }
        ) {
            if (backdrop != null) {
                Box(Modifier.matchParentSize()) { backdrop() }
                Box(Modifier.matchParentSize().blur(dpx(blurDp.toFloat()))) { backdrop() }
            }
            Box(Modifier.padding(innerPadding), content = content)
        }
    }
}
