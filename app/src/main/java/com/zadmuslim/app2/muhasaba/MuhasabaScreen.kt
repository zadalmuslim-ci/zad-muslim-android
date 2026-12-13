/* © زاد المسلم · 2026 */
package com.zadmuslim.app2.muhasaba

import android.content.Intent
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import com.zadmuslim.app2.DesignTokens
import com.zadmuslim.app2.ErrLog
import com.zadmuslim.app2.Reminders
import com.zadmuslim.app2.Text
import com.zadmuslim.app2.ZadCard
import com.zadmuslim.app2.ZadIdentity
import com.zadmuslim.app2.ZadRule
import com.zadmuslim.app2.ZadTextButton
import com.zadmuslim.app2.ZadType
import com.zadmuslim.app2.ar
import com.zadmuslim.app2.deeds.DeedCalendar
import com.zadmuslim.app2.deeds.DeedLog
import com.zadmuslim.app2.deeds.DeedsStore
import com.zadmuslim.app2.dpx
import com.zadmuslim.app2.plural
import com.zadmuslim.app2.zadClickable
import com.zadmuslim.app2.zadPalette

/**
 * شاشة محاسبة النفس — سؤال، درجة، وسجل.
 *
 * اللي بتعمله وليه:
 *  · خطة اليوم بتتقرا من [MuhasabaBank] (ثمانية ثابتة + اثنان بيتغيّروا كل يومين)، فالشاشة ما بتحملش قايمة أسئلة.
 *  · الدرجة والمعدل والسلسلة من [MuhasabaView] — نفس الدوال اللي التست بيقيسها، مش حساب جوّه الشاشة.
 *  · «مراجعة اليوم» صفحة تانية: بتعدّد اللي فات بالاسم قبل أي تصفير، والتصفير محتاج لمسة تانية.
 *  · الربط بخزنة الأعمال في الاتجاهين: العمل المسجَّل هناك بيظهر هنا كإجابة، واللي بيتسجّل هنا بيتكتب هناك
 *    بالزيادة بس — [MuhasabaDeeds] مش بيمسح عملًا أبدًا.
 *  · التصدير نص واحد بيتشارك من قائمة النظام، والاستيراد لصق نفس النص — والدمج اتحاد (ما بيمسحش إجابة).
 * صفر شبكة، وصفر صلاحيات جديدة، والتخزين مشفّر في [MuhasabaStore].
 */
