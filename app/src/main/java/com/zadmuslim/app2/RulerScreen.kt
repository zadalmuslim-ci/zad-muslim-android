/* © زاد المسلم · 2026 */
package com.zadmuslim.app2

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import zadcore.Ruler
import com.zadmuslim.app2.ui.Pad

/**
 * مسطرة ٢٠ سم على الشاشة. الطول بيتحسب من DisplayMetrics.xdpi الحقيقي (البوصة الفيزيائية) مش من
 * densityDpi المنطقي، والمعايرة اليدوية معامل محفوظ في CryptoStore بمفتاح rulercal.
 *
 * الألوان مقصودة ومقيسة: العلامات سودا على خلفية بيضا (تباين WCAG حوالي ١٩:١، والحد المطلوب ٤٫٥:١)،
 * وسُمك العلامات بالـdp (سنتيمتر ١dp · خمسة ٢dp · عشرة ٣dp)، وخط أساس أفقي واضح، وأرقام ٥·١٠·١٥·٢٠ تحت
 * علامات الخمسات.
 *
 * دقة الشاشة الحقيقية غير مقيسة لحد ما تتقاس بمسطرة فعلية على جهاز — والمعايرة اليدوية هي الطريق.
 */
@Composable
fun RulerScreen(tag: String = "ruler") {
    val ctx = LocalContext.current
    val dm = ctx.resources.displayMetrics
    val xdpi = dm.xdpi
    var calStep by remember { mutableIntStateOf(0) }
    val cal = remember(calStep) { RulerCal.load(ctx) }
    val perCm = Ruler.pxPerCm(xdpi, cal)
    val total = Ruler.cmToPx(Ruler.MAX_CM, xdpi, cal)
    val screenCm = Ruler.pxToCm(dm.widthPixels.toFloat(), xdpi, cal)
    Column(Modifier.fillMaxWidth().padding(Pad.s8)) {
        Text("مسطرة ٢٠ سم", style = MaterialTheme.typography.titleMedium, modifier = Modifier.testTag(tag + "_head"))
        val info = String.format(java.util.Locale.US, "xdpi=%.1f · بكسل/سم=%.2f · ٢٠ سم=%.1f بكسل · عرض الشاشة=%.1f سم", xdpi, perCm, total, screenCm)
        Text(arDigits(info), style = MaterialTheme.typography.labelSmall, modifier = Modifier.testTag(tag + "_info"))
        val scroll = rememberScrollState()
        Row(
            Modifier.fillMaxWidth().height(dpx(ScreenTokens.RULER_CANVAS_H_DP)).background(ThemeTokens.SPECULAR).horizontalScroll(scroll).testTag(tag + "_canvas"),
        ) {
            Canvas(Modifier.width((total / dm.density).dp).height(dpx(ScreenTokens.RULER_CANVAS_H_DP))) {
                val pxPerCm = Ruler.pxPerCm(xdpi, cal)
                val d = density
                val baseY = size.height - 18f * d
                val ink = Color(RulerColors.INK)
                drawLine(ink, Offset(0f, baseY), Offset(size.width, baseY), strokeWidth = 2f * d)
                var cm = 0
                while (cm <= Ruler.MAX_CM.toInt()) {
                    val x = cm * pxPerCm
                    if (x > size.width) break
                    val thick = when {
                        cm % 10 == 0 -> 3f
                        cm % 5 == 0 -> 2f
                        else -> 1f
                    }
                    val len = when {
                        cm % 10 == 0 -> 56f
                        cm % 5 == 0 -> 40f
                        else -> 24f
                    }
                    drawLine(ink, Offset(x, baseY - len * d), Offset(x, baseY), strokeWidth = thick * d)
                    if (cm % 5 == 0) {
                        drawIntoCanvas { canvas ->
                            val paint = android.graphics.Paint().apply {
                                color = RulerColors.INK
                                textSize = 14f * d
                                isAntiAlias = true
                                textAlign = android.graphics.Paint.Align.CENTER
                            }
                            canvas.nativeCanvas.drawText(cm.toString(), x, size.height - 2f * d, paint)
                        }
                    }
                    cm++
                }
            }
        }
        Row(Modifier.fillMaxWidth()) {
            ZadTextButton({ RulerCal.nudge(ctx, -0.005f); calStep++ }, Modifier.heightIn(min = dpx(DesignTokens.TOUCH_TARGET_DP.toFloat())).testTag(tag + "_minus")) { Text("أصغر") }
            ZadTextButton({ RulerCal.reset(ctx); calStep++ }, Modifier.heightIn(min = dpx(DesignTokens.TOUCH_TARGET_DP.toFloat())).testTag(tag + "_reset")) { Text("معايرة افتراضية") }
            ZadTextButton({ RulerCal.nudge(ctx, 0.005f); calStep++ }, Modifier.heightIn(min = dpx(DesignTokens.TOUCH_TARGET_DP.toFloat())).testTag(tag + "_plus")) { Text("أكبر") }
        }
        val calText = String.format(java.util.Locale.US, "معايرة يدوية: ×%.3f", cal) + " — قيس بمسطرة حقيقية وظبّط لحد ما الـ٢٠ سم يطابقوا"
        Text(arDigits(calText), style = MaterialTheme.typography.labelSmall, modifier = Modifier.testTag(tag + "_cal"))
        Text(
            "دقة الشاشة الحقيقية غير مقيسة لحد ما تتقاس بمسطرة على الجهاز — الرقم فوق حساب من xdpi.",
            style = MaterialTheme.typography.labelSmall,
            modifier = Modifier.testTag(tag + "_caveat"),
        )
    }
}

/** ألوان المسطرة — مقيسة في zadcore.Ruler.contrastRatio ومربوطة في التست. */
object RulerColors {
    const val INK = 0xFF101010.toInt()
    const val PAPER = 0xFFFFFFFF.toInt()
}

/** أرقام عربية-هندية محلية للملف ده (نفس نمط Calendars.kt وMonthGrid.kt: مساعد خاص بكل ملف). */
private fun arDigits(s: String): String = buildString {
    for (ch in s) append(if (ch in '0'..'9') ('\u0660' + (ch - '0')) else ch)
}

/** معايرة المسطرة: معامل محفوظ مشفّر، محدود بين ٠٫٧ و١٫٣. */
object RulerCal {
    private const val KEY = "rulercal"
    @Volatile private var cached: Float? = null

    fun load(ctx: android.content.Context): Float {
        cached?.let { return it }
        val raw = Guard.safe<String?>("rulercal-read", null) { CryptoStore.read(KEY)?.let { String(it) } }
        val v = Ruler.clampCalibration(raw?.toFloatOrNull() ?: 1f)
        cached = v
        return v
    }

    fun set(ctx: android.content.Context, v: Float): Boolean {
        val c = Ruler.clampCalibration(v)
        // 2026-12-13: المعايرة كانت بتتحفظ في الذاكرة قبل القرص، والنتيجة بتترمي.
        if (!Guard.safe("rulercal-write", false) { CryptoStore.writeNow(KEY, c.toString().toByteArray()) }) {
            WriteFaults.fail("ruler-cal")
            return false
        }
        cached = c
        return true
    }

    fun nudge(ctx: android.content.Context, delta: Float) = set(ctx, load(ctx) + delta)
    fun reset(ctx: android.content.Context) = set(ctx, 1f)
    fun forget() { cached = null }
}
