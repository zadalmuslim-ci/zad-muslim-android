/* جميع الحقوق محفوظة — دار حمزة للنشر والتوزيع */
/* © زاد المسلم · 2026 */
package com.zadmuslim.app2

import com.zadmuslim.app2.deeds.Deed
import com.zadmuslim.app2.deeds.DeedCalendar
import com.zadmuslim.app2.deeds.DeedLog
import com.zadmuslim.app2.deeds.DeedsStore
import com.zadmuslim.app2.deeds.MonthSummary

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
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
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.text.style.TextAlign

/**
 * شاشة خزنة الأعمال — سجل، مش نصيحة.
 *
 * مفيش جملة تحفيز واحدة على الشاشة: أربعة أسماء، وأرقام، وشبكة أيام.
 * اللمس على صف العمل بيسجّل النهارده/بيشيله، والزرار الأخير بيصفّر النهارده بس.
 * كل التغيير بيتحفظ فورًا في SharedPreferences (DeedsStore) — مفيش شبكة ولا صلاحيات.
 */
@Composable
fun DeedsScreen() {
    val d = ZadIdentity.current
    val p = zadPalette(d)
    val ctx = LocalContext.current

    var log by remember { mutableStateOf(DeedsStore.load(ctx)) }
    val today = remember { DeedsStore.today() }
    val todayCivil = DeedCalendar.civilOf(today)
    var shownYear by remember { mutableIntStateOf(todayCivil.year) }
    var shownMonth by remember { mutableIntStateOf(todayCivil.month) }

    // 2026-12-11: `save` بقى بيرجّع Boolean — الفشل ما يعدّيش بصمت. الحالة بتتحفظ في الذاكرة
    // عشان الشاشة تفضل متجاوبة، والرسالة بتقول للمستخدم الحقيقة لو الكتابة فشلت.
    var saveFailed by remember { mutableStateOf(false) }

    fun commit(next: DeedLog) {
        log = next
        saveFailed = !DeedsStore.save(ctx, next)
    }

    Box(Modifier.fillMaxSize().background(p.surface)) {
        if (saveFailed) {
            // الرسالة تظهر بس لما الحفظ يفشل — النجاح ما بيقولش حاجة.
            Text("مقدرناش نحفظ. جرّب تاني.",
                modifier = Modifier.padding(horizontal = dpx(d.rowPadDp), vertical = dpx(ZadIdentity.space(2)))
                    .testTag("deeds_save_failed"))
        }
        Column(
            Modifier.fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = dpx(d.rowPadDp))
                .padding(top = dpx(ZadIdentity.space(4)), bottom = dpx(ZadIdentity.space(6))),
        ) {
            // ===== الترويسة: تاريخ فقط، من غير أي جملة =====
            ZadType(
                "خزنة الأعمال",
                ZadIdentity.Role.HEADLINE,
                d,
                p.ink,
                modifier = Modifier.fillMaxWidth(),
                tag = "deeds_title",
            )
            ZadType(
                "${ar(todayCivil.day)} / ${ar(todayCivil.month)} / ${ar(todayCivil.year)}",
                ZadIdentity.Role.CAPTION,
                d,
                p.inkMuted,
                modifier = Modifier.fillMaxWidth().padding(top = dpx(ZadIdentity.space(1))),
                tag = "deeds_date",
            )
            ZadType(
                "${ar(log.recordedDayCount)} ${plural(log.recordedDayCount, "يوم مسجَّل", "يومان مسجَّلان", "أيام مسجَّلة")}",
                ZadIdentity.Role.CAPTION,
                d,
                p.inkMuted,
                modifier = Modifier.fillMaxWidth(),
                tag = "deeds_meta",
            )
            ZadRule(d, p, insetStartDp = 0f, tag = "deeds_rule_top")

            // ===== الأربعة: كل صف لمسة واحدة على النهارده =====
            for (deed in Deed.ALL) {
                DeedRow(
                    deed = deed,
                    on = log.has(today, deed),
                    streak = log.streak(deed, today),
                    ink = p.ink, muted = p.inkMuted,
                    onClick = { commit(log.toggle(today, deed)) },
                )
            }

            ZadRule(d, p, insetStartDp = 0f, tag = "deeds_rule_mid")

            // ===== الأسبوع الحالي: سبعة أعمدة، صف لكل عمل =====
            WeekStrip(log = log, today = today, ink = p.ink, muted = p.inkMuted)

            // ===== الشهر =====
            MonthHeader(
                year = shownYear, month = shownMonth, ink = p.ink, muted = p.inkMuted,
                onPrev = {
                    if (shownMonth == 1) { shownMonth = 12; shownYear -= 1 } else shownMonth -= 1
                },
                onNext = {
                    if (shownMonth == 12) { shownMonth = 1; shownYear += 1 } else shownMonth += 1
                },
            )
            DeedMonthGrid(log = log, year = shownYear, month = shownMonth, today = today, ink = p.ink, muted = p.inkMuted)
            ZadType(
                monthLine(log.summary(shownYear, shownMonth)),
                ZadIdentity.Role.CAPTION,
                d,
                p.inkMuted,
                modifier = Modifier.fillMaxWidth().padding(top = dpx(ZadIdentity.space(2))),
                tag = "deeds_month_summary",
            )

            // ===== تصفير النهارده =====
            Row(
                Modifier.fillMaxWidth().padding(top = dpx(ZadIdentity.space(4))),
                horizontalArrangement = Arrangement.Center,
            ) {
                ZadTextButton(
                    { commit(log.resetDay(today)) },
                    Modifier.testTag("deeds_reset_today"),
                ) { Text("تصفير اليوم") }
            }
        }
    }
}