@Composable
fun MuhasabaScreen() {
    val d = ZadIdentity.current
    val p = zadPalette(d)
    val ctx = LocalContext.current

    var day by remember { mutableIntStateOf(MuhasabaStore.today()) }
    var log by remember { mutableStateOf(MuhasabaStore.load(ctx)) }
    var deeds by remember { mutableStateOf(DeedsStore.load(ctx)) }
    var saveFailed by remember { mutableStateOf(false) }
    var page by remember { mutableIntStateOf(0) }
    var importOpen by remember { mutableStateOf(false) }
    var importText by remember { mutableStateOf("") }
    var importMsg by remember { mutableStateOf("") }
    // التذكير بيدخل من نظام التذكيرات الواحد (Reminders) — نفس المفتاح ونفس المنبّه ونفس القناة.
    var reminderOn by remember { mutableStateOf(Reminders.enabled(ctx, Reminders.MUHASABA)) }
    var reminderMsg by remember { mutableStateOf("") }

    val plan = remember(day) { MuhasabaBank.plan(day) }
    val eff = remember(log, deeds, day) { MuhasabaView.effective(log, deeds, day) }
    val score = MuhasabaView.score(log, deeds, day)
    val week = MuhasabaView.weekAverage(log, deeds, day)
    val streak = MuhasabaView.streak(log, deeds, day)

    fun commit(next: MuhasabaLog) {
        log = next
        saveFailed = !MuhasabaStore.save(ctx, next)
        // الربط بخزنة الأعمال: زيادة بس. لو الحفظ هناك فشل، الشاشة ما بتكذبش — نفس رسالة الحفظ.
        val merged = MuhasabaDeeds.toDeeds(next, deeds)
        if (merged.days != deeds.days) {
            val ok = DeedsStore.save(ctx, merged)
            if (ok) deeds = merged else saveFailed = true
        }
    }

    fun refreshDay() {
        day = MuhasabaStore.today()
        log = MuhasabaStore.load(ctx)
        deeds = DeedsStore.load(ctx)
    }

    Box(Modifier.fillMaxSize().background(p.surface)) {
        Column(
            Modifier.fillMaxSize().verticalScroll(rememberScrollState())
                .padding(horizontal = dpx(d.rowPadDp))
                .padding(top = dpx(ZadIdentity.space(4)), bottom = dpx(ZadIdentity.space(6))),
        ) {
            if (saveFailed) {
                ZadType("مقدرناش نحفظ. جرّب تاني.", ZadIdentity.Role.CAPTION, d, p.ink,
                    modifier = Modifier.padding(bottom = dpx(ZadIdentity.space(2))).testTag("muhasaba_save_failed"))
            }
            if (page == 0) {
                DailyPage(d, p, day, plan, eff, score, week, streak, log, deeds,
                    onSet = { id, v ->
                        val cur = log.value(day, id)
                        commit(if (cur == v) log.erase(day, id) else log.put(day, id, v))
                    },
                    onReview = { page = 1 },
                    onExport = { shareText(ctx, log) },
                    onImportOpen = { importOpen = !importOpen; importMsg = "" },
                    importOpen = importOpen, importText = importText,
                    onImportText = { importText = it },
                    importMsg = importMsg,
                    onImport = {
                        val incoming = MuhasabaCodec.decode(importText.trim())
                        if (incoming == null) importMsg = "النص مش نسخة صالحة من محاسبة النفس"
                        else {
                            commit(log.mergedWith(incoming))
                            importMsg = "اتدمج " + ar(incoming.recordedDays) + " يومًا — مفيش يوم اتشال"
                            importText = ""
                        }
                    },
                    reminderOn = reminderOn,
                    reminderMsg = reminderMsg,
                    onToggleReminder = {
                        val next = !reminderOn
                        val err = Reminders.set(ctx, Reminders.MUHASABA, next)
                        if (err == null) { reminderOn = next; reminderMsg = "" } else reminderMsg = err
                    },
                    onToday = { refreshDay() },
                )
            } else {
                ReviewPage(d, p, day, log, deeds, plan,
                    onBack = { page = 0 },
                    onReset = { commit(log.clear(day)); page = 0 },
                )
            }
        }
    }
}

