/* © زاد المسلم · 2026 */
package com.zadmuslim.app2

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag

/**
 * شاشة التشغيل التلقائي — المدخل الوحيد لـ[OemAutostart] في التطبيق كله.
 *
 * الحكاية: `OemAutostart.kt` كان مبني ومتستى وفيه ١٤ روم و٢٣ براند و٣٧ خطوة، ومفيش شاشة بتناديه —
 * يعني ميزة موجودة ومش موجودة في نفس الوقت. البوابة G79 مسكتها: «موديول بلا مستهلك».
 *
 * الشاشة بتقول الحقيقة: الروم اللي اتعرّف عليه، والخطوات اللي بتتفتح، والنتيجة اللي حصلت فعلًا لما
 * دوس (`OemOutcome`) — مش اللي كنا ناوي نعمله. لو الروم مالوش مسار مباشر، الزر بيفتح بيانات التطبيق
 * أو إعدادات البطارية، واللي حصل بيتكتب تحت الزرار.
 */
@Composable
fun AutostartScreen(d: ZadIdentity.Direction = ZadIdentity.current) {
    val p = v2Palette(d)
    val ctx = LocalContext.current
    val rom = remember { runCatching { OemAutostart.match(ctx) }.getOrNull() }
    val all = remember { runCatching { OemAutostart.roms(ctx) }.getOrDefault(emptyList()) }
    var outcome by remember { mutableStateOf<OemOutcome?>(null) }
    var openedRom by remember { mutableStateOf<String?>(null) }

    // الإجراء الأساسي («افتح إعدادات التشغيل التلقائي») مثبّت تحت في مدى الإبهام، فوق الدوك،
    // مش مدفون في أول كارت فوق (G94 · نهج One UI).
    Box(Modifier.fillMaxSize()) {
        LazyColumn(
            Modifier.fillMaxSize().testTag("autostart_screen"),
            // مساحة الدوك + شريط الإجراء، فآخر صف في القائمة ما يغطّيهوش الشريط.
            contentPadding = PaddingValues(
                bottom = dockReserve() + dpx(DesignTokens.TOUCH_TARGET_DP.toFloat()) + dpx(ZadIdentity.space(4)),
            ),
        ) {
            item(key = "title") {
                ZadLargeTitle(
                    "التشغيل التلقائي",
                    d,
                    p,
                    tag = "autostart_title",
                    sub = "خلي أندرويد مايقفلش التطبيق في الخلفية، فالمواقيت والأذان يشتغلوا في وقتهم",
                )
            }
            item(key = "device") {
                ZadGroup(d, p, title = "جهازك", tag = "autostart_device") {
                    ZadRow(
                        d = d,
                        p = p,
                        icon = ZadIcons.INFO,
                        title = rom?.label ?: "روم مش معروف",
                        sub = if (rom == null) {
                            "هنفتح إعدادات التطبيق ونبطارية الجهاز بدل مسار مباشر"
                        } else {
                            "دوس لفتح إعدادات التشغيل التلقائي عندك (" + rom.steps.size + " خطوة)"
                        },
                        tag = "autostart_device_row",
                        // 2026-12-11 (G97): كان معالج فاضي — صف بيقول «دوس» ومش بيعمل حاجة.
                        // بقى بيفتح نفس اللي بيغطيه زرار الشريط السفلي، فالكتابة والسلوك متطابقين.
                        onClick = {
                            outcome = runCatching { OemAutostart.open(ctx, rom) }.getOrDefault(OemOutcome.NOTHING)
                        },
                        showDivider = false,
                    )
                    val text = outcomeText(outcome)
                    if (text != null) {
                        // تقرير مش زر: كارت نص، مش صف قابل للضغط. زر بلا فعل أسوأ من مفيش زر.
                        ZadCard(d = d, p = p, modifier = Modifier.padding(top = dpx(ZadIdentity.space(2)))) {
                            ZadType(
                                text = text,
                                role = ZadIdentity.Role.BODY,
                                d = d,
                                color = p.ink,
                                tag = "autostart_outcome",
                            )
                            if (openedRom != null) {
                                ZadType(
                                    text = openedRom ?: "",
                                    role = ZadIdentity.Role.CAPTION,
                                    d = d,
                                    color = p.inkMuted,
                                    tag = "autostart_outcome_rom",
                                )
                            }
                        }
                    }
                }
            }
            if (rom != null && rom.steps.isNotEmpty()) {
                item(key = "steps") {
                    ZadGroup(d, p, title = "الخطوات عندك بالاسم", tag = "autostart_steps") {
                        rom.steps.forEachIndexed { i, step ->
                            // خطوة للقراءة، مش زر: صف قابل للضغط بلا فعل بيوعد بحاجة مش موجودة.
                            ZadCard(d = d, p = p, modifier = Modifier.padding(vertical = dpx(ZadIdentity.space(1)))) {
                                ZadType(
                                    text = (i + 1).toString() + ". " + step,
                                    role = ZadIdentity.Role.BODY,
                                    d = d,
                                    color = p.ink,
                                    maxLines = 4,
                                    tag = "autostart_step_" + i,
                                )
                            }
                        }
                    }
                }
            }
            if (all.isNotEmpty()) {
                item(key = "roms") {
                    ZadGroup(d, p, title = "الرومات المدعومة (" + all.size + ")", tag = "autostart_roms") {
                        all.forEachIndexed { i, r ->
                            val isMine = r.id == rom?.id
                            ZadRow(
                                d = d,
                                p = p,
                                icon = ZadIcons.INFO,
                                title = r.label + if (isMine) " — ده رومك" else "",
                                sub = r.brands.joinToString(" · "),
                                tag = "autostart_rom_" + r.id,
                                onClick = {
                                    openedRom = r.label
                                    outcome = runCatching { OemAutostart.open(ctx, r) }
                                        .getOrDefault(OemOutcome.NOTHING)
                                },
                                showDivider = i < all.size - 1,
                            )
                        }
                    }
                }
            }
        }

        ZadBottomAction(Modifier.align(Alignment.BottomCenter).padding(bottom = dockReserve())) {
            ZadFilledButton(
                onClick = {
                    openedRom = rom?.label
                    outcome = runCatching { OemAutostart.open(ctx, rom) }
                        .getOrDefault(OemOutcome.NOTHING)
                },
                modifier = Modifier.fillMaxWidth().testTag("autostart_open"),
                kind = HapticKind.COMMIT,
            ) { Text("افتح إعدادات التشغيل التلقائي") }
        }
    }
}

/** نتيجة الضغطة بكلام المستخدم — اللي حصل فعلًا، مش اللي كنا ناوي نعمله. */
private fun outcomeText(o: OemOutcome?): String? = when (o) {
    null -> null
    OemOutcome.DEEP_LINK -> "فتحت إعدادات التشغيل التلقائي عندك"
    OemOutcome.APP_DETAILS -> "مفيش مسار مباشر على الروم ده — فتحت بيانات التطبيق، دوّر على «البطارية» وفعّل «بلا قيود»"
    OemOutcome.BATTERY_SETTINGS -> "فتحت إعدادات البطارية — اختار التطبيق وفعّل «بلا قيود»"
    OemOutcome.NOTHING -> "الجهاز رفض فتح الإعدادات — افتحها بإيدك من إعدادات الجهاز"
}