/** صف عمل: مربع الحالة + الاسم + السلسلة. الارتفاع ٤٨dp على الأقل عشان هدف اللمس. */
@Composable
private fun DeedRow(
    deed: Deed,
    on: Boolean,
    streak: Int,
    ink: Color,
    muted: Color,
    onClick: () -> Unit,
) {
    val d = ZadIdentity.current
    Row(
        Modifier.fillMaxWidth()
            .zadClickable(onClick = onClick)
            // بعد الـclickable: الحد قبلها بيخلّي مساحة اللمس بحجم المحتوى بس.
            .heightIn(min = dpx(DesignTokens.TOUCH_TARGET_DP.toFloat()))
            .testTag("deed_${deed.name.lowercase()}"),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(Modifier.size(dpx(22f))) {
            Canvas(Modifier.fillMaxSize()) {
                val w = DesignTokens.DIVIDER_DP * 2f
                if (on) {
                    drawRect(color = ink, size = size)
                } else {
                    drawRect(color = muted, style = Stroke(width = w))
                }
            }
        }
        ZadType(
            deed.label,
            ZadIdentity.Role.BODY,
            d,
            if (on) ink else muted,
            modifier = Modifier.weight(1f).padding(start = dpx(ZadIdentity.space(3))),
            tag = "deed_label_${deed.name.lowercase()}",
        )
        ZadType(
            ar(streak),
            ZadIdentity.Role.CAPTION,
            d,
            muted,
            tag = "deed_streak_${deed.name.lowercase()}",
        )
    }
}

