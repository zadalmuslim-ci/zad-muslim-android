/* © زاد المسلم · 2026 */
package com.zadmuslim.app2

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.material3.OutlinedTextField
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.input.PasswordVisualTransformation
import com.zadmuslim.app2.assistant.AssistantRegistry

/**
 * اختيار المساعد الاختياري: `NoOp` افتراضيًا، والمزوّد بيتحمّل **بس لو مفتاحه موجود**.
 *
 * المفاتيح **مش في الشجرة**: بتتكتب من هنا في المخزن المشفّر (`CryptoStore`)، والصنف بيتحمّل عند الطلب.
 * ولو الكتابة فشلت الاختيار ما بيتغيّرش وبيظهر «مش اتخزن» — مش نجاح كاذب.
 */
@Composable
fun ZadAssistantSection(d: ZadIdentity.Direction, p: ZadIdentity.Palette) {
    var sel by remember { mutableStateOf(AssistantRegistry.provider) }
    var key by remember(sel) { mutableStateOf(AssistantRegistry.keyOf(sel)) }
    var acct by remember(sel) { mutableStateOf(AssistantRegistry.cloudflareAccount) }
    var note by remember { mutableStateOf("") }
    ZadGroup(d = d, p = p, tag = "settings_group_assistant") {
        Column(Modifier.padding(dpx(ZadIdentity.space(4)))) {
            ZadType("المساعد الاختياري", ZadIdentity.Role.TITLE, d, p.ink, tag = "assistant_title")
            ZadType(
                "بلا اختيار = صفر شبكة. المفتاح بيتحفظ في المخزن المشفّر، ومفيش مفتاح في التطبيق.",
                ZadIdentity.Role.CAPTION, d, p.inkMuted, tag = "assistant_sub",
            )
            for (prov in AssistantRegistry.Provider.values()) {
                Box(
                    Modifier.fillMaxWidth()
                        .heightIn(min = dpx(DesignTokens.TOUCH_TARGET_DP.toFloat()))
                        .zadClickable {
                            if (AssistantRegistry.select(prov)) { sel = prov; note = "" }
                            else note = "مش اتخزن — الاختيار ما اتغيّرش"
                        }
                        .padding(vertical = dpx(ZadIdentity.space(2)))
                        .testTag("assistant_provider_" + prov.id),
                    contentAlignment = Alignment.CenterStart,
                ) {
                    Column {
                        ZadType(
                            (if (sel == prov) "◉ " else "○ ") + prov.label,
                            ZadIdentity.Role.BODY, d, p.ink, tag = "assistant_provider_label_" + prov.id,
                        )
                        ZadType(prov.note, ZadIdentity.Role.CAPTION, d, p.inkMuted, tag = "assistant_provider_note_" + prov.id)
                    }
                }
            }
            if (sel != AssistantRegistry.Provider.NONE) {
                Spacer(Modifier.height(dpx(ZadIdentity.space(3))))
                if (sel == AssistantRegistry.Provider.CLOUDFLARE) {
                    OutlinedTextField(
                        value = acct,
                        onValueChange = { acct = it },
                        singleLine = true,
                        label = { androidx.compose.material3.Text("Account ID") },
                        modifier = Modifier.fillMaxWidth().testTag("assistant_account_field"),
                    )
                    Spacer(Modifier.height(dpx(ZadIdentity.space(2))))
                }
                OutlinedTextField(
                    value = key,
                    onValueChange = { key = it },
                    singleLine = true,
                    visualTransformation = PasswordVisualTransformation(),
                    label = { androidx.compose.material3.Text("المفتاح") },
                    modifier = Modifier.fillMaxWidth().testTag("assistant_key_field"),
                )
                Spacer(Modifier.height(dpx(ZadIdentity.space(2))))
                Row {
                    ZadTextButton({
                        val okKey = AssistantRegistry.setKey(sel, key)
                        AssistantRegistry.cloudflareAccount = acct.trim()
                        val ok = okKey
                        note = if (ok) {
                            if (AssistantRegistry.isRemoteEnabled) "اتحفظ — المزوّد شغّال"
                            else "اتحفظ، بس المفتاح ناقص للحساب"
                        } else "مش اتخزن — راجع السجل"
                    }, Modifier.testTag("assistant_save")) { androidx.compose.material3.Text("حفظ") }
                    Spacer(Modifier.width(dpx(ZadIdentity.space(3))))
                    ZadTextButton({
                        if (AssistantRegistry.setKey(sel, "")) { key = ""; note = "اتشال" } else note = "مش اتشال"
                    }, Modifier.testTag("assistant_clear")) { androidx.compose.material3.Text("شيل المفتاح") }
                }
            }
            val cap = AssistantRegistry.capNote()
            if (cap != null) {
                ZadType(cap, ZadIdentity.Role.CAPTION, d, p.inkMuted, tag = "assistant_cap")
            }
            if (note.isNotEmpty()) {
                ZadType(note, ZadIdentity.Role.CAPTION, d, p.inkMuted, tag = "assistant_note")
            }
        }
    }
}