@Composable
private fun DailyPage(
    d: ZadIdentity.Direction,
    p: ZadIdentity.Palette,
    day: Int,
    plan: List<MuhasabaQuestion>,
    eff: Map<String, Int>,
    score: Int,
    week: Int,
    streak: Int,
    log: MuhasabaLog,
    deeds: DeedLog,
    onSet: (String, Int) -> Unit,
    onReview: () -> Unit,
    onExport: () -> Unit,
    onImportOpen: () -> Unit,
    importOpen: Boolean,
    importText: String,
    onImportText: (String) -> Unit,
    importMsg: String,
    onImport: () -> Unit,
    reminderOn: Boolean,
    reminderMsg: String,
    onToggleReminder: () -> Unit,
    onToday: () -> Unit,
) {
    val civil = DeedCalendar.civilOf(day)
    // حالة الفراغ معلنة: خطة اليوم بتيجي من [MuhasabaBank]، ولو رجعت فاضية الشاشة بتقولها مش بتفضل ساكتة.
    if (plan.isEmpty()) {
        ZadType("مفيش أسئلة محمّلة لليوم", ZadIdentity.Role.BODY, d, p.inkMuted,
            modifier = Modifier.fillMaxWidth().testTag("muhasaba_empty"))
        return
    }
    ZadType("محاسبة النفس", ZadIdentity.Role.HEADLINE, d, p.ink,
        modifier = Modifier.fillMaxWidth(), tag = "muhasaba_title")
    ZadType(
        "${ar(civil.day)} / ${ar(civil.month)} / ${ar(civil.year)}",
        ZadIdentity.Role.CAPTION, d, p.inkMuted,
        modifier = Modifier.fillMaxWidth().padding(top = dpx(ZadIdentity.space(1))).testTag("muhasaba_date"),
    )

    // ===== الدرجة: رقم كبير + شريط أسبوعي + سلسلة =====
    ZadCard(d, p, Modifier.fillMaxWidth().padding(top = dpx(ZadIdentity.space(3)))) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                ZadType(
                    if (score < 0) "—" else ar(score) + "٪",
                    ZadIdentity.Role.DISPLAY, d, p.ink, tag = "muhasaba_score",
                )
                ZadType("درجة النهارده", ZadIdentity.Role.CAPTION, d, p.inkMuted,
                    modifier = Modifier.padding(top = dpx(ZadIdentity.space(1))).testTag("muhasaba_score_label"))
            }
            Column(horizontalAlignment = Alignment.End) {
                ZadType(
                    if (week < 0) "—" else ar(week) + "٪",
                    ZadIdentity.Role.TITLE, d, p.ink, tag = "muhasaba_week",
                )
                ZadType("معدل الأسبوع", ZadIdentity.Role.CAPTION, d, p.inkMuted,
                    modifier = Modifier.padding(top = dpx(ZadIdentity.space(1))))
                ZadType(
                    ar(streak) + " " + plural(streak, "يوم متتابع", "يومان متتابعان", "أيام متتابعة"),
                    ZadIdentity.Role.CAPTION, d, p.inkMuted,
                    modifier = Modifier.padding(top = dpx(ZadIdentity.space(1))).testTag("muhasaba_streak"),
                )
            }
        }
        TrendBars(
            values = MuhasabaView.trend(log, deeds, day),
            desc = trendDesc(MuhasabaView.trend(log, deeds, day)),
            ink = p.ink, muted = p.inkMuted, primary = p.primary,
            modifier = Modifier.fillMaxWidth().padding(top = dpx(ZadIdentity.space(3))),
        )
        ZadType(
            ar(MuhasabaView.weekDays(log, deeds, day)) + " من " + ar(7) + " أيام مسجَّلة في الأسبوع",
            ZadIdentity.Role.CAPTION, d, p.inkMuted,
            modifier = Modifier.padding(top = dpx(ZadIdentity.space(2))).testTag("muhasaba_week_days"),
        )
    }

    // ===== الأسئلة =====
    ZadRule(d, p, insetStartDp = 0f, tag = "muhasaba_rule")
    for (q in plan) {
        QuestionRow(d, p, q, eff[q.id] ?: -1, prefilled = !log.has(day, q.id) && eff.containsKey(q.id), onSet = onSet)
    }

    // ===== الإجراءات =====
    Row(Modifier.fillMaxWidth().padding(top = dpx(ZadIdentity.space(4))),
        horizontalArrangement = Arrangement.spacedBy(dpx(ZadIdentity.space(2)))) {
        ZadTextButton(onReview, Modifier.heightIn(min = dpx(DesignTokens.TOUCH_TARGET_DP.toFloat())).testTag("muhasaba_review")) { Text("مراجعة اليوم") }
        ZadTextButton(onExport, Modifier.heightIn(min = dpx(DesignTokens.TOUCH_TARGET_DP.toFloat())).testTag("muhasaba_export")) { Text("تصدير") }
        ZadTextButton(onImportOpen, Modifier.heightIn(min = dpx(DesignTokens.TOUCH_TARGET_DP.toFloat())).testTag("muhasaba_import_open")) { Text("استيراد") }
    }
    if (importOpen) {
        Column(Modifier.fillMaxWidth().padding(top = dpx(ZadIdentity.space(2))).testTag("muhasaba_import_box")) {
            ZadType("الصق نص التصدير هنا", ZadIdentity.Role.CAPTION, d, p.inkMuted)
            BasicTextField(
                value = importText,
                onValueChange = onImportText,
                textStyle = androidx.compose.ui.text.TextStyle(color = p.ink),
                modifier = Modifier.fillMaxWidth().heightIn(min = dpx(DesignTokens.TOUCH_TARGET_DP.toFloat()))
                    .border(dpx(DesignTokens.HAIRLINE_DP), p.border, RoundedCornerShape(dpx(ZadIdentity.space(2))))
                    .padding(dpx(ZadIdentity.space(2))).testTag("muhasaba_import_field"),
            )
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(dpx(ZadIdentity.space(2)))) {
                ZadTextButton(onImport, Modifier.heightIn(min = dpx(DesignTokens.TOUCH_TARGET_DP.toFloat())).testTag("muhasaba_import_go")) { Text("ادمج") }
                ZadTextButton({ onToday() }, Modifier.heightIn(min = dpx(DesignTokens.TOUCH_TARGET_DP.toFloat())).testTag("muhasaba_today")) { Text("يوم النهارده") }
            }
            if (importMsg.isNotEmpty())
                ZadType(importMsg, ZadIdentity.Role.CAPTION, d, p.inkMuted,
                    modifier = Modifier.padding(top = dpx(ZadIdentity.space(1))).testTag("muhasaba_import_msg"))
        }
    } else {
        Row(Modifier.fillMaxWidth().padding(top = dpx(ZadIdentity.space(1)))) {
            ZadTextButton(
                { onToday() },
                Modifier.heightIn(min = dpx(DesignTokens.TOUCH_TARGET_DP.toFloat())).testTag("muhasaba_today_alt"),
            ) { Text("يوم النهارده") }
        }
    }

    // ===== التذكير الهادي =====
    ZadRule(d, p, insetStartDp = 0f, tag = "muhasaba_rule2")
    Row(Modifier.fillMaxWidth().padding(top = dpx(ZadIdentity.space(3)))
        .heightIn(min = dpx(DesignTokens.TOUCH_TARGET_DP.toFloat()))
        .zadClickable(onClick = onToggleReminder).heightIn(min = dpx(DesignTokens.TOUCH_TARGET_DP.toFloat())).testTag("muhasaba_reminder"),
        verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) {
            ZadType("تذكير واحد هادي", ZadIdentity.Role.BODY, d, p.ink)
            ZadType(
                if (reminderOn) "مفتوح · " + ar(21) + ":" + ar("00") + " كل يوم · بلا صوت"
                else "مقفول · مفيش أي إشعار",
                ZadIdentity.Role.CAPTION, d, p.inkMuted,
                modifier = Modifier.padding(top = dpx(ZadIdentity.space(1))).testTag("muhasaba_reminder_state"),
            )
        }
        Box(Modifier.size(dpx(22f)).background(if (reminderOn) p.primary else p.raised, RoundedCornerShape(dpx(11f)))
            .border(dpx(DesignTokens.HAIRLINE_DP), p.border, RoundedCornerShape(dpx(11f))))
    }
    if (reminderMsg.isNotEmpty())
        ZadType(reminderMsg, ZadIdentity.Role.CAPTION, d, p.inkMuted,
            modifier = Modifier.padding(top = dpx(ZadIdentity.space(1))).testTag("muhasaba_reminder_msg"))
}

