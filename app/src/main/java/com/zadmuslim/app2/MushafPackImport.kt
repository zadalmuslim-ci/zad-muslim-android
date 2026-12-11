/* © زاد المسلم · 2026 */
package com.zadmuslim.app2

import android.content.Context
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.style.TextAlign
import kotlinx.coroutines.launch

/**
 * استيراد حزمة صفحات المصحف — مرة واحدة من ملف على الجهاز، بلا أي صلاحية جديدة.
 *
 * الصلاحية: صفر. `ActivityResultContracts.OpenDocument` بياخد وصول مؤقت لملف واحد اختاره
 * المستخدم بنفسه، ومش بيفتح قراءة التخزين كلها زي `READ_EXTERNAL_STORAGE`.
 *
 * الترتيب: المستخدم يختار الملف → نسخ لمكان مؤقت → تحقق الحجم والبصمة → فتح تجريبي للباك →
 * تثبيت. أي خطوة تفشل، الملف المؤقت بيتمسح والتطبيق بيفضل زي ما هو.
 */
@Composable
fun MushafPackImportScreen(
    onDone: () -> Unit = {},
    modifier: Modifier = Modifier,
) {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    var busy by remember { mutableStateOf(false) }
    var status by remember { mutableStateOf(if (MushafPack.installed(ctx)) "الحزمة مستوردة" else "الحزمة مش مستوردة") }
    var failed by remember { mutableStateOf(false) }

    val picker = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        busy = true
        failed = false
        status = "بتحقق من الملف…"
        scope.launch {
            val r = MushafPack.import(ctx, uri)
            busy = false
            r.fold(
                onSuccess = {
                    failed = false
                    status = "تم الاستيراد: ٦٠٤ صفحة، ${it.length() / (1024 * 1024)} ميجا"
                    onDone()
                },
                onFailure = { e ->
                    failed = true
                    status = "فشل الاستيراد: ${e.message ?: "خطأ غير معروف"}"
                },
            )
        }
    }

    Column(
        modifier.fillMaxWidth().padding(dpx(16f)),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        V2Type("صفحات المصحف", V2.Role.TITLE, zadPalette(ZadIdentity.current).ink, tag = "mimp_title")
        Spacer(Modifier.height(dpx(8f)))
        V2Type(
            "الحزمة فيها ٦٠٤ صفحة مصحف المدينة الملوّن (٥٧٫٦ ميجا). نزّلها مرة واحدة واختارها من الجهاز.",
            V2.Role.BODY,
            zadPalette(ZadIdentity.current).inkMuted,
            textAlign = TextAlign.Center,
            tag = "mimp_hint",
        )
        Spacer(Modifier.height(dpx(16f)))
        Row(horizontalArrangement = Arrangement.spacedBy(dpx(12f))) {
            ZadFilledButton(
                onClick = { picker.launch(arrayOf("application/octet-stream", "application/zip", "*/*")) },
                modifier = Modifier.testTag("mimp_pick"),
                enabled = !busy,
            ) { Text(if (busy) "بيستورد…" else "اختار الحزمة") }
            if (MushafPack.installed(ctx)) {
                ZadTextButton(
                    onClick = { MushafPack.remove(ctx); status = "الحزمة مش مستوردة" },
                    modifier = Modifier.testTag("mimp_remove"),
                ) {
                    Text("امسح الحزمة")
                }
            }
        }
        Spacer(Modifier.height(dpx(12f)))
        V2Type(
            status,
            V2.Role.CAPTION,
            if (failed) zadPalette(ZadIdentity.current).primary else zadPalette(ZadIdentity.current).inkMuted,
            textAlign = TextAlign.Center,
            tag = "mimp_status",
        )
        if (MushafPack.installed(ctx)) {
            Spacer(Modifier.height(dpx(8f)))
            ZadTextButton(onClick = { onDone() }, modifier = Modifier.testTag("mimp_open")) {
                Text("افتح المصحف", color = zadPalette(ZadIdentity.current).primary)
            }
        }
    }
}

/** فتح المصحف من الحزمة المستوردة، أو null لو الحزمة مش موجودة — الشاشة اللي بتنادي بتعرض البديل النصي. */
fun openMushafPack(ctx: Context): MushafPageSource? {
    if (!MushafPack.installed(ctx)) return null
    val r = MushafPack.open(ctx) ?: return null
    return PackPageSource(r)
}