/** شريط الأسبوع: عمود لكل يوم من الأحد للسبت، ونقطة لكل عمل مسجَّل في اليوم. */
@Composable
private fun WeekStrip(log: DeedLog, today: Int, ink: Color, muted: Color) {
    val d = ZadIdentity.current
    val first = today - DeedCalendar.weekdayIndex(today)
    val names = listOf("ح", "ن", "ث", "ر", "خ", "ج", "س")
    Column(Modifier.fillMaxWidth().padding(vertical = dpx(ZadIdentity.space(2))).testTag("deeds_week")) {
        Row(Modifier.fillMaxWidth()) {
            for (i in 0 until 7) {
                val day = first + i
                Column(
                    Modifier.weight(1f),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    ZadType(names[i], ZadIdentity.Role.CAPTION, d, muted, tag = "wk_name_$i")
                    Box(Modifier.size(dpx(28f)).padding(top = dpx(ZadIdentity.space(0)))) {
                        Canvas(Modifier.fillMaxSize()) {
                            val r = size.minDimension / 2f
                            val c = Offset(size.width / 2f, size.height / 2f)
                            if (day > today) return@Canvas
                            val count = Deed.ALL.count { log.has(day, it) }
                            if (day == today) drawCircle(color = muted, radius = r, center = c, style = Stroke(width = 1.5f))
                            if (count == 0) return@Canvas
                            drawCircle(color = ink, radius = r * (0.30f + 0.16f * count), center = c)
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun MonthHeader(
    year: Int, month: Int, ink: Color, muted: Color,
    onPrev: () -> Unit, onNext: () -> Unit,
) {
    val d = ZadIdentity.current
    Row(
        Modifier.fillMaxWidth().padding(top = dpx(ZadIdentity.space(4))),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        ZadTextButton(onPrev, Modifier.testTag("deeds_prev_month")) { Text("‹") }
        ZadType(
            "${ar(month)} / ${ar(year)}",
            ZadIdentity.Role.TITLE,
            d,
            ink,
            tag = "deeds_month_label",
            textAlign = TextAlign.Center,
        )
        ZadTextButton(onNext, Modifier.testTag("deeds_next_month")) { Text("›") }
    }
}

/** شبكة الشهر: خانة فاضية في الأول، وبعدها رقم اليوم وتحته أربع خانات للأعمال الأربعة. */
@Composable
private fun DeedMonthGrid(
    log: DeedLog, year: Int, month: Int, today: Int,
    ink: Color, muted: Color,
) {
    val d = ZadIdentity.current
    val cells = DeedCalendar.monthGrid(year, month)
    val firstEpoch = DeedCalendar.firstEpochDayOfMonth(year, month)
    Column(Modifier.fillMaxWidth().padding(top = dpx(ZadIdentity.space(1))).testTag("deeds_month_grid")) {
        var i = 0
        while (i < cells.size) {
            Row(Modifier.fillMaxWidth()) {
                for (col in 0 until 7) {
                    val cell = cells.getOrNull(i + col)
                    val isToday = cell != null && firstEpoch + cell - 1 == today
                    val frame = if (isToday)
                        Modifier.border(dpx(DesignTokens.HAIRLINE_THICK_DP), muted, RoundedCornerShape(dpx(ZadIdentity.space(2))))
                    else Modifier
                    Box(
                        Modifier.weight(1f).aspectRatio(1f).then(frame),
                        contentAlignment = Alignment.Center,
                    ) {
                        if (cell != null) {
                            val mask = log.mask(firstEpoch + cell - 1)
                            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                ZadType(
                                    ar(cell),
                                    ZadIdentity.Role.CAPTION,
                                    d,
                                    if (mask != 0) ink else muted,
                                    tag = "deeds_day_$cell",
                                )
                                Row(horizontalArrangement = Arrangement.spacedBy(dpx(ZadIdentity.space(0)))) {
                                    for (k in 0 until 4) {
                                        val on = (mask shr k) and 1 == 1
                                        Box(
                                            Modifier.size(dpx(ZadIdentity.space(1))).background(
                                                if (on) ink else muted.copy(alpha = 0.10f),
                                            ),
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
                i += 7
            }
        }
    }
}

private fun monthLine(s: MonthSummary): String {
    val parts = Deed.ALL.joinToString("، ") { "${it.label} ${ar(s.perDeed[it] ?: 0)}" }
    return "$parts، ${ar(s.fullDays)} ${plural(s.fullDays, "يوم كامل", "يومان كاملان", "أيام كاملة")}"
}
