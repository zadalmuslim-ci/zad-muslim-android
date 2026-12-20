/* © زاد المسلم · 2026 */
package com.zadmuslim.app2

import android.os.Build
import android.os.PowerManager
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight

/**
 * نظام الزجاج — بند M4. قبل الملف ده كان «الزجاج» توكنز في DesignTokens بس وصفر سطر رسم.
 *
 * البنية طبقتين:
 *  ١. [GlassBackdrop] — طبقة بلوبات ملوّنة وراء المحتوى، عليها Modifier.blur حقيقي (RenderEffect) من API 31.
 *  ٢. [zadGlass] — البانل نفسه: صبغة شفافة + إطار مضىء + لمعان علوى، فالبلوب المميع يبان من خلاله.
 *
 * قيود محمد الملزمة، وكلها في الكود ده:
 *  - سقف الطبقات المميّعة في الشاشة: [Glass.Budget] بعدّاد = [DesignTokens.MAX_BLUR_LAYERS] (٣). أي طبقة زيادة
 *    بتترفض وبتتسجّل، والبانل يرسم مصمت.
 *  - وضع توفير الطاقة: [Glass.powerSave] بيقرا PowerManager.isPowerSaveMode؛ لما يكون شغّال الزجاج كله بيرسم
 *    مصمت (صفر blur، صفر طبقات زيادة).
 *  - صفر blur تحت نص القرآن والحديث: القارئات (QuranScreens/Hadith/Tafsir/Hisn/QScreens/DisplayModes/Reader)
 *    لا تستدعى zadGlass ولا GlassBackdrop أصلًا، والبوابة G33 بتفشل لو حد ضافها هناك.
 *  - AGSL/RuntimeShader غير مستخدم: اللمعان والإطار مرسومين بـBrush عادي، فمفيش كود محتاج API 33.
 *    المسار الحقيقي للـblur هو Modifier.blur (RenderEffect) من API 31، وتحته (24–30) بديل إجباري:
 *    صبغة أعلى + إطار أقوى بلا أي استدعاء غير متاح.
 */
object Glass {

    /** توفير الطاقة يطفى الزجاج. لو القراءة نفسها فشلت بنعتبره شغّال (المسار الآمن: مصمت). */
    fun powerSave(ctx: android.content.Context): Boolean =
        Guard.safe("glass-powersave", true) {
            val pm = ctx.getSystemService(android.content.Context.POWER_SERVICE) as? PowerManager
            pm?.isPowerSaveMode ?: true
        }

    /** Modifier.blur بيستخدم RenderEffect — متاح من API 31 (Android 12). تحته البديل المصمت. */
    fun realBlur(): Boolean = Build.VERSION.SDK_INT >= 31

    /**
     * عدّاد الطبقات المميّعة في الشاشة الواحدة. take() بترجع false فوق السقف، فيرسم البانل مصمتًا
     * بدل ما يكسر قاعدة البطارية — والتجاوز بيتسجّل.
     */
    class Budget(val max: Int = DesignTokens.MAX_BLUR_LAYERS) {
        var used = 0
            private set
        var overflow = 0
            private set

        fun take(): Boolean {
            if (used >= max) {
                overflow++
                ErrLog.log("GLASS", "blur layer budget ($max) exceeded; layer went solid")
                return false
            }
            used++
            return true
        }
    }
}

/** ميزانية زجاج واحدة لكل شاشة: بتتصنع في جذر الشاشة وتتمرّر لأي طبقة مميّعة. */
@Composable
fun rememberGlassBudget(max: Int = DesignTokens.MAX_BLUR_LAYERS): Glass.Budget = remember { Glass.Budget(max) }

/**
 * الطبقة الأولى: بلوبات ملوّنة مميّعة بـRenderEffect حقيقي (API 31+)، بتحجز خانة واحدة من الميزانية.
 * لو الميزانية خلصت، أو توفير الطاقة شغّال، أو النظام أقدم من 31: نفس البلوبات بترسم من غير blur.
 */
