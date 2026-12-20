/* © زاد المسلم · 2026 */
package com.zadmuslim.app2

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag

/**
 * سطر فشل الحفظ في الشاشات — عنصر واحد، مكان واحد، نص واحد.
 *
 * كل شاشة بتكتب بتعرض السطر ده لما الكتابة ترجع `false`، وبتحط له `testTag` مخصوص عشان التست
 * يثبت إن **المستخدم شاف الرسالة** لما القرص يرفض، مش إن الكود رجّع قيمة وبس.
 */
@Composable
fun SaveNoteLine(note: String?, tag: String) {
    if (note != null) Text(note, style = MaterialTheme.typography.bodySmall, modifier = Modifier.testTag(tag))
}
