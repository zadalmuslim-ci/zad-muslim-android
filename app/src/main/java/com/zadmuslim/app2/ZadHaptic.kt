package com.zadmuslim.app2

import android.content.Context
import android.os.Build
import android.provider.Settings
import android.view.HapticFeedbackConstants
import android.view.View
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.platform.LocalView

/**
 * الإحساس الفيزيائى للأزرار — بند «أزرار بإحساس فيزيائي».
 *
 * قبل الملف ده كان البحث في الشجرة كلها عن `HapticFeedback` أو `performHapticFeedback` أو `Vibrator`
 * بيرجع **صفر**. يعنى الزرار كان بينزل ٢dp ويرجع، بس الصابع مش حاسس بحاجة.
 *
 * قواعد الكود ده:
 *  - **`View.performHapticFeedback` بس**، مش `Vibrator`: `Vibrator` محتاج صلاحية `VIBRATE` وده بيوسّخ
 *    المانيفست، والـ`performHapticFeedback` بيحترم إعداد النظام لوحده ومش محتاج صلاحية.
 *  - **إعداد النظام بيتحترم مرتين**: مرة إحنا بنقراه ([enabled]) ومرة النظام نفسه بيحترمه.
 *  - **صفر كراش**: أى نداء جوّه [Guard.safe]، ولو الجهاز مش بيدعم بيرجع `false` بهدوء.
 *  - **الأزرار الحرجة ليها إحساس مختلف** مش نفس النقرة: [HapticKind.CRITICAL] بيستخدم REJECT
 *    و[HapticKind.COMMIT] بيستخدم CONFIRM (أندرويد ٣٠+)، وتحته LONG_PRESS.
 */
enum class HapticKind {
    /** نقرة عادية: تنقّل، فتح شاشة، تبديل. */
    TAP,

    /** تنفيذ أو تأكيد: حفظ، إرسال، تشغيل حساب. */
    COMMIT,

    /** ضغط مطوّل أو اختيار ثقيل. */
    LONG,

    /** فعل خطير: حذف، مسح، إلغاء نهائى. */
    CRITICAL
}

object ZadHaptic {
    const val SETTING = Settings.System.HAPTIC_FEEDBACK_ENABLED

    /** هل المستخدم سايب الاهتزاز شغّال في إعدادات النظام؟ لو القراءة فشلت بنعتبره شغّال. */
    fun enabled(ctx: Context): Boolean = Guard.safe("haptic-enabled", true) {
        Settings.System.getInt(ctx.contentResolver, SETTING, 1) == 1
    }

    /** ثابت النظام المناسب لكل نوع. النسخة القديمة بترجع LONG_PRESS بدل CONFIRM/REJECT. */
    fun constant(kind: HapticKind): Int = when (kind) {
        HapticKind.TAP -> HapticFeedbackConstants.KEYBOARD_TAP
        HapticKind.LONG -> HapticFeedbackConstants.LONG_PRESS
        HapticKind.COMMIT ->
            if (Build.VERSION.SDK_INT >= 30) HapticFeedbackConstants.CONFIRM else HapticFeedbackConstants.LONG_PRESS
        HapticKind.CRITICAL ->
            if (Build.VERSION.SDK_INT >= 30) HapticFeedbackConstants.REJECT else HapticFeedbackConstants.LONG_PRESS
    }

    /**
     * بينفّذ الاهتزاز. بيرجع `false` (وبيسكت) لو: مفيش View، أو الإعداد مقفول، أو الجهاز مش بيدعم.
     * كل نداء من أى زرار في التطبيق بيعدّى من هنا — ده اللى التست بيقيسه.
     */
    fun fire(view: View?, kind: HapticKind = HapticKind.TAP): Boolean {
        if (view == null) return false
        if (!enabled(view.context)) return false
        return Guard.safe("haptic-fire", false) { view.performHapticFeedback(constant(kind)) }
    }
}

/**
 * زرار نصّى بإحساس: نفس `TextButton` بالحرف، بس النداء بيعدّى على [ZadHaptic] قبل الأكشن.
 * الاسم مختلف قصدًا (`ZadTextButton`) عشان التست يثبت إن مفيش `TextButton` خام فاضل في الشاشات.
 */
@Composable
fun ZadTextButton(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    kind: HapticKind = HapticKind.TAP,
    content: @Composable RowScope.() -> Unit,
) {
    val view = LocalView.current
    TextButton(
        onClick = {
            ZadHaptic.fire(view, kind)
            onClick()
        },
        // 2026-12-12 (قاعدة آبل ١): Material بيدي TextButton ارتفاع ٤٠dp (ButtonDefaults.MinHeight
        // في material3 1.3.0)، وده تحت الأرضية. الحد هنا في التعريف، فكل الـ١٤٨ نداء بياخده مرة واحدة.
        modifier = modifier.heightIn(min = dpx(DesignTokens.TOUCH_MIN_DP.toFloat())),
        enabled = enabled,
        content = content
    )
}

/** نفس الفكرة للزرار الممتلئ — الجسم واحد في ZadButtonSurface فمفيش نسختين من نفس الشكل. */
@Composable
fun ZadFilledButton(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    kind: HapticKind = HapticKind.TAP,
    /** تعبئة بديلة — بتتسلّم لـ[ZadButtonSurface] زي ما هي. `null` = لون السمة الأساسي. */
    container: androidx.compose.ui.graphics.Color? = null,
    content: @Composable RowScope.() -> Unit,
) {
    ZadButtonSurface(onClick = onClick, modifier = modifier, enabled = enabled, kind = kind, container = container, content = content)
}


/**
 * شريط الإجراء الأساسي في نص الشاشة السفلي (نهج One UI / سامسونج): الإجراء اللي بيقفل الشاشة
 * (حفظ · استيراد · بدء) بيتثبّت تحت في مدى الإبهام، مش في النص العلوي.
 *
 * القاعدة اللي الشاشة بتمشي عليها: المحتوى بياخد `weight(1f)` فوق، والشريط بيقعد على الحافة
 * السفلية، وارتفاعه ما يقلش عن ٤٨dp (نفس توكن اللمس) فالزرار ما بيصغرش مع أي نص.
 * البوابة G94 بتقرا المواضع: كل `ZadFilledButton` لازم يكون مصنّف، واللي مصنّف «تحت» لازم
 * يكون جوّه الدالة دي.
 */
@Composable
fun ZadBottomAction(
    modifier: Modifier = Modifier,
    content: @Composable RowScope.() -> Unit,
) {
    Column(modifier.fillMaxWidth()) {
        Row(
            Modifier
                .fillMaxWidth()
                .heightIn(min = dpx(DesignTokens.TOUCH_TARGET_DP.toFloat()))
                .padding(
                    horizontal = dpx(ZadIdentity.space(4)),
                    vertical = dpx(ZadIdentity.space(2)),
                ),
            horizontalArrangement = Arrangement.Center,
            verticalAlignment = Alignment.CenterVertically,
            content = content,
        )
    }
}

/** نفس فكرة [ZadTextButton] بس بإطار OutlinedButton — SelfCheckScreen بيستخدمه أربع مرات. */
@Composable
fun ZadOutlinedButton(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    kind: HapticKind = HapticKind.TAP,
    content: @Composable RowScope.() -> Unit,
) {
    val view = LocalView.current
    OutlinedButton(
        onClick = { ZadHaptic.fire(view, kind); onClick() },
        modifier = modifier.heightIn(min = dpx(DesignTokens.TOUCH_MIN_DP.toFloat())),
        enabled = enabled,
        content = content,
    )
}