@Composable
fun GlassBackdrop(budget: Glass.Budget, colors: List<Color>, modifier: Modifier = Modifier) {
    val ctx = LocalContext.current
    val granted = remember { budget.take() }
    val blurOn = granted && !Glass.powerSave(ctx) && Glass.realBlur()
    // رقم التمويه من التوكن الواحد (DesignTokens.GLASS)، والاسم بيقول مصدره عشان بوابة G30 تقراه.
    val blurDp = DesignTokens.GLASS.getOrNull(1)?.blurDp ?: DesignTokens.MAX_BLUR_LAYERS
    Box(modifier.testTag("glass_backdrop")) {
        val anchors = listOf(Alignment.TopStart, Alignment.CenterEnd, Alignment.BottomStart)
        colors.forEachIndexed { i, c ->
            val anchor = anchors.getOrNull(i % anchors.size) ?: Alignment.Center
            Box(
                Modifier
                    .align(anchor)
                    .size(dpx(ZadIdentity.ORB_DP.toFloat()))
                    .then(if (blurOn) Modifier.blur(dpx(blurDp.toFloat())) else Modifier)
                    // دائرة بحافة صلبة كانت بتتقري كشكل غريب فوق المحتوى. التدرّج الشعاعي بيخلّيها
                    // إضاءة بتذوب في الخلفية: نفس العمق، بلا حافة.
                    .background(
                        androidx.compose.ui.graphics.Brush.radialGradient(
                            listOf(
                                c.copy(alpha = if (blurOn) DesignTokens.BLOB_ALPHA_BLURRED else DesignTokens.BLOB_ALPHA_FLAT),
                                c.copy(alpha = 0f)
                            )
                        ),
                        CircleShape
                    )
                    .testTag("glass_blob_$i")
            )
        }
    }
}

/**
 * الطبقة التانية: بانل زجاجي فوق الـbackdrop. مفيش فيه blur بنفسه (الطبقة المميّعة هي الـbackdrop)،
 * فمش بيستهلك من الميزانية. التدريس:
 *  - توفير طاقة ⇒ مصمت تمامًا.
 *  - API 31+ ⇒ صبغة شفافة (البلوب المميّع يبان منها) + إطار مضىء + لمعان علوى.
 *  - API 24–30 ⇒ بديل إجباري: صبغة أعلى وإطار أقوى، بلا أي استدعاء RenderEffect.
 */
@Composable
fun Modifier.zadGlass(level: DesignTokens.Glass, radiusDp: Int, tint: Color, rim: Color): Modifier {
    val ctx = LocalContext.current
    val solid = Glass.powerSave(ctx)
    val r = RoundedCornerShape(dpx((if (radiusDp >= 999) ZadIdentity.DOCK_RADIUS_DP else radiusDp).toFloat()))
    return when {
        solid -> this
            .clip(r)
            .background(tint.copy(alpha = 0.94f), r)
            .border(dpx(DesignTokens.HAIRLINE_DP.toFloat()), rim.copy(alpha = 0.22f), r)
        Glass.realBlur() -> this
            .clip(r)
            .background(
                Brush.verticalGradient(
                    listOf(tint.copy(alpha = level.tintAlpha + 0.10f), tint.copy(alpha = level.tintAlpha))
                ), r
            )
            .border(
                dpx(DesignTokens.HAIRLINE_DP.toFloat()),
                Brush.verticalGradient(
                    listOf(ThemeTokens.SPECULAR.copy(alpha = level.specularAlpha), rim.copy(alpha = level.rimAlpha))
                ), r
            )
        else -> this
            .clip(r)
            .background(tint.copy(alpha = 0.60f), r)
            .border(dpx(DesignTokens.HAIRLINE_DP.toFloat()), rim.copy(alpha = level.rimAlpha + 0.18f), r)
    }
}

/**
 * زجاج السطح المليان (الأزرار والتبويبات المختارة): تعبئة [fill] زي ما هي + لمعة علوية + إطار من نفس
 * توكن الزجاج. مفيش blur ومفيش RenderEffect، والنص بيفضل على تعبئة كاملة فتباينه ما بيتغيّرش.
 *
 * ليه مش [zadGlass]: ده بيصبغ السطح بشفافية `tintAlpha` (٠٫١)، وعلى زر بلون السمة ده بيمسح التعبئة
 * ويوقّع تباين `onPrimary`. الزر عايز شكل الزجاج (لمعة + إطار) مش شفافيته.
 */
