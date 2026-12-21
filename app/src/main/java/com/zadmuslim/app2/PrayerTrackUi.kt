/* © زاد المسلم · 2026 */
package com.zadmuslim.app2

import androidx.compose.foundation.LocalIndication
import androidx.compose.ui.platform.testTag
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.style.TextOverflow
import java.time.LocalDate
import java.time.YearMonth
import java.time.format.DateTimeFormatter
import java.util.Locale

/**
 * واجهة تتبّع الصلاة — **مستهلك [PrayerTracker]** (البوابة G79/G99 بتطلب مستهلك مباشر).
 *
 * [PrayerTrackChips] = ٥ خانات في الرئيسية: ضغطة واحدة، والحالة ظاهرة (ذهبي = اتصلّت).
 * [PrayerWeekScreen] = أسبوع ٧ أيام × ٥ صلوات + إحصاء الشهر. كل الأرقام من الطبقة المحلية،
 * ومفيش أي نداء شبكة هنا.
 */
@Composable
fun PrayerTrackChips(
    day: String,
    dark: Boolean,
    fonts: SkinCFonts,
    onChanged: () -> Unit = {},
    onOpenWeek: () -> Unit = {},
) {
    val p = SkinC.pal(dark)
    var tick by remember(day) { mutableIntStateOf(0) }
    val mask = remember(day, tick) { PrayerTracker.read(day) }
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        // سهم صغير يفتح شاشة الأسبوع — المدخل من الكروت نفسها، مش من الإعدادات.
        Box(
            Modifier
                .clip(RoundedCornerShape(SkinC.R.chip))
                .zadClickable(onClick = { onOpenWeek() })
                .heightIn(min = dpx(DesignTokens.TOUCH_TARGET_DP.toFloat()))
                .padding(horizontal = SkinC.S.g4)
                .testTag("prayer_week_open"),
            contentAlignment = Alignment.Center,
        ) {
            // السهم بيتقلب في RTL: «افتح التفاصيل» بيشاور ناحية نهاية السطر.
            val rtl = LocalLayoutDirection.current == LayoutDirection.Rtl
            // 2026-12-13: الزر ده أيقونة بس — كان `contentDescription = null` وبلا نص ظاهر،
            // فقارئ الشاشة كان بيقول «زر» من غير اسم. الوصف بقى على الأيقونة نفسها.
            Icon(
                ZadVectors.of(VIcon.CHEVRON),
                "افتح تفاصيل الأسبوع",
                Modifier.size(SkinC.S.inlineIcon).graphicsLayer { scaleX = if (rtl) -1f else 1f },
                tint = p.inkSoft,
            )
        }
        Spacer(Modifier.width(SkinC.S.g8))
        PrayerTracker.Prayer.values().forEachIndexed { i, pr ->
            if (i > 0) Spacer(Modifier.width(SkinC.S.g8))
            val on = mask[i] == 1
            Box(
                Modifier.weight(1f)
                    .clip(RoundedCornerShape(SkinC.R.chip))
                    .background(if (on) p.gold else p.surface)
                    .border(
                        dpx(DesignTokens.DIVIDER_DP),
                        if (on) p.gold else p.ink.copy(alpha = DesignTokens.DIVIDER_ALPHA),
                        RoundedCornerShape(SkinC.R.chip),
                    )
                    .zadClickable(onClick = {
                        // 2026-12-13: اللي اتحفظ هو اللي بيتعرض — القراءة تحت من المخزن. الضغطة اللي
                        // كتابتها فشلت بتترجع لحالتها المحفوظة، والفشل بيتعدّ في WriteFaults (مش بيتبلع).
                        if (!PrayerTracker.toggleAttempt(day, pr).ok) ErrLog.log("STATE", "prayer tick not saved: " + day)
                        tick++
                        onChanged()
                    })
                    .heightIn(min = dpx(DesignTokens.TOUCH_TARGET_DP.toFloat())),
                contentAlignment = Alignment.Center,
            ) {
                Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center) {
                    Text(
                        pr.label,
                        style = SkinC.style(SkinC.Role.CAPTION, if (on) p.bg else p.inkSoft, fonts),
                        maxLines = 1,
                    )
                    Spacer(Modifier.height(SkinC.S.g2))
                    Icon(
                        ZadVectors.of(if (on) VIcon.HEART else VIcon.CLOCK),
                        null,
                        Modifier.size(SkinC.S.inlineIcon),
                        tint = if (on) p.bg else p.inkSoft,
                    )
                }
            }
        }
    }
}

