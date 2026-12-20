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
import androidx.compose.runtime.LaunchedEffect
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
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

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
 *  - فيه ملف بالاسم بس مرفوض ⇒ السبب بالعربي + زرار «اختار حزمة تانية» وزرار «احذف الملف المرفوض».
 *  - الملف سليم ⇒ «جاهزة» + «افتح المصحف» و«احذف الحزمة».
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
    // 2026-12-11 (red team #3): الحالة بتبدأ «بيفحص» وبتتحسب على Dispatchers.IO — قبل كده كانت بتتحسب
    // جوّه الـcomposition على المين ثريد، و`ensureLocal` كانت بتنسخ ٤٤٬٤٩٥٬٩٦٣ بايت (٤٢٫٤ م.ب) هناك.
    var state by remember { mutableStateOf<MushafPack.State>(MushafPack.State.Checking) }
    // الحزمة المدمجة كمان بتتفحص بالبصمة (٤٤ م.ب) — مكانها الخيط الخلفي مش الـcomposition.
    var bundled by remember { mutableStateOf(false) }
    var message by remember { mutableStateOf<String?>(null) }
    var failed by remember { mutableStateOf(false) }
    // حالة الفراغ المعلنة: «مفيش ملف» و«ملف مرفوض» ليهم رسالتين مختلفتين وزرارين مختلفين.
    val rejectedReason = when (val st = state) {
        is MushafPack.State.Rejected -> st.reason
        is MushafPack.State.Broken -> st.reason
        else -> "مفيش حزمة مستوردة على الجهاز"
    }

    suspend fun refresh() {
        val (st, b) = withContext(Dispatchers.IO) { MushafPack.state(ctx) to MushafPack.bundled(ctx) }
        state = st
        bundled = b
    }

    LaunchedEffect(ctx) { refresh() }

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
            refresh()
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
                    // 2026-12-14: «سبب غير معروف» كانت بتظهر لما الاستثناء بلا رسالة؛ اسم الصنف أدق.
                    message = "الاستيراد مرفوض: " + (e.message ?: e.javaClass.simpleName) +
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
            is MushafPack.State.Checking -> {
                V2Type(
                    // 2026-12-11 (أمر المالك): حالة الفحص بالرقم كمان — «بيفحص ٦٠٤ صفحة…» مش «بيفحص…».
                    "بيتحقق من الحزمة — ٦٠٤ صفحة…",
                    V2.Role.BODY,
                    zadPalette(ZadIdentity.current).inkMuted,
                    textAlign = TextAlign.Center,
                    tag = "mimp_state_checking",
                )
            }
            is MushafPack.State.Broken -> {
                // 2026-12-11 (أمر المالك): المدخل تلف والإصلاح الذاتي فشل ⇒ إعلان صريح + زرار «أصلح».
                // ممنوع: صفحة بيضا · return null بلا رسالة · Ready كذّاب.
                V2Type(
                    "الحزمة تالفة: $rejectedReason",
                    V2.Role.BODY,
                    zadPalette(ZadIdentity.current).primary,
                    textAlign = TextAlign.Center,
                    tag = "mimp_state_broken",
                )
                Spacer(Modifier.height(dpx(4f)))
                V2Type(
                    "جرّبنا نصلّحها لوحدنا: " + s.attempts.joinToString(" · ") { it.action + ": " + it.result },
                    V2.Role.CAPTION,
                    zadPalette(ZadIdentity.current).inkMuted,
                    textAlign = TextAlign.Center,
                    tag = "mimp_repair_log",
                )
                Spacer(Modifier.height(dpx(12f)))
                Row(horizontalArrangement = Arrangement.spacedBy(dpx(12f))) {
                    ZadFilledButton(
                        onClick = { scope.launch { busy = true; refresh(); busy = false } },
                        modifier = Modifier.testTag("mimp_repair"),
                        enabled = !busy,
                    ) { Text(if (busy) "بيصلّح…" else "أصلح") }
                    ZadFilledButton(
                        onClick = { pick() },
                        modifier = Modifier.testTag("mimp_pick_broken"),
                        enabled = !busy,
                    ) { Text("اختار حزمة تانية") }
                }
            }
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
                    "الملف مش هيفتح كده. اختار حزمة سليمة، أو احذف الملف المرفوض عشان تفضّي المساحة.",
                    V2.Role.CAPTION,
                    zadPalette(ZadIdentity.current).inkMuted,
                    textAlign = TextAlign.Center,
                    tag = "mimp_rejected_hint",
                )
                Spacer(Modifier.height(dpx(12f)))
                Row(horizontalArrangement = Arrangement.spacedBy(dpx(12f))) {
                    ZadFilledButton(
                        onClick = { pick() },
                        modifier = Modifier.testTag("mimp_pick_rejected"),
                        enabled = !busy,
                    ) { Text(if (busy) "بيستورد…" else "اختار حزمة تانية") }
                    ZadTextButton(
                        onClick = {
                            scope.launch {
                                // 2026-12-11 (red team #7): نتيجة remove() كانت بتترمي. بقت تتعرض للمستخدم.
                                val stuck = withContext(Dispatchers.IO) { MushafPack.remove(ctx) }
                                refresh()
                                failed = stuck.isNotEmpty()
                                // النص هنا مش في طبقة البيانات: صياغة واحدة للشاشة، وباقي الكود بنفس النمط.
                                message = if (stuck.isEmpty()) "تم مسح الملف المرفوض"
                                else "المسح ما نجحش — ملفات فضلت: " + stuck.joinToString(" · ")
                            }
                        },
                        modifier = Modifier.testTag("mimp_remove_rejected"),
                    ) { Text("احذف الملف المرفوض") }
                }
            }
            else -> {
                // 2026-12-11: لو الحزمة مدمجة مع التطبيق، مفيش استيراد ولا مسح — الحزمة مش ملك المستخدم.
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
                            scope.launch {
                                val stuck = withContext(Dispatchers.IO) { MushafPack.remove(ctx) }
                                refresh()
                                failed = stuck.isNotEmpty()
                                message = if (stuck.isEmpty()) "تم مسح الحزمة"
                                else "المسح ما نجحش — ملفات فضلت: " + stuck.joinToString(" · ")
                            }
                        },
                        modifier = Modifier.testTag("mimp_remove"),
                    ) { Text("احذف الحزمة") }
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

/**
 * فتح المصحف من الحزمة المستوردة، أو null لو الحزمة مش موجودة/تالفة — الشاشة اللي بتنادي بتعرض البديل النصي.
 *
 * 2026-12-11 (red team #4): **فتح واحد**. قبل كده كان `state(ctx)` بيفتح الباك ويتقفله، وبعدها `open(ctx)`
 * بيفتحه تاني — ٢ فتح و٢ قراءة هيدر+فهرس لنفس الحزمة. دلوقتي القارئ اللي بيرجع هو نفسه اللي اتحقّق منه.
 */
suspend fun openMushafPack(ctx: Context): MushafPageSource? {
    val (st, r) = MushafPack.openReady(ctx)
    if (st != MushafPack.State.Ready || r == null) { r?.close(); return null }
    return PackPageSource(r)
}