/** صف سؤال: نصه وتحته أربع درجات. لمسة على الدرجة تسجّلها، ولمسة تانية على نفس الدرجة بتشيلها. */
@Composable
private fun QuestionRow(
    d: ZadIdentity.Direction,
    p: ZadIdentity.Palette,
    q: MuhasabaQuestion,
    value: Int,
    prefilled: Boolean,
    onSet: (String, Int) -> Unit,
) {
    Column(Modifier.fillMaxWidth().padding(top = dpx(ZadIdentity.space(3))).testTag("muhasaba_q_${q.id}")) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            ZadType(q.text, ZadIdentity.Role.BODY, d, p.ink, modifier = Modifier.weight(1f),
                tag = "muhasaba_q_text_${q.id}")
            if (prefilled)
                ZadType("من خزنة الأعمال", ZadIdentity.Role.CAPTION, d, p.inkMuted,
                    tag = "muhasaba_q_linked_${q.id}")
        }
        Row(Modifier.fillMaxWidth().padding(top = dpx(ZadIdentity.space(2))),
            horizontalArrangement = Arrangement.spacedBy(dpx(ZadIdentity.space(1)))) {
            for (v in 0..MuhasabaScale.TOP) {
                val on = value == v
                Box(
                    Modifier.weight(1f)
                        .heightIn(min = dpx(DesignTokens.TOUCH_TARGET_DP.toFloat()))
                        .background(if (on) p.primary else p.raised, RoundedCornerShape(dpx(ZadIdentity.space(2))))
                        .border(dpx(DesignTokens.HAIRLINE_DP), if (on) p.primary else p.border,
                            RoundedCornerShape(dpx(ZadIdentity.space(2))))
                        .zadClickable { onSet(q.id, v) }
                        .heightIn(min = dpx(DesignTokens.TOUCH_TARGET_DP.toFloat()))
                        .testTag("muhasaba_${q.id}_$v"),
                    contentAlignment = Alignment.Center,
                ) {
                    ZadType(MuhasabaScale.LABELS[v], ZadIdentity.Role.CAPTION, d,
                        if (on) p.onPrimary else p.inkMuted, textAlign = TextAlign.Center)
                }
            }
        }
    }
}

