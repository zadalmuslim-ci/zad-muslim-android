/* جميع الحقوق محفوظة — دار حمزة للنشر والتوزيع */
/* © زاد المسلم · 2026 */
package com.zadmuslim.app2

import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.ListItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import zadcore.ClockPlan
import com.zadmuslim.app2.ui.Pad

/**
 * شاشة المؤقّت والمنبّه: عدّ تنازلي بمُدد جاهزة، ومنبّه بساعة ودقيقة. التسليح كله في [ClockAlarms]،
 * والشاشة بتقرا المحفوظ عند الفتح فبتفضل صح بعد ما التطبيق يتقفل ويتفتح.
 */
@Composable
fun ClockScreen(tag: String = "clock", nowMillis: Long = System.currentTimeMillis()) {
    val ctx = LocalContext.current
    var saved by remember { mutableIntStateOf(0) }
    var hour by remember { mutableIntStateOf(6) }
    var minute by remember { mutableIntStateOf(0) }
    val s = remember(saved) { ClockAlarms.saved(ctx) }
    val remaining = if (s == null) 0L else ClockPlan.remaining(nowMillis, s.fireAt)
    Column(Modifier.fillMaxWidth().padding(Pad.s8), verticalArrangement = Arrangement.spacedBy(Pad.s8)) {
        Text("المؤقّت", style = MaterialTheme.typography.titleMedium, modifier = Modifier.testTag("${tag}_timerhead"))
        ListItem(
            headlineContent = { Text(if (s == null) "مفيش مؤقّت شغال" else "الباقي") },
            supportingContent = { Text(if (s == null) "—" else ClockPlan.countdown(remaining)) },
            modifier = Modifier.testTag("${tag}_remaining"),
        )
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(Pad.s8)) {
            for (sec in intArrayOf(60, 300, 1500)) {
                ZadTextButton(
                    { ClockAlarms.armTimer(ctx, nowMillis, sec); saved++ },
                    Modifier.heightIn(min = dpx(DesignTokens.TOUCH_TARGET_DP.toFloat())).testTag("${tag}_start_$sec"),
                ) { Text(if (sec < 60) "$sec ثانية" else "${sec / 60} دقيقة") }
            }
            ZadTextButton({ ClockAlarms.cancel(ctx); saved++ }, Modifier.heightIn(min = dpx(DesignTokens.TOUCH_TARGET_DP.toFloat())).testTag("${tag}_cancel")) {
                Text("إلغاء")
            }
        }
        Text("المنبّه", style = MaterialTheme.typography.titleMedium, modifier = Modifier.testTag("${tag}_alarmhead"))
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(Pad.s8)) {
            ZadTextButton({ hour = (hour + 1) % 24 }, Modifier.heightIn(min = dpx(DesignTokens.TOUCH_TARGET_DP.toFloat())).testTag("${tag}_h_plus")) { Text("ساعة +") }
            Text(arDigits(String.format(java.util.Locale.US, "%02d:%02d", hour, minute)),
                modifier = Modifier.weight(1f, fill = false).testTag("${tag}_time"),
                maxLines = 1, overflow = TextOverflow.Ellipsis, textAlign = TextAlign.Center)
            ZadTextButton({ minute = (minute + 5) % 60 }, Modifier.heightIn(min = dpx(DesignTokens.TOUCH_TARGET_DP.toFloat())).testTag("${tag}_m_plus")) { Text("دقيقة +") }
        }
        ZadTextButton({ ClockAlarms.armAlarm(ctx, nowMillis, hour, minute); saved++ }, Modifier.heightIn(min = dpx(DesignTokens.TOUCH_TARGET_DP.toFloat())).testTag("${tag}_alarm_set")) {
            Text("عيّن المنبّه")
        }
        // المصدر مكتوب صريح: نفس صلاحية المنبّه الدقيقة الموجودة، ومفيش خدمة خلفية.
        Text(
            "التسليح بصلاحية المنبّه الدقيقة الموجودة في التطبيق أصلًا — منبّه واحد لمرة واحدة، بيوقّظه النظام فبيشتغل والتطبيق مقفول.",
            style = MaterialTheme.typography.labelSmall,
            modifier = Modifier.testTag("${tag}_note"),
        )
    }
}

/** أرقام عربية-هندية محلية للملف ده (نفس نمط Calendars.kt وMonthGrid.kt: مساعد خاص بكل ملف). */
private fun arDigits(s: String): String = buildString {
    for (ch in s) append(if (ch in '0'..'9') ('\u0660' + (ch - '0')) else ch)
}
