/* جميع الحقوق محفوظة — دار حمزة للنشر والتوزيع */
/* © زاد المسلم · 2026 */
package com.zadmuslim.app2

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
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

/** نفس القيمة الاحتياطية بالحرف، بس الفشل بيتسجّل باسمه بدل ما يختفي جوه `getOrNull`. */
private inline fun <T> quiet(label: String, fallback: T, block: () -> T): T = try {
    block()
} catch (e: Throwable) {
    ErrLog.log("AUTOSTART", label + ": " + e.javaClass.simpleName)
    fallback
}

@Composable
fun AutostartScreen(d: ZadIdentity.Direction = ZadIdentity.current) {
    val p = v2Palette(d)
    val ctx = LocalContext.current
    val rom = remember { quiet("match", null) { OemAutostart.match(ctx) } }
    val all = remember { quiet("roms", emptyList()) { OemAutostart.roms(ctx) } }
    var outcome by remember { mutableStateOf<OemOutcome?>(null) }
    var openedRom by remember { mutableStateOf<String?>(null) }
    // 2026-12-11 (قرار المالك): حالة استثناء البطارية الحقيقية من النظام، مش تخمين. بتتقرأ تاني كل مرة
    // الشاشة ترجع للمقدمة، فأول ما المستخدم يرجع من إعدادات النظام الأرقام بتتغير أمامه. قراءة فقط.
    var batteryFree by remember { mutableStateOf(OemAutostart.batteryUnrestricted(ctx)) }
    val owner = ctx as? androidx.lifecycle.LifecycleOwner
    DisposableEffect(owner) {
        val obs = androidx.lifecycle.LifecycleEventObserver { _, e ->
            if (e == androidx.lifecycle.Lifecycle.Event.ON_RESUME) batteryFree = OemAutostart.batteryUnrestricted(ctx)
        }
        owner?.lifecycle?.addObserver(obs)
        onDispose { owner?.lifecycle?.removeObserver(obs) }
    }

    // الإجراء الأساسي («افتح إعدادات التشغيل التلقائي») مثبّت تحت في مدى الإبهام، فوق الدوك،
    // مش مدفون في أول كارت فوق (G94 · نهج One UI).
    // شريط الإجراء بقى صف في تخطيط الشاشة مش طبقة عائمة فوقها: القائمة بتاخد الباقي بالـweight،
    // فمفيش كارت بيتغطى في أي سعة (مقيس: ٣٢٠×٤٨٠ و٤٠٠×٨٠٠ و٨٠٠×١٢٨٠).
    Column(Modifier.fillMaxSize()) {
        LazyColumn(
            Modifier.weight(1f).fillMaxWidth().testTag("autostart_screen"),
            contentPadding = PaddingValues(bottom = dpx(ZadIdentity.space(4))),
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
                            outcome = quiet("open", OemOutcome.NOTHING) { OemAutostart.open(ctx, rom) }
                        },
                        showDivider = false,
                    )
                    // تقرير حالة، مش زر: قراءة من PowerManager وبتتحدّث عند الرجوع من الإعدادات.
                    ZadCard(d = d, p = p, modifier = Modifier.padding(top = dpx(ZadIdentity.space(2)))) {
                        ZadType(
                            text = when (batteryFree) {
                                true -> "البطارية: أندرويد مش بيقيّد التطبيق — منبّهات الصلاة مش هتتأجل."
                                false -> "البطارية: أندرويد لسه بيحسّن بطارية التطبيق. المنبّهات مسموحة في الخمول على أندرويد القياسي، لكن بعض الرومات بتقيّد التطبيقات غير المستثناة — افتح الإعدادات واستثنيه."
                                null -> "البطارية: مقدرناش نقرا حالة الاستثناء على الجهاز ده."
                            },
                            role = ZadIdentity.Role.BODY,
                            d = d,
                            color = p.ink,
                            maxLines = 4,
                            tag = "autostart_battery_state",
                        )
                    }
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
            item(key = "checks") {
                val checks = remember { quiet("status", emptyList()) { OemAutostart.status(ctx) } }
                if (checks.isNotEmpty()) {
                    val missing = checks.count { !it.granted }
                    ZadGroup(d, p, title = "اللي التطبيق بيقيسه بنفسه", tag = "autostart_checks") {
                        ZadCard(d = d, p = p) {
                            ZadType(
                                text = if (missing == 0) "التلاتة ممنوحين على الجهاز ده"
                                else "ناقص " + missing + " من " + checks.size + " — والباقي بيتقيس من النظام مش منك",
                                role = ZadIdentity.Role.BODY,
                                d = d,
                                color = p.ink,
                                tag = "autostart_checks_summary",
                            )
                            checks.forEachIndexed { i, c ->
                                ZadType(
                                    text = (if (c.granted) "✓ " else "✗ ") + c.label + " · " + c.how,
                                    role = ZadIdentity.Role.CAPTION,
                                    d = d,
                                    color = if (c.granted) p.inkMuted else p.ink,
                                    tag = "autostart_check_" + c.id,
                                )
                            }
                            // الخطوات اللي تحت بتاعة الروم نفسه، وأندرويد ما بيديش أي طريقة نعرف بيها
                            // إن المستخدم عملها — فبنقولها صريح بدل ما نعلّم عليها «تم» من غير دليل.
                            ZadType(
                                text = "خطوات الروم تحت مش قابلة للقياس من التطبيق — مفيش API بيقول إن التشغيل التلقائي اتفعّل، فبنعرضها كلها.",
                                role = ZadIdentity.Role.CAPTION,
                                d = d,
                                color = p.inkMuted,
                                tag = "autostart_checks_limit",
                            )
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
                                    outcome = quiet("open", OemOutcome.NOTHING) { OemAutostart.open(ctx, r) }
                                },
                                showDivider = i < all.size - 1,
                            )
                        }
                    }
                }
            }
        }

        ZadBottomAction(Modifier.padding(bottom = dockReserve())) {
            ZadFilledButton(
                onClick = {
                    openedRom = rom?.label
                    outcome = quiet("open", OemOutcome.NOTHING) { OemAutostart.open(ctx, rom) }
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
