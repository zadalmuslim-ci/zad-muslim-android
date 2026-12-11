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
 *
 * 2026-12-11 (V4): الشاشة بقى ليها ٣ حالات معلنة بدل سطر عام واحد:
 *  - مفيش ملف مستورد ⇒ رسالة + زرار «اختار الحزمة».
 *  - فيه ملف بالاسم بس مرفوض ⇒ السبب بالعربي + زرار «اختار حزمة تانية» وزرار «امسح الملف المرفوض».
 *  - الملف سليم ⇒ «جاهزة» + «افتح المصحف» و«امسح الحزمة».
 * «الملف موجود» مش معناها «الحزمة شغالة»: الحالة بتتحسب من `MushafPack.state` اللي بتفتح الباك
 * وتتأكد من الصفحات، مش من وجود الملف بس.
 */
@Composable
fun MushafPackImportScreen(
    onDone: () -> Unit = {},
    modifier: Modifier = Modifier,
) {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    var busy by remember { mutableStateOf(false) }
    var state by remember { mutableStateOf(MushafPack.state(ctx)) }
    var message by remember { mutableStateOf<String?>(null) }
    var failed by remember { mutableStateOf(false) }
    // حالة الفراغ المعلنة: «مفيش ملف» و«ملف مرفوض» ليهم رسالتين مختلفتين وزرارين مختلفين.
    val rejectedReason = (state as? MushafPack.State.Rejected)?.reason ?: "مفيش حزمة مستوردة على الجهاز"

    val picker = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        busy = true
        failed = false
        message = "بتحقق من الملف…"
        scope.launch {
            val r = MushafPack.import(ctx, uri)
            busy = false
            state = MushafPack.state(ctx)
            r.fold(
                onSuccess = {
                    failed = false
                    message = "تم الاستيراد: ٦٠٤ صفحة، ${it.length() / (1024 * 1024)} ميجا"
                    onDone()
                },
                onFailure = { e ->
                    failed = true
                    // 2026-12-11: الرسالة كانت بتحط `e.message` الخام على الشاشة. أغلب رسائل
                    // MushafPack.import عربية ومفيدة (بصمة/حجم/مش باك)، فبتفضل — بس بخطوة تالية،
                    // وبسقف عربي لما الرسالة تبقى فاضية.
                    message = "الاستيراد مرفوض: " + (e.message ?: "سبب غير معروف") +
                        " — نزّل ملف الحزمة تاني وجرّب"
                },
            )
        }
    }

    val pick = { picker.launch(arrayOf("application/octet-stream", "application/zip", "*/*")) }
    val s = state

    Column(
        modifier.fillMaxWidth().padding(dpx(16f)),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        V2Type("صفحات المصحف", V2.Role.H1, zadPalette(ZadIdentity.current).ink, tag = "mimp_title")
        Spacer(Modifier.height(dpx(8f)))
        V2Type(
            "الحزمة فيها ٦٠٤ صفحة مصحف المدينة الملوّن (٥٧٫٦ ميجا). نزّلها مرة واحدة واختارها من الجهاز.",
            V2.Role.BODY,
            zadPalette(ZadIdentity.current).inkMuted,
            textAlign = TextAlign.Center,
            tag = "mimp_hint",
        )
        Spacer(Modifier.height(dpx(16f)))
        when (s) {
            is MushafPack.State.Missing -> {
                V2Type(
                    "مفيش حزمة مستوردة",
                    V2.Role.BODY,
                    zadPalette(ZadIdentity.current).ink,
                    textAlign = TextAlign.Center,
                    tag = "mimp_state_missing",
                )
                Spacer(Modifier.height(dpx(4f)))
                V2Type(
                    "المصحف بيفتح بالنص العادي لحد ما تستورد الحزمة. مفيش حاجة ناقصة في التطبيق.",
                    V2.Role.CAPTION,
                    zadPalette(ZadIdentity.current).inkMuted,
                    textAlign = TextAlign.Center,
                    tag = "mimp_missing_hint",
                )
                Spacer(Modifier.height(dpx(12f)))
                ZadFilledButton(
                    onClick = { pick() },
                    modifier = Modifier.testTag("mimp_pick"),
                    enabled = !busy,
                ) { Text(if (busy) "بيستورد…" else "اختار الحزمة") }
            }
            is MushafPack.State.Rejected -> {
                V2Type(
                    "الملف الموجود مرفوض: $rejectedReason",
                    V2.Role.BODY,
                    zadPalette(ZadIdentity.current).primary,
                    textAlign = TextAlign.Center,
                    tag = "mimp_state_rejected",
                )
                Spacer(Modifier.height(dpx(4f)))
                V2Type(
                    "الملف مش هيفتح كده. اختار حزمة سليمة، أو امسح الملف المرفوض عشان تفضّي المساحة.",
                    V2.Role.CAPTION,
                    zadPalette(ZadIdentity.current).inkMuted,
                    textAlign = TextAlign.Center,
                    tag = "mimp_rejected_hint",
                )
                Spacer(Modifier.height(dpx(12f)))
                Row(horizontalArrangement = Arrangement.spacedBy(dpx(12f))) {
                    ZadFilledButton(
                        onClick = { pick() },
                        modifier = Modifier.testTag("mimp_pick_again"),
                        enabled = !busy,
                    ) { Text(if (busy) "بيستورد…" else "اختار حزمة تانية") }
                    ZadTextButton(
                        onClick = {
                            MushafPack.remove(ctx)
                            state = MushafPack.state(ctx)
                            message = "تم مسح الملف المرفوض"
                            failed = false
                        },
                        modifier = Modifier.testTag("mimp_remove_rejected"),
                    ) { Text("امسح الملف المرفوض") }
                }
            }
            else -> {
                // 2026-12-11: لو الحزمة مدمجة مع التطبيق، مفيش استيراد ولا مسح — الحزمة مش ملك المستخدم.
                val bundled = MushafPack.bundled(ctx)
                V2Type(
                    if (bundled) "الحزمة مدمجة مع التطبيق (٦٠٤ صفحة) — مش محتاجة استيراد"
                    else "الحزمة مستوردة وجاهزة (٦٠٤ صفحة)",
                    V2.Role.BODY,
                    zadPalette(ZadIdentity.current).ink,
                    textAlign = TextAlign.Center,
                    tag = "mimp_state_ready",
                )
                Spacer(Modifier.height(dpx(12f)))
                Row(horizontalArrangement = Arrangement.spacedBy(dpx(12f))) {
                    ZadTextButton(onClick = { onDone() }, modifier = Modifier.testTag("mimp_open")) {
                        Text("افتح المصحف", color = zadPalette(ZadIdentity.current).primary)
                    }
                    if (bundled) return@Row
                    ZadTextButton(
                        onClick = {
                            MushafPack.remove(ctx)
                            state = MushafPack.state(ctx)
                            message = "تم مسح الحزمة"
                            failed = false
                        },
                        modifier = Modifier.testTag("mimp_remove"),
                    ) { Text("امسح الحزمة") }
                }
            }
        }
        val line = message
        if (line != null) {
            Spacer(Modifier.height(dpx(12f)))
            V2Type(
                line,
                V2.Role.CAPTION,
                if (failed) zadPalette(ZadIdentity.current).primary else zadPalette(ZadIdentity.current).inkMuted,
                textAlign = TextAlign.Center,
                tag = "mimp_status",
            )
        }
    }
}

/** فتح المصحف من الحزمة المستوردة، أو null لو الحزمة مش موجودة — الشاشة اللي بتنادي بتعرض البديل النصي. */
fun openMushafPack(ctx: Context): MushafPageSource? {
    if (MushafPack.state(ctx) != MushafPack.State.Ready) return null
    val r = MushafPack.open(ctx) ?: return null
    return PackPageSource(r)
}
