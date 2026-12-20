/* © زاد المسلم · 2026 */
package com.zadmuslim.app2

import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material3.OutlinedTextField
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import zadcore.Khatma

/**
 * «خطة الختمة» — تاريخ هدف، ورد يومي محسوب من الموضع الحالي، وإعادة توزيع لو فاتت أيام.
 *
 * كل الحساب في [Khatma] (منطق نقي متختبر على الـJVM). الشاشة بتعرض وبتاخد أرقام، ولو الحساب مش ممكن
 * بتقول «مستحيل بالوتيرة دي» مع أقل عدد أيام — مش بتعرض خطة بتوعد بتاريخ مش حقيقي.
 *
 * الأرقام اللي المستخدم بيكتبها (تاريخ أو صفحة) بتتقري بأرقام عربية أو لاتينية، والعرض دايمًا عربي.
 */
@Composable
fun KhatmaScreen() {
    val d = ZadIdentity.current
    val p = zadPalette(d)
    val today = remember { HifzStore.today() }
    var plan by remember { mutableStateOf(HifzStore.loadPlan()) }
    var targetText by remember { mutableStateOf("") }
    var fromText by remember { mutableStateOf("") }
    var capText by remember { mutableStateOf("") }
    var error by remember { mutableStateOf<String?>(null) }

    fun cap(): Int =
        Khatma.latinDigits(capText.trim()).toIntOrNull()?.coerceIn(1, Khatma.MAX_DAILY_PAGES)
            ?: plan?.maxDailyPages ?: Khatma.DEFAULT_MAX_DAILY_PAGES

    fun setPlan(next: Khatma.Plan) {
        // SAFE-MAIN: setPlan بيتنادى من أزرار الشاشة بس (onClick) — على الـmain
        // 2026-12-13 (G212): الخطة على الشاشة ما بتتغيّرش غير لما تتكتب على القرص.
        if (HifzStore.savePlan(next)) {
            plan = next
            error = null
        } else {
            error = SaveNote.FAILED
        }
    }

    val state = plan?.let { Khatma.reschedule(it, today) }
    // 2026-12-13 (توصيل): «دفتر نيّات الختمات» كان بيتخزن ومحدش بيقراه — النية تظهر فوق الخطة.
    val niyya = remember { UserDataDigest.last("niyyat") }

    // 2026-12-12 (تصحيح كومبايل): كان معرّفًا جوه `item("form")` ومستخدمًا في `item("empty")` كمان،
    // فالكومبايلر رجّعه Unresolved reference (KhatmaScreen.kt:153) و«No value passed for content»
    // (154) و«Too many arguments» (155) — خطأ واحد بثلاث صور. الفعل اتصعد لمستوى الشاشة، والاستخدامين شايفينه.
    // 2026-12-12 (قاعدة آبل ٥): نفس الفعل يخدم الزرار والحالة الفاضية — مفيش طريق مسدود تحت الزرار.
    val calcPlan: () -> Unit = {
        val day = Khatma.parseDate(targetText)
        val from = Khatma.latinDigits(fromText.trim()).toIntOrNull()
        if (day == null) {
            error = "اكتب التاريخ بالشكل ٢٠٢٦-٠٣-٠١"
        } else if (fromText.isNotBlank() && (from == null || from < 1 || from > Khatma.FINISHED_PAGE)) {
            error = "الصفحة من ١ لـ٦٠٤"
        } else {
            setPlan(Khatma.start(day, from ?: plan?.nextPage ?: 1, cap()))
        }
    }

    LazyColumn(
        Modifier.fillMaxSize().testTag("khatma_screen"),
        contentPadding = PaddingValues(bottom = dockReserve()),
    ) {
        item(key = "title") {
            ZadLargeTitle(
                "خطة الختمة",
                d,
                p,
                tag = "khatma_title",
                sub = "حدّد تاريخ الختام، والتطبيق يحسب وردك كل يوم من موضعك، ولو فات يوم بيعيد التوزيع على الأيام الباقية",
            )
        }
        if (niyya != null) item(key = "niyya") {
            ZadType(
                "نيّتك: " + niyya.title,
                ZadIdentity.Role.BODY, d, p.primaryInk,
                modifier = Modifier.padding(horizontal = dpx(d.rowPadDp), vertical = dpx(ZadIdentity.space(1))),
                tag = "khatma_niyya",
            )
        }
        item(key = "form") {
            ZadCard(
                d, p,
                Modifier.fillMaxWidth().padding(horizontal = dpx(d.rowPadDp), vertical = dpx(ZadIdentity.space(1)))
                    .testTag("khatma_form"),
            ) {
                OutlinedTextField(
                    value = targetText,
                    onValueChange = { targetText = it; error = null },
                    label = { Text("تاريخ الختام: ٢٠٢٦-٠٣-٠١") },
                    singleLine = true,
                    modifier = Modifier.zadFieldGlass().fillMaxWidth().testTag("khatma_target"),
                )
                Spacer(Modifier.height(dpx(ZadIdentity.space(1))))
                Row(
                    Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(dpx(ZadIdentity.space(1))),
                ) {
                    for (n in PRESETS) {
                        ZadTextButton(
                            { setPlan(Khatma.start(today + n - 1, plan?.nextPage ?: 1, cap())) },
                            modifier = Modifier.testTag("khatma_preset_" + n),
                        ) {
                            ZadType(ar(n) + " يوم", ZadIdentity.Role.CAPTION, d, p.primaryInk)
                        }
                    }
                }
                Spacer(Modifier.height(dpx(ZadIdentity.space(1))))
                OutlinedTextField(
                    value = fromText,
                    onValueChange = { fromText = it; error = null },
                    label = { Text("واقف عند صفحة (١–٦٠٤)") },
                    singleLine = true,
                    modifier = Modifier.zadFieldGlass().fillMaxWidth().testTag("khatma_from"),
                )
                Spacer(Modifier.height(dpx(ZadIdentity.space(1))))
                OutlinedTextField(
                    value = capText,
                    onValueChange = { capText = it; error = null },
                    label = { Text("أقصى ورد في اليوم (صفحات)") },
                    singleLine = true,
                    modifier = Modifier.zadFieldGlass().fillMaxWidth().testTag("khatma_cap"),
                )
                Spacer(Modifier.height(dpx(ZadIdentity.space(1))))
                ZadFilledButton(
                    calcPlan,
                    modifier = Modifier.testTag("khatma_calc"),
                    kind = HapticKind.COMMIT,
                ) { Text("احسب الخطة") }
                val e = error
                if (e != null) ZadType(e, ZadIdentity.Role.CAPTION, d, p.primaryInk, tag = "khatma_error")
            }
        }
        val s = state
        if (s == null) {
            item(key = "empty") {
                ZadCard(
                    d, p,
                    Modifier.fillMaxWidth().padding(horizontal = dpx(d.rowPadDp), vertical = dpx(ZadIdentity.space(1)))
                        .testTag("khatma_empty"),
                ) {
                    /* 2026-12-11 (G102): الحالة الفاضية على المكوّن الموحّد — نفس النص بالحرف، ومكوّن
                       واحد لكل الشاشات. الكارت اللي برّه سايبه عشان `khatma_empty` (UiTest:1052). */
                    // 2026-12-12 (تصحيح كومبايل تاني): الـtrailing lambda بترتبط بآخر بارامتر بس،
                    // وآخر بارامتر بقى `emptyActionLabel: String` مش `content` — فـ`{ }` مكانش بيروح
                    // لـcontent وطلع «No value passed for content» + «Too many arguments» في نفس اللحظة.
                    // الحل: `content` بالاسم. (البديل — ترجيع `content` آخر بارامتر — بيغيّر عقد المكوّن
                    // لكل الشاشات، والـ٣ مواضع اللي بتستخدمه مش مستاهلة الخطر.)
                    ZadStateView(
                        kind = ZadStateKind.EMPTY,
                        emptyTitle = "لسه مفيش خطة",
                        emptyBody = "اختار تاريخ ختام من فوق أو اكتبه، والتطبيق هيقولك وردك اليومي",
                        emptyAction = calcPlan,
                        emptyActionLabel = "احسب الخطة",
                        content = { },
                    )
                }
            }
        }
        when (s) {
            is Khatma.State.Planned -> {
                // 2026-12-11: البند الفاضل من التكليف — «خطة الختمة» كانت بتعرض الورد وتعدّه بس ومش بتوصل
                // للمصحف. صفحة اليوم = plan.nextPage (الصفحة الواقف عليها)، ونفس نمط ورد المراجعة:
                // WirdKhatma.kt:113-115 → Nav.go("mushaf", page).
                val todayPage = s.plan.nextPage.coerceIn(1, Khatma.TOTAL_PAGES)
                item(key = "plan") {
                    ZadCard(
                        d, p,
                        Modifier.fillMaxWidth().padding(horizontal = dpx(d.rowPadDp), vertical = dpx(ZadIdentity.space(1)))
                            .testTag("khatma_plan")
                            .testTag("khatma_a").zadClickable { Nav.go("mushaf", todayPage) }
                            .heightIn(min = dpx(DesignTokens.TOUCH_TARGET_DP.toFloat())),
                    ) {
                        ZadType("ورد النهاردة", ZadIdentity.Role.LABEL, d, p.inkMuted, tag = "khatma_portion_head")
                        // ٣٤sp: أرقام لاتينية — «٠ صفحة» كانت بتتقرى نقطة.
                        ZadType(Digits.at(s.portion, d.type.of(ZadIdentity.Role.DISPLAY).size) + " صفحة", ZadIdentity.Role.DISPLAY, d, p.primary, tag = "khatma_portion")
                        ZadType(
                            "يعادل " + Khatma.juzText(s.portion) + " جزء",
                            ZadIdentity.Role.CAPTION, d, p.inkMuted,
                        )
                        Spacer(Modifier.height(dpx(ZadIdentity.space(1))))
                        ZadType("المتبقي: " + ar(s.remaining) + " صفحة", ZadIdentity.Role.LABEL, d, p.ink, tag = "khatma_remaining")
                        ZadType("التقدم: " + ar(s.progressPercent) + "٪", ZadIdentity.Role.LABEL, d, p.ink, tag = "khatma_progress")
                        ZadType("الأيام الباقية: " + ar(s.daysLeft), ZadIdentity.Role.LABEL, d, p.ink, tag = "khatma_days")
                        ZadType(
                            "الختام المتوقع: " + Khatma.formatDate(s.finishDay),
                            ZadIdentity.Role.LABEL, d, p.inkMuted,
                            tag = "khatma_finish",
                        )
                        Spacer(Modifier.height(dpx(ZadIdentity.space(1))))
                        ZadTextButton(
                            onClick = { Nav.go("mushaf", todayPage) },
                            modifier = Modifier.fillMaxWidth().testTag("khatma_open_mushaf"),
                        ) { Text("افتح المصحف عند صفحة " + ar(todayPage)) }
                    }
                }
                item(key = "advance") {
                    Column(Modifier.fillMaxWidth().padding(horizontal = dpx(d.rowPadDp), vertical = dpx(ZadIdentity.space(1)))) {
                        ZadFilledButton(
                            { setPlan(Khatma.advance(s.plan, s.portion)) },
                            modifier = Modifier.fillMaxWidth().testTag("khatma_advance"),
                            kind = HapticKind.COMMIT,
                        ) { Text("قرأت ورد النهاردة") }
                    }
                }
            }
            is Khatma.State.Impossible -> {
                item(key = "impossible") {
                    ZadCard(
                        d, p,
                        Modifier.fillMaxWidth().padding(horizontal = dpx(d.rowPadDp), vertical = dpx(ZadIdentity.space(1)))
                            .testTag("khatma_impossible"),
                    ) {
                        ZadType("مستحيل بالوتيرة دي", ZadIdentity.Role.TITLE, d, p.primary, tag = "khatma_impossible_title")
                        ZadType(s.reason.label, ZadIdentity.Role.LABEL, d, p.inkMuted, tag = "khatma_reason")
                        Spacer(Modifier.height(dpx(ZadIdentity.space(1))))
                        ZadType(
                            "أقل عدد أيام ممكن: " + ar(s.minDays) + " يوم",
                            ZadIdentity.Role.LABEL, d, p.ink,
                            tag = "khatma_min_days",
                        )
                        ZadType(
                            "أقرب ختام: " + Khatma.formatDate(s.earliestDay),
                            ZadIdentity.Role.LABEL, d, p.ink,
                            tag = "khatma_earliest",
                        )
                        ZadType(
                            "المتبقي: " + ar(s.remaining) + " صفحة · التقدم: " + ar(s.progressPercent) + "٪",
                            ZadIdentity.Role.CAPTION, d, p.inkMuted,
                        )
                    }
                }
                // 2026-12-11: الاقتراح المحسوب كان بيتكتب في النص بس ومفيش زرار بيحفظه.
                // الزرار بيظهر فقط لما الحالة فيها اقتراح فعلي (canApply)، وبيحفظ الخطة الجديدة
                // من نفس الصفحة ونفس السقف — الشاشة بتقرا الخطة من التخزين تاني بعده.
                val view = HifzStore.planView(today)
                if (view.canApply) {
                    item(key = "suggest") {
                        Column(
                            Modifier.fillMaxWidth().padding(horizontal = dpx(d.rowPadDp), vertical = dpx(ZadIdentity.space(1)))
                        ) {
                            ZadType(view.text, ZadIdentity.Role.LABEL, d, p.ink, tag = "khatma_suggestion")
                            Spacer(Modifier.height(dpx(ZadIdentity.space(1))))
                            ZadFilledButton(
                                {
                                    if (HifzStore.applySuggestion(today)) {
                                        plan = HifzStore.loadPlan()
                                    }
                                },
                                modifier = Modifier.fillMaxWidth().testTag("khatma_apply_suggestion"),
                                kind = HapticKind.COMMIT,
                            ) { Text("اعتمد الاقتراح") }
                        }
                    }
                }
            }
            is Khatma.State.Done -> {
                item(key = "done") {
                    ZadCard(
                        d, p,
                        Modifier.fillMaxWidth().padding(horizontal = dpx(d.rowPadDp), vertical = dpx(ZadIdentity.space(1)))
                            .testTag("khatma_done"),
                    ) {
                        ZadType("خلصت الختمة", ZadIdentity.Role.TITLE, d, p.primary, tag = "khatma_done_title")
                        ZadType("تقبّل الله. تقدر تبدأ خطة جديدة من فوق", ZadIdentity.Role.LABEL, d, p.inkMuted)
                    }
                }
            }
            null -> Unit
        }
    }
}

/** الاختصارات: ٣٠ و٦٠ و٩٠ و١٢٠ يومًا من النهاردة. */
private val PRESETS = listOf(30, 60, 90, 120)
