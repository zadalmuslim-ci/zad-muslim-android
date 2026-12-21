package com.zadmuslim.app2

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.semantics.Role

/**
 * الزرار الفيزيائى — بند ١١ من M4: عمق (ظل سفلى + لمعة علوية)، وبينزل تحت الصابع ٢dp ويرجع في أقل من خمستلث.
 * الثوابت (PRESS_DP / PRESS_MS / RADIUS_DP) هى اللى ZadButtonTest بيقيسها — ممنوع تتغير.
 *
 * M4 (بند الزراير): اللمعة العلوية كانت **مكتوبة ومسيبة** — [ZadButtonSpec.sheen] معرّفة ومش مستخدمة في أى سطر،
 * فالزرار كان ظل + غطس بلا اللمعة اللى بتدّى الإحساس الفيزيائى. الكود ده بيرسم الجسم بنفسه (تدرّج لمعة ← لون)
 * بدل `Button` الجاهز، فبقى فيه: ظل، لمعة، غطس ٢dp، ودور `Role.Button` لقارئ الشاشة.
 * صفر dp/sp مكتوب بالإيد (dpx)، وصفر blur — الزرار مش زجاج.
 */
object ZadButtonSpec {
    const val PRESS_DP = 2
    const val PRESS_MS = ZadMotion.DUR_FAST_MS
    /** احتياطى لو السمة رجّعت صفر. قيمة مسموحة (DesignSpec.RADIUS_ALLOWED) — قرار الوكيل 2026-12-07. */
    const val RADIUS_DP = 16

    fun sink(pressed: Boolean): Float = if (pressed) PRESS_DP.toFloat() else 0f
    fun elevation(pressed: Boolean): Float = if (pressed) 1f else 4f

    /** اللمعة: لون الحاوية مرفوع ناحية الأبيض، فبتتبع السمة. */
    fun sheen(container: Color): Color = Color(
        container.red + (1f - container.red) * 0.25f,
        container.green + (1f - container.green) * 0.25f,
        container.blue + (1f - container.blue) * 0.25f,
        0.55f
    )
}


/** الغطس: إزاحة رأسية بالـdp من قيمة الحركة. */
private fun Modifier.offsetY(dp: Float): Modifier = this.then(Modifier.offset(y = dpx(dp)))

/**
 * جسم الزرار الفيزيائى نفسه — مكان واحد بيرسم الظل واللمعة والغطس، بيستخدمه [ZadButton] وZadFilledButton
 * مع بعض. أى تغيير في الشكل بيتغيّر هنا بس، والأرقام كلها من [ZadButtonSpec].
 */
@Composable
fun ZadButtonSurface(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    kind: HapticKind = HapticKind.TAP,
    /**
     * تعبئة بديلة بدل لون السمة الأساسي — لزرار واحد له معنى ثابت (أحمر «اختبار كامل» في الإعدادات).
     * `null` = زي ما كان بالحرف: `c.primary` (أو سطح الشاشة لو السمة outlined).
     */
    container: Color? = null,
    content: @Composable androidx.compose.foundation.layout.RowScope.() -> Unit,
) {
    val view = LocalView.current
    val c = zadPalette(ZadIdentity.current)
    val theme = Theme22Material.active()
    val radius = theme.cardRadiusDp.takeIf { it in DesignTokens.RADIUS_ALLOWED } ?: ZadButtonSpec.RADIUS_DP
    val shape = RoundedCornerShape(dpx(radius.toFloat()))
    // 2026-12-12 (قرار الوكيل): `buttonStyle` بقى بيتنفّذ. قبل كده `Shape22.buttonStyle` كان بيتحسب
    // من `t.buttonShape` وصفر قارئ ليه — كل الـ٣٧ ثيم كانوا بيرسموا نفس الزرار الممتلئ.
    // outlined = أرضية السطح + إطار باللون الأساسي · flat/raised = تعبئة كاملة زي ما كان.
    val buttonStyle = Themes22.shapeFor(theme).buttonStyle
    val fill = when {
        !enabled -> (container ?: c.primary).copy(alpha = 0.38f)
        container != null -> container
        buttonStyle == "outlined" -> c.surface
        else -> c.primary
    }
    val src = remember { MutableInteractionSource() }
    val pressed by src.collectIsPressedAsState()
    // 2026-12-13: غطسة الزرار حركة — بتحترم «تقليل الحركة» من نفس المصدر.
    val sink by animateFloatAsState(
        if (pressed && enabled) ZadButtonSpec.sink(true) else 0f,
        MotionSpec.motionSpec(MotionSpec.LocalReduceMotion.current, tween(ZadButtonSpec.PRESS_MS)), label = "zad-button-sink"
    )
    Box(
        modifier
            .offsetY(sink)
            .shadow(dpx(ZadButtonSpec.elevation(pressed && enabled).toFloat()), shape, ambientColor = c.primary, spotColor = c.primary)
            // قرار الوكيل 2026-12-11: الزجاج في كل حاجة. الزر بياخد لمعة + إطار الزجاج من التوكن،
            // والتعبئة بتفضل كاملة فتباين onPrimary ما بيتغيّرش (زجاج مش شفافية).
            .zadGlassFill(
                LocalGlassLevel.current ?: DesignTokens.GLASS.getOrNull(1) ?: DesignTokens.GLASS[0],
                radius,
                fill,
                container ?: c.primary,
            )
            .then(if (enabled) Modifier.zadTouchRipple(src) else Modifier)
            .then(
                if (buttonStyle == "outlined") {
                    Modifier.border(dpx(DesignTokens.HAIRLINE_DP.toFloat()), c.primary, shape)
                } else Modifier
            )
            .clickable(
                interactionSource = src, indication = null, enabled = enabled,
                role = Role.Button,
                onClick = { ZadHaptic.fire(view, kind); onClick() }
            )
            // حد اللمس من التوكن، وبعد الـclickable: لو الحد قبلها، مساحة اللمس تفضل بحجم المحتوى.
            .defaultMinSize(minHeight = dpx(DesignTokens.TOUCH_TARGET_DP.toFloat()))
            .padding(horizontal = dpx(ZadIdentity.space(6)), vertical = dpx(ZadIdentity.space(4))),
        contentAlignment = Alignment.Center
    ) {
        androidx.compose.foundation.layout.Row(
            horizontalArrangement = androidx.compose.foundation.layout.Arrangement.Center,
            verticalAlignment = Alignment.CenterVertically,
            content = content
        )
    }
}