/** رسم التطور: عمود لكل يوم، وارتفاعه بنسبة الدرجة. اليوم الفاضي خط شعرة بس — مش صفر كدّاب. */
@Composable
private fun TrendBars(
    values: List<Int>,
    desc: String,
    ink: Color,
    muted: Color,
    primary: Color,
    modifier: Modifier = Modifier,
) {
    val h = dpx(56f)
    // القارئ الشاشي مش شايف الأعمدة: بياخد الأرقام نفسها في وصف واحد.
    Canvas(modifier.height(h).testTag("muhasaba_trend").semantics { contentDescription = desc }) {
        if (values.isEmpty()) return@Canvas
        val gap = size.width / (values.size * 6f)
        val bw = (size.width - gap * (values.size - 1)) / values.size
        for (i in values.indices) {
            val v = values[i]
            val x = i * (bw + gap)
            if (v < 0) {
                drawLine(muted.copy(alpha = 0.35f), Offset(x, size.height - 1f), Offset(x + bw, size.height - 1f), 1.5f)
                continue
            }
            val bh = (size.height - 2f) * (v / 100f).coerceIn(0.02f, 1f)
            drawRect(if (i == values.lastIndex) primary else ink.copy(alpha = 0.75f),
                topLeft = Offset(x, size.height - bh), size = androidx.compose.ui.geometry.Size(bw, bh))
        }
    }
}

/** وصف الرسم للقارئ الشاشي: الأيام المسجّلة بأرقامها، والفراغ بيتقال «من غير تسجيل». */
private fun trendDesc(values: List<Int>): String {
    val recorded = values.count { it >= 0 }
    val last = values.lastOrNull { it >= 0 }
    if (recorded == 0) return "مفيش تسجيل في آخر " + ar(values.size) + " يومًا"
    val avg = Math.round(values.filter { it >= 0 }.average()).toInt()
    return "تطور الدرجة في آخر " + ar(values.size) + " يومًا: " + ar(recorded) + " يومًا مسجَّلة، ومتوسطها " +
        ar(avg) + " بالمئة" + (last?.let { "، وآخر يوم " + ar(it) + " بالمئة" } ?: "")
}