/** شاشة الأسبوع: ٧ أيام × ٥ صلوات، آخر ٧ أيام فوق، وإحصاء الشهر تحت. */
@Composable
fun PrayerWeekScreen(
    dark: Boolean,
    fonts: SkinCFonts,
    title: String,
    monthLabel: String,
) {
    val p = SkinC.pal(dark)
    val today = LocalDate.now()
    // 2026-12-14 (سويب ٣٣٠ صف): الضغطة كانت بتتكتب على القرص فعلًا، لكن `week` كان `remember{}`
    // فما بيتقراش تاني ⇒ لون المربع ما بيتغيّرش أبدًا ⇒ ٣٥ ضغطة «بلا أثر» على الشاشة دي.
    var week by remember { mutableStateOf(PrayerTracker.week(today)) }
    val month = remember { PrayerTracker.monthCounts(YearMonth.now()) }
    val fmt = DateTimeFormatter.ofPattern("EEEE d", Locale("ar"))
    // الأيام اللي فيها صلاة واحدة على الأقل — منها بتتقرر حالة الفراغ.
    val loggedDays = remember(week) { week.filter { r -> r.second.any { it == 1 } } }
    Column(Modifier.fillMaxSize().background(p.bg).padding(horizontal = SkinC.S.gutter)) {
        Spacer(Modifier.height(SkinC.S.g20))
        Text(title, style = SkinC.style(SkinC.Role.HEADLINE, p.ink, fonts), maxLines = 1)
        Spacer(Modifier.height(SkinC.S.g6))
        Text(monthLabel, style = SkinC.style(SkinC.Role.CAPTION, p.inkSoft, fonts), maxLines = 1)
        Spacer(Modifier.height(SkinC.S.g20))

        Row(Modifier.fillMaxWidth()) {
            Spacer(Modifier.width(SkinC.S.g48 + SkinC.S.g8))
            PrayerTracker.Prayer.values().forEach { pr ->
                Box(Modifier.weight(1f), contentAlignment = Alignment.Center) {
                    Text(pr.label, style = SkinC.style(SkinC.Role.CAPTION, p.inkSoft, fonts), maxLines = 1)
                }
            }
        }
        // حالة فراغ معلنة: مفيش ولا صلاة مسجّلة في الأسبوع.
        if (loggedDays.isEmpty()) {
            Spacer(Modifier.height(SkinC.S.g12))
            val txt = "مفيش تسجيل لسه — سجّل صلاة من الرئيسية"
            Text(txt, style = SkinC.style(SkinC.Role.BODY, p.inkSoft, fonts), maxLines = 2)
        }
        Spacer(Modifier.height(SkinC.S.g8))
        Column(Modifier.weight(1f)) {
        week.forEachIndexed { row, (day, mask) ->
            Row(Modifier.fillMaxWidth().weight(1f).heightIn(min = SkinC.S.touch), verticalAlignment = Alignment.CenterVertically) {
                Text(
                    ar(LocalDate.parse(day).format(fmt)),
                    style = SkinC.style(SkinC.Role.CAPTION, if (row == 0) p.ink else p.inkSoft, fonts),
                    maxLines = 1,
                    modifier = Modifier.width(SkinC.S.g48 + SkinC.S.g8),
                )
                PrayerTracker.Prayer.values().forEachIndexed { i, pr ->
                    Box(Modifier.weight(1f), contentAlignment = Alignment.Center) {
                        Box(
                            Modifier.size(SkinC.S.g20).clip(RoundedCornerShape(SkinC.R.chip))
                                .background(if (mask[i] == 1) p.gold else p.surface)
                                .border(
                                    dpx(DesignTokens.DIVIDER_DP),
                                    if (mask[i] == 1) p.gold else p.ink.copy(alpha = DesignTokens.DIVIDER_ALPHA),
                                    RoundedCornerShape(SkinC.R.chip),
                                )
                                .zadClickable(onClick = {
                                    if (!PrayerTracker.toggleAttempt(day, pr).ok) ErrLog.log("STATE", "prayer tick not saved: " + day)
                                    week = PrayerTracker.week(today)
                                })
                                // الاسم: المربع كان بلا نص وبلا تاج وبلا وصف ⇒ عقدة قابلة للضغط بلا اسم.
                                .testTag("pray_" + day + "_" + pr.ordinal)
                                .semantics {
                                    contentDescription = ar(LocalDate.parse(day).format(fmt)) + " · " + pr.label +
                                        (if (mask[i] == 1) " ✓" else "")
                                }
                                .heightIn(min = dpx(DesignTokens.TOUCH_TARGET_DP.toFloat())),
                        )
                    }
                }
            }
            if (row < week.size - 1) SkinC.Hairline(p)
        }
        }

        Spacer(Modifier.height(SkinC.S.g16))
        Box(
            Modifier.fillMaxWidth().clip(RoundedCornerShape(SkinC.R.card)).background(p.surface)
                .border(
                    dpx(DesignTokens.DIVIDER_DP),
                    p.ink.copy(alpha = DesignTokens.DIVIDER_ALPHA),
                    RoundedCornerShape(SkinC.R.card),
                )
                .padding(SkinC.S.g16),
        ) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            PrayerTracker.Prayer.values().forEachIndexed { i, pr ->
                Column(Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally) {
                    Text(Digits.num(month[i]), style = SkinC.style(SkinC.Role.TITLE, p.ink, fonts))
                    Spacer(Modifier.height(SkinC.S.g2))
                    Text(pr.label, style = SkinC.style(SkinC.Role.CAPTION, p.inkSoft, fonts), maxLines = 1)
                }
            }
        }
        }
        Spacer(Modifier.height(SkinC.S.g16))
    }
}
