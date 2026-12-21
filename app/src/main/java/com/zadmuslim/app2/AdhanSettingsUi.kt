/* © زاد المسلم · 2026 */
package com.zadmuslim.app2

import androidx.compose.foundation.LocalIndication
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.style.TextOverflow

/**
 * قسم «الصلاة والأذان» — إشعارات الصلاة، **لكل صلاة لوحدها**، ومعه زرار «اختبر الإشعار دلوقتي».
 *
 * كل صلاة ليها تلات إعدادات: التنبيه قبل الأذان (٠/٥/١٠/١٥) · الصامت · الصوت. القيم بتتخزن في
 * [AdhanPrefs] (نفس المخزن المشفّر)، والقراءة منها مباشرة — الشاشة مالهاش نسخة تانية من الحالة.
 *
 * **زرار الاختبار** بيقول نتيجة حقيقية مش «تم»: بيدوّر على ملف الصوت المختار بـ
 * `PrayerAlarms.soundUri`، ولو مش موجود بيقول فشل وليه (مفيش أصل صوت)، ولو موجود بيشغّل نفس مسار
 * الأذان (`AdhanService.start`) **بنفس الصوت اللي المنبّه بياخده** ([PrayerSettings.voiceOf])، والسطر بيقول
 * الصوت ومستوى الصوت من نفس القيمتين.
 *
 * 2026-12-12 (عيب مقيس): الأصوات السبعة كانت بتتكتب في `AdhanPrefs.voice`، والمنبّه بيقرا من
 * `PrayerSettings.voiceOf` — يعني المستخدم يختار صوت وميسمعهوش. الكتابة بقت على `AdhanSettingsState`
 * (نفس المسار اللي شاشة الأذان بتستخدمه: بيحفظ ويعيد تسليح المنبّهات)، والصامت والتنبيه المسبق فضلوا
 * في [AdhanPrefs] لأن الخدمة والجدولة بيقروا منهم فعلًا.
 */