@Composable
fun Modifier.zadGlassFill(level: DesignTokens.Glass, radiusDp: Int, fill: Color, rim: Color): Modifier {
    val r = RoundedCornerShape(dpx((if (radiusDp >= 999) ZadIdentity.DOCK_RADIUS_DP else radiusDp).toFloat()))
    return this
        .clip(r)
        .background(Brush.verticalGradient(listOf(ThemeTokens.SPECULAR.copy(alpha = level.specularAlpha * 0.55f), Color.Transparent)), r)
        .background(fill, r)
        .border(
            dpx(DesignTokens.HAIRLINE_DP.toFloat()),
            Brush.verticalGradient(listOf(ThemeTokens.SPECULAR.copy(alpha = level.specularAlpha), rim.copy(alpha = level.rimAlpha))),
            r,
        )
}


/**
 * زجاج حقل الإدخال — التنفيذ الواحد لحقول الكتابة كلها (بحث، سؤال، ختمة، تجويد…).
 *
 * الحقل بياخد شكل الزجاج (لمعة + إطار) وتعبئة أعلى شوية من البطاقة، عشان يبان حقلًا فوق أرضية الشاشة،
 * وبلا `blur` خالص: التمويه تحت نص بيتكتب = نص غير مقروء، وده السبب إن القارئات كلها `blurDp = 0`.
 * المستوى بيجي من [LocalGlassLevel] فالقراءة والشاشات العادية بياخدوا نفس قرار الشاشة.
 */
@Composable
fun Modifier.zadFieldGlass(radiusDp: Int = 14): Modifier {
    val c = zadPalette(ZadIdentity.current)
    val level = LocalGlassLevel.current ?: DesignTokens.GLASS.getOrNull(1) ?: DesignTokens.GLASS[0]
    return this.zadGlassFill(level, radiusDp, c.surface.copy(alpha = level.tintAlpha + 0.08f), c.primary)
}

/**
 * الكارت الزجاجى — بديل `Card` بنفس شكل النداء بالظبط، عشان التحويل يبقى سطر واحد عند كل موضع
 * (`Card(` ← `CardGlass(`) من غير ما كل ملف يجيب `CardDefaults` و`Color.Transparent` و`dp`.
 *
 * نفس ترتيب الرسم بتاع [ZadCard]: صبغة السمة + إطار + لمعة، وصفر RenderEffect — الطبقة المميّعة
 * هى الـbackdrop اللى ورا الشاشة، فالكارت مش بياخد خانة من ميزانية التمويه (G30).
 */
@Composable
fun CardGlass(
    modifier: Modifier = Modifier,
    radiusDp: Int = 16,
    content: @Composable ColumnScope.() -> Unit,
) {
    val c = zadPalette(ZadIdentity.current)
    val level = LocalGlassLevel.current ?: DesignTokens.GLASS.getOrNull(1) ?: DesignTokens.GLASS[0]
    val shape = RoundedCornerShape(dpx((if (radiusDp >= 999) ZadIdentity.DOCK_RADIUS_DP else radiusDp).toFloat()))
    Column(modifier.clip(shape).zadGlass(level, radiusDp, c.surface, c.primary)) { content() }
}

/**
 * أرضية البطاقة الحقيقية اللي النص بيتقري عليها: البلوب فوق تدرّج الخلفية، وبعدها صبغة البطاقة فوقهم،
 * بنفس ترتيب الرسم في [GlassBackdrop]. كل الأرقام من التوكنز، فالحساب هنا هو اللي بيترسم.
 */
