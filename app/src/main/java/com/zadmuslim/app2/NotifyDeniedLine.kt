/* © زاد المسلم · 2026 */
package com.zadmuslim.app2

import android.content.Context
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag

/**
 * سطر إذن الإشعارات على الرئيسية.
 *
 * ليه هنا: تطبيق صلاة من غير إذن إشعارات = أذان وإقامة وتذكير جمعة **ما بيصوّتش**، وأندرويد ١٣+
 * بيلغي التنبيه نفسه بلا ما يقول حاجة. قبل ٢٠٢٦-١٢-١٢ كان الوحيد اللي بيعرف ده هو سطر في السجل،
 * والمستخدم ما كانش بيشوفه أبدًا.
 *
 * السطر بيسمّي الإذن بالحرف ([NotifyPaths.PERMISSION]) واللي المستخدم بيخسره ([NotifyPaths.LOSS])،
 * وفيه زرارين: طلب الإذن من النظام ([NotificationGate.step] بيقرر إذا كان الطلب متاح)، وزرار يفتح
 * شاشة معلومات التطبيق (`ACTION_APPLICATION_DETAILS_SETTINGS`).
 *
 * **الحالة بتتقرا كل رسم**، وبتتقرا تاني عند كل رجوع للتطبيق وعند نتيجة طلب الإذن — فالسطر بيختفي
 * أول ما الإذن يرجع من غير إعادة تشغيل.
 */
@Composable
fun NotifyDeniedLine() {
    val ctx = LocalContext.current
    var tick by remember { mutableStateOf(0) }
    val owner = ctx as? androidx.lifecycle.LifecycleOwner
    DisposableEffect(owner) {
        val obs = androidx.lifecycle.LifecycleEventObserver { _, e ->
            if (e == androidx.lifecycle.Lifecycle.Event.ON_RESUME) tick++
        }
        owner?.lifecycle?.addObserver(obs)
        onDispose { owner?.lifecycle?.removeObserver(obs) }
    }
    val canNotify = remember(tick) { PrayerAlarms.canNotify(ctx) }
    if (!canNotify) NotifyDeniedCard(ctx) { tick++ }
}

/** الكارت نفسه — مفصول عشان [NotifyDeniedLine] تفضل قراءة حالة صافية بلا عناصر واجهة. */
@Composable
private fun NotifyDeniedCard(ctx: Context, onStateMaybeChanged: () -> Unit) {
    val v = V2.forTheme(Theme22Material.active())
    val hair = dpx(V2.Shape.HAIRLINE.toFloat())
    val ask = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        ErrLog.log("NOTIFY", "POST_NOTIFICATIONS granted=" + granted)
        onStateMaybeChanged()
    }
    val step = NotificationGate.stepNow(ctx)
    Column(
        Modifier.fillMaxWidth()
            .padding(
                horizontal = dpx(DesignTokens.SCREEN_MARGIN.toFloat()),
                vertical = dpx(DesignTokens.SPACE[2].toFloat()),
            )
            .clip(V2.Shape.card())
            .background(v.card)
            .border(hair, v.gold, V2.Shape.card())
            .padding(v2space(3))
            .testTag("notify_denied_line"),
    ) {
        V2Type("الأذان مش هينبّه — إذن الإشعارات مقفول", V2.Role.LABEL, v.gold, tag = "notify_denied_title")
        V2Type(
            "الإذن: " + NotifyPaths.PERMISSION,
            V2.Role.CAPTION, v.ink2,
            modifier = Modifier.padding(top = dpx(V2.Space.S1.toFloat() / 2f)),
            tag = "notify_denied_permission",
        )
        V2Type(NotifyPaths.LOSS, V2.Role.CAPTION, v.ink2, tag = "notify_denied_lost")
        val lost = NotifySilence.line()
        if (lost.isNotEmpty()) V2Type(lost, V2.Role.CAPTION, v.ink3, tag = "notify_denied_silenced")
        Row(
            Modifier.fillMaxWidth().padding(top = v2space(2)),
            horizontalArrangement = Arrangement.spacedBy(dpx(V2.Space.S1.toFloat())),
        ) {
            // الطلب من النظام لما يكون متاح (أندرويد ١٣+). النظام نفسه هو اللي بيقرر يعرض الحوار أو لأ.
            if (step == NotificationGate.Step.REQUEST) {
                Box(
                    Modifier.clip(V2.Shape.pill())
                        .heightIn(min = dpx(DesignTokens.TOUCH_TARGET_DP.toFloat()))
                        .widthIn(min = dpx(DesignTokens.TOUCH_TARGET_DP.toFloat()))
                        .border(hair, v.gold, V2.Shape.pill())
                        .zadClickable {
                            if (!NotificationGate.markAsked(ctx)) ErrLog.log("STATE", "notify-asked not persisted")
                            NotificationGate.onRequestForTest?.invoke(NotificationGate.PERMISSION)
                            // إطلاق الحوار ممكن يرمي (سجل نتائج مش جاهز) — الطلب رفاهية، السطر مش رفاهية.
                            runCatching { ask.launch(NotificationGate.PERMISSION) }
                                .onFailure { ErrLog.log("NOTIFY", "permission launcher failed: " + it.javaClass.simpleName) }
                        }
                        .padding(horizontal = v2space(2), vertical = v2space(1))
                        .testTag("notify_denied_allow"),
                ) { V2Type("اسمح بالإشعارات", V2.Role.LABEL, v.gold) }
            }
            // المسار المباشر: شاشة معلومات التطبيق نفسها، اللي فيها مفتاح الإشعارات.
            Box(
                Modifier.clip(V2.Shape.pill())
                    .heightIn(min = dpx(DesignTokens.TOUCH_TARGET_DP.toFloat()))
                    .border(hair, v.gold.copy(alpha = 0.45f), V2.Shape.pill())
                    .zadClickable { NotificationGate.openAppDetails(ctx) }
                    .padding(horizontal = v2space(2), vertical = v2space(1))
                    .testTag("notify_denied_settings"),
            ) { V2Type("إعدادات التطبيق", V2.Role.LABEL, v.gold) }
        }
    }
}