@Composable
fun ZadAdhanSection(
    dark: Boolean,
    fonts: SkinCFonts,
    title: String,
    onChanged: () -> Unit = {},
) {
    val p = SkinC.pal(dark)
    val ctx = LocalContext.current
    var tick by remember { mutableIntStateOf(0) }
    var result by remember { mutableStateOf("") }
    // مصدر الصوت الوحيد اللي المنبّه بيقرا منه (PrayerSettings عبر AdhanSettingsState): بيحفظ ويسلّح.
    val st = remember { AdhanSettingsState(ctx) }

    Column(Modifier.fillMaxWidth()) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(
                Modifier.size(dpx(DesignTokens.TOUCH_TARGET_DP.toFloat()))
                    .clip(RoundedCornerShape(SkinC.R.iconSquare))
                    .background(p.gold.copy(alpha = DesignTokens.ICON_SLOT_TINT_ALPHA)),
                contentAlignment = Alignment.Center,
            ) { Icon(ZadVectors.of(VIcon.BELL), null, Modifier.size(SkinC.S.rowIcon), tint = p.gold) }
            Spacer(Modifier.width(SkinC.S.g12))
            Text(title, style = SkinC.style(SkinC.Role.TITLE, p.ink, fonts), maxLines = 1)
        }
        Spacer(Modifier.height(SkinC.S.g8))

        PrayerTracker.Prayer.values().forEachIndexed { i, pr ->
            val lead = remember(pr, tick) { AdhanPrefs.lead(pr) }
            val silent = remember(pr, tick) { AdhanPrefs.silent(pr) }
            // الصوت من حالة الإعدادات نفسها (state)، فأي ضغطة بتغيّر الصوت بتعيد الرسم فورًا.
            val voice = st.s.voiceOf(pr.id)
            Column(Modifier.fillMaxWidth().padding(vertical = SkinC.S.g8)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        pr.label,
                        style = SkinC.style(SkinC.Role.LABEL, p.ink, fonts),
                        maxLines = 1,
                        modifier = Modifier.weight(1f),
                    )
                    // الصامت: مفتاح واحد لكل صلاة
                    Box(
                        Modifier
                            .clip(RoundedCornerShape(SkinC.R.chip))
                            .background(if (silent) p.gold else p.surface)
                            .border(
                                dpx(DesignTokens.DIVIDER_DP),
                                if (silent) p.gold else p.ink.copy(alpha = DesignTokens.DIVIDER_ALPHA),
                                RoundedCornerShape(SkinC.R.chip),
                            )
                            .testTag("adhan_silent_" + pr.id)
                            .zadClickable(
                                indication = LocalIndication.current,
                                interactionSource = remember { MutableInteractionSource() },
                            ) {
                                // 2026-12-13: المفتاح بيتغيّر على الشاشة بس لما يتكتب على القرص.
                                // الفاشل بيرجع للقيمة المحفوظة وبيقول السبب في سطر النتيجة تحت.
                                if (!AdhanPrefs.setSilent(pr, !silent)) result = SaveNote.PREFS_FAILED
                                tick++
                                onChanged()
                            }
                            .heightIn(min = dpx(DesignTokens.TOUCH_TARGET_DP.toFloat()))
                            .padding(horizontal = SkinC.S.g12),
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(
                            if (silent) "صامت" else "مسموع",
                            style = SkinC.style(SkinC.Role.CAPTION, if (silent) p.bg else p.inkSoft, fonts),
                        )
                    }
                }
                Spacer(Modifier.height(SkinC.S.g6))
                // التنبيه قبل الأذان
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    AdhanPrefs.LEADS.forEach { m ->
                        val on = m == lead
                        Box(
                            Modifier
                                .clip(RoundedCornerShape(SkinC.R.chip))
                                .background(if (on) p.gold.copy(alpha = DesignTokens.ICON_SLOT_TINT_ALPHA) else p.surface)
                                .border(
                                    dpx(DesignTokens.DIVIDER_DP),
                                    if (on) p.gold else p.ink.copy(alpha = DesignTokens.DIVIDER_ALPHA),
                                    RoundedCornerShape(SkinC.R.chip),
                                )
                                .testTag("adhan_lead_" + pr.id + "_" + m)
                                .semantics { selected = on }
                                .zadClickable(
                                    indication = LocalIndication.current,
                                    interactionSource = remember { MutableInteractionSource() },
                                ) {
                                    // 2026-12-13: نفس قاعدة الصامت — اللي ما اتحفظش ما بيتعرضش كأنه محفوظ.
                                    if (!AdhanPrefs.setLead(pr, m)) result = SaveNote.PREFS_FAILED
                                    tick++
                                    onChanged()
                                }
                                .heightIn(min = dpx(DesignTokens.TOUCH_TARGET_DP.toFloat()))
                                .padding(horizontal = SkinC.S.g12),
                            contentAlignment = Alignment.Center,
                        ) {
                            Text(
                                if (m == 0) "بدون" else Digits.num(m) + " د",
                                style = SkinC.style(SkinC.Role.CAPTION, if (on) p.gold else p.inkSoft, fonts),
                                maxLines = 1,
                            )
                        }
                        Spacer(Modifier.width(SkinC.S.g8))
                    }
                }
                Spacer(Modifier.height(SkinC.S.g6))
                // الصوت — الاسم من `adhan/muezzins.json`، والمفاتيح من الملفات نفسها (مفيش قايمة بالإيد).
                val voiceNames = remember { Muezzins.list(ctx).associate { it.key to it.name } }
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    AdhanPrefs.VOICES.forEach { v ->
                        val on = v == voice
                        Box(
                            Modifier
                                .clip(RoundedCornerShape(SkinC.R.chip))
                                .background(if (on) p.gold else p.surface)
                                .testTag("adhan_voice_" + pr.id + "_" + v)
                                .semantics { selected = on }
                                .zadClickable(
                                    indication = LocalIndication.current,
                                    interactionSource = remember { MutableInteractionSource() },
                                ) {
                                    st.setVoice(pr.id, v)
                                    tick++
                                    onChanged()
                                }
                                .heightIn(min = dpx(DesignTokens.TOUCH_TARGET_DP.toFloat()))
                                .padding(horizontal = SkinC.S.g8),
                            contentAlignment = Alignment.Center,
                        ) {
                            Text(
                                voiceNames[v] ?: Muezzins.nameOf(v),
                                style = SkinC.style(SkinC.Role.CAPTION, if (on) p.bg else p.inkSoft, fonts),
                                maxLines = 1,
                            )
                        }
                        Spacer(Modifier.width(SkinC.S.g6))
                    }
                }
            }
            if (i < PrayerTracker.Prayer.values().size - 1) SkinC.Hairline(p)
        }

        Spacer(Modifier.height(SkinC.S.g12))
        // «اختبر الإشعار دلوقتي» — نتيجة حقيقية: نجح ولا فشل وليه.
        // الجسم مرفوع في `onTestNow` عن قصد: سلسلة الموديفاير تفضل قصيرة، و**توكن اللمس ييجي
        // بعد الـ`zadClickable` على طول** (قبله مساحة اللمس بتفضل أصغر من ٤٤).
        val onTestNow: () -> Unit = {
            val pr = PrayerTracker.Prayer.FAJR
            // نفس اللي FridayScheduler/PrayerAlarms بيبعتوه للمنبّه — مش اختيار تاني جانب الاختيار الحقيقي.
            val v = st.s.voiceOf(pr.id)
            val uri = PrayerAlarms.soundUri(ctx, v)
            val silentNow = AdhanPrefs.silent(pr)
            val leadNow = AdhanPrefs.lead(pr)
            val line = "صوت: " + (Muezzins.nameOf(v)) + " · " +
                (if (silentNow) "صامت (مستوى ٠)" else "مسموع") + " · " +
                (if (leadNow > 0) "تنبيه قبل " + leadNow + " دقيقة" else "بلا تنبيه مسبق")
            result = if (uri == null) {
                "فشل: مفيش ملف صوت لـ" + v + " — التنبيه بيوصل، الصوت لأ"
            } else {
                AdhanService.start(ctx, pr.id, v)
                "نجح · " + line
            }
        }
        Box(
            Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(SkinC.R.button))
                .background(p.gold)
                .zadClickable(
                    indication = LocalIndication.current,
                    interactionSource = remember { MutableInteractionSource() },
                ) { onTestNow() }
                .heightIn(min = dpx(DesignTokens.TOUCH_TARGET_DP.toFloat()))
                .testTag("adhan_test_now"),
            contentAlignment = Alignment.Center,
        ) {
            Text(
                "اختبر الإشعار دلوقتي",
                style = SkinC.style(SkinC.Role.LABEL, p.bg, fonts),
                maxLines = 1,
            )
        }
        if (result.isNotEmpty()) {
            Spacer(Modifier.height(SkinC.S.g8))
            Text(
                result,
                style = SkinC.style(SkinC.Role.CAPTION, p.inkSoft, fonts),
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}