/** صفحة المراجعة: اللي فات بالاسم، وبعدها التصفير — لمسة أولى بتفتح التأكيد، والتانية بتنفّذ. */
@Composable
private fun ReviewPage(
    d: ZadIdentity.Direction,
    p: ZadIdentity.Palette,
    day: Int,
    log: MuhasabaLog,
    deeds: DeedLog,
    plan: List<MuhasabaQuestion>,
    onBack: () -> Unit,
    onReset: () -> Unit,
) {
    var confirm by remember { mutableStateOf(false) }
    val missed = MuhasabaView.missed(log, deeds, day)
    ZadType("مراجعة اليوم", ZadIdentity.Role.HEADLINE, d, p.ink,
        modifier = Modifier.fillMaxWidth(), tag = "muhasaba_review_title")
    ZadType(
        "الأسئلة: " + ar(plan.size) + " · اللي فات: " + ar(missed.size),
        ZadIdentity.Role.CAPTION, d, p.inkMuted,
        modifier = Modifier.fillMaxWidth().padding(top = dpx(ZadIdentity.space(1))).testTag("muhasaba_review_meta"),
    )
    ZadRule(d, p, insetStartDp = 0f, tag = "muhasaba_review_rule")
    if (missed.isEmpty()) {
        ZadType("مفيش حاجة فاتت النهارده — كل الأسئلة اتسألت.", ZadIdentity.Role.BODY, d, p.ink,
            modifier = Modifier.padding(top = dpx(ZadIdentity.space(3))).testTag("muhasaba_review_none"))
    } else {
        for (q in missed) {
            val v = MuhasabaView.effective(log, deeds, day)[q.id] ?: -1
            Column(Modifier.fillMaxWidth().padding(top = dpx(ZadIdentity.space(2))).testTag("muhasaba_missed_${q.id}")) {
                ZadType(q.text, ZadIdentity.Role.BODY, d, p.ink)
                ZadType(if (v < 0) "ما اتسألش" else "درجته: " + MuhasabaScale.LABELS[v],
                    ZadIdentity.Role.CAPTION, d, p.inkMuted,
                    modifier = Modifier.padding(top = dpx(ZadIdentity.space(1))))
            }
        }
    }
    Row(Modifier.fillMaxWidth().padding(top = dpx(ZadIdentity.space(4))),
        horizontalArrangement = Arrangement.spacedBy(dpx(ZadIdentity.space(2)))) {
        ZadTextButton(onBack, Modifier.heightIn(min = dpx(DesignTokens.TOUCH_TARGET_DP.toFloat())).testTag("muhasaba_review_back")) { Text("رجوع") }
        ZadTextButton({ if (confirm) onReset() else confirm = true },
            Modifier.testTag("muhasaba_review_reset")) {
            Text(if (confirm) "أكّد التصفير" else "صفّر اليوم")
        }
    }
    if (confirm)
        ZadType("التصفير بيشيل إجابات النهارده من السجل، ومش بيشيل أي عمل في خزنة الأعمال.",
            ZadIdentity.Role.CAPTION, d, p.inkMuted,
            modifier = Modifier.padding(top = dpx(ZadIdentity.space(2))).testTag("muhasaba_review_warn"))
}

/** تصدير: نص واحد بيتشارك من قائمة النظام. مفيش كتابة على قرص برّه الكاش، ومفيش أي إرسال تلقائي. */
private fun shareText(ctx: android.content.Context, log: MuhasabaLog) {
    val text = MuhasabaCodec.encode(log)
    val i = Intent(Intent.ACTION_SEND).apply {
        type = "text/plain"
        putExtra(Intent.EXTRA_TEXT, text)
    }
    try {
        ctx.startActivity(Intent.createChooser(i, "تصدير سجل المحاسبة").addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
    } catch (e: Exception) {
        ErrLog.log("MUHASABA", "export share failed: " + e.javaClass.simpleName)
    }
}