object CardGround {
    /** أسوأ نهاية للتدرّج (الأقل تباينًا مع نص السمة) بعد البلوب والبطاقة، بصيغة hex. */
    fun worst(theme: Themes22.Theme22): String {
        val ends = listOf(theme.bgTop, theme.bgBottom).map { bg ->
            val blob = blend(theme.blob, DesignTokens.BLOB_ALPHA_BLURRED, bg)
            val card = blend(theme.surface, DesignTokens.CARD_TINT_MIN, blob)
            blend(theme.surface, DesignTokens.GLASS[0].tintAlpha, card)
        }
        return ends.minByOrNull { Themes22.contrast(theme.text, it) } ?: theme.surface
    }

    /** حبر مضمون على البطاقة على السمة دي: لون السمة لو كفاية، وإلا أقرب درجة منه بتوصل [min]. */
    fun ink(hex: String, theme: Themes22.Theme22, min: Double): Color =
        zadHex(Themes22.inkOn(hex, worst(theme), min))

    /** [fg] بصبغة [alpha] فوق [bg] — نفس معادلة الرسم، بصيغة hex. */
    fun blend(fg: String, alpha: Float, bg: String): String {
        val f = channels(fg)
        val b = channels(bg)
        val sb = StringBuilder("#")
        for (i in 0 until 3) {
            sb.append("%02X".format((f[i] * alpha + b[i] * (1 - alpha)).toInt().coerceIn(0, 255)))
        }
        return sb.toString()
    }

    private fun channels(hex: String): IntArray {
        val v = hex.removePrefix("#")
        return intArrayOf(
            v.substring(0, 2).toInt(16), v.substring(2, 4).toInt(16), v.substring(4, 6).toInt(16)
        )
    }
}

/**
 * أيقونة زجاجية إنتاجية (النسخة المكتملة من موكب IconMockupTest اللي كان test-only): ظل تلامس، سماكة سفلية،
 * وش متدرّج من لون السمة، ولمعان علوى. الحرف اللي جوّاها بيتاخد من عنوان القسم — مفيش نص مكتوب بالإيد هنا.
 */
@Composable
fun GlassIcon(tag: String, glyph: String, hue: Color, modifier: Modifier = Modifier) {
    Box(modifier.size(dpx(ZadIdentity.space(10))), contentAlignment = Alignment.Center) {
        Canvas(Modifier.fillMaxSize().testTag(tag)) {
            val corner = CornerRadius(dpx(ZadIdentity.space(4)).toPx())
            // ظل تلامس ناعم (عمق)
            drawRoundRect(
                ThemeTokens.SHADOW.copy(alpha = 0.20f),
                topLeft = Offset(dpx(ZadIdentity.space(0)).toPx(), dpx(ZadIdentity.space(1)).toPx()),
                size = Size(size.width - dpx(ZadIdentity.space(1)).toPx(), size.height - dpx(ZadIdentity.space(1)).toPx()),
                cornerRadius = corner
            )
            // حافة سفلية أغمق (سماكة)
            drawRoundRect(
                hue.copy(red = hue.red * 0.55f, green = hue.green * 0.55f, blue = hue.blue * 0.55f),
                topLeft = Offset(0f, dpx(ZadIdentity.space(0)).toPx()),
                size = Size(size.width, size.height - dpx(ZadIdentity.space(0)).toPx()),
                cornerRadius = corner
            )
            // الوش: تدرّج من لون السمة
            drawRoundRect(
                Brush.verticalGradient(listOf(hue.copy(alpha = 0.92f), hue.copy(alpha = 0.78f))),
                size = Size(size.width, size.height - dpx(ZadIdentity.space(1)).toPx()),
                cornerRadius = corner
            )
            // لمعان علوى (زجاج)
            drawRoundRect(
                Brush.verticalGradient(listOf(ThemeTokens.SPECULAR.copy(alpha = 0.38f), ThemeTokens.SPECULAR.copy(alpha = 0.0f))),
                size = Size(size.width, size.height / 2),
                cornerRadius = corner
            )
        }
        Text(glyph, color = ThemeTokens.SPECULAR, fontSize = spx(ZadIdentity.textSp(ZadIdentity.Role.TITLE)), fontWeight = FontWeight.Bold)
    }
}

/** لون hex موحّد لكل مسار الواجهة (كان مكررًا private في ملفين). */
internal fun zadHex(h: String): Color = Color(android.graphics.Color.parseColor(h))
