/* © زاد المسلم · 2026 */
package com.zadmuslim.app2

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.zadmuslim.app2.ui.Pad

/**
 * شاشة واحدة لما شهادة التوقيع مش مطابقة (`SignatureGuard.blocked`).
 *
 * الشاشة الفاضية أسوأ من رسالة: التطبيق كان بيرجع من غير ما يحمّل محتوى، فالمستخدم كان بيشوف فراغ.
 * هنا: عنوان + سبب + **زرار واحد «خروج»**، ومفيش محتوى ولا بيانات ولا زرار تخطي — عشان مفيش طريق
 * يكمل بيه حد عدّل الـAPK.
 */
@Composable
fun SigBlockedScreen(onExit: () -> Unit) {
    Column(
        Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.surface)
            .padding(dpx(DesignTokens.GROUP_GAP_DP))
            .testTag("sig_blocked"),
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Text(
            "التطبيق ده اتعدّل بعد البناء",
            style = MaterialTheme.typography.headlineSmall,
            color = MaterialTheme.colorScheme.onSurface,
            textAlign = TextAlign.Center,
        )
        Spacer(Modifier.height(Pad.s12))
        Text(
            "نزّل النسخة الأصلية من المصدر اللي جبت منه دي",
            style = MaterialTheme.typography.bodyLarge,
            color = MaterialTheme.colorScheme.onSurface,
            textAlign = TextAlign.Center,
            modifier = Modifier.testTag("sig_blocked_why"),
        )
        Spacer(Modifier.height(dpx(DesignTokens.GROUP_GAP_DP)))
        Button(
            onClick = onExit,
            modifier = Modifier
                .heightIn(min = dpx(DesignTokens.TOUCH_TARGET_DP.toFloat()))
                .testTag("sig_blocked_exit"),
        ) { Text("خروج") }
    }
}

/**
 * شريط وضع القراءة فقط — فوق كل الشاشات، وسببه من [SafeMode.line] مش نص مخترع.
 * نفس نمط شاشة الحجب: معلومة واحدة واضحة، مفيش زرار تخطي.
 */
@Composable
fun SafeModeBar(onRetry: (() -> Unit)? = null) {
    Row(
        Modifier
            .fillMaxWidth()
            .background(MaterialTheme.colorScheme.errorContainer)
            .padding(horizontal = Pad.s16, vertical = Pad.s8)
            .testTag("safemode_bar"),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            SafeMode.line(),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onErrorContainer,
            modifier = Modifier.weight(1f).testTag("safemode_bar_text"),
        )
        // 2026-12-12 (المحور ٣): مخرج صريح من وضع الأمان لما السبب حلقة إقلاعات.
        // التلقائى شغال كمان (إقلاع كامل بيصفّر العدّاد)، والزرار للمستخدم اللى
        // حاسس إن المشكلة راحت وعايز يجرّب على طول.
        if (onRetry != null) {
            TextButton(
                onClick = onRetry,
                modifier = Modifier
                    .heightIn(min = dpx(DesignTokens.TOUCH_TARGET_DP.toFloat()))
                    .testTag("safemode_retry"),
            ) { Text("حاول التشغيل الكامل") }
        }
    }
}
