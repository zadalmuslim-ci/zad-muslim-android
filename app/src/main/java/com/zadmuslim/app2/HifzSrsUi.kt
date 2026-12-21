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
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.style.TextOverflow
import zadcore.Hifz

/**
 * «مستحق النهارده» — كارت مختصر فوق [HifzStore] الوحيد (٢٠٢٦-١٢-١٢).
 *
 * **العيب اللي اتصلّح:** الكارت ده كان بيقرا ويكتب في مخزن تاني (`srs_<id>`) غير اللي
 * شاشة «ورد المراجعة» بتقراه، فالمراجعة من هنا ما كانتش بتظهر هناك والعكس. دلوقتي
 * الاتنين على `hifz.deck`، والتقييم بيمرّ من [HifzStore.review] — مسار واحد.
 *
 * الزرّين الأساسيين «حفظت / نسيت» لأن ده القرار اللي المستخدم بياخده فعلًا؛ التقييم
 * الستّي التفصيلي في شاشة الورد. صفر شبكة، والجدول محلي في نفس المخزن المشفّر.
 */
@Composable
fun HifzDueToday(
    dark: Boolean,
    fonts: SkinCFonts,
    title: String,
    emptyText: String,
    onChanged: () -> Unit = {},
) {
    val p = SkinC.pal(dark)
    var tick by remember { mutableIntStateOf(0) }
    val today = remember(tick) { HifzStore.today() }
    val deck = remember(tick) { HifzStore.loadDeck() }
    val due = remember(tick) { Hifz.due(deck, today) }

    Column(Modifier.fillMaxWidth()) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(
                Modifier.size(dpx(DesignTokens.TOUCH_TARGET_DP.toFloat()))
                    .clip(RoundedCornerShape(SkinC.R.iconSquare))
                    .background(p.gold.copy(alpha = DesignTokens.ICON_SLOT_TINT_ALPHA)),
                contentAlignment = Alignment.Center,
            ) { Icon(ZadVectors.of(VIcon.BOOKMARK), null, Modifier.size(SkinC.S.rowIcon), tint = p.gold) }
            Spacer(Modifier.width(SkinC.S.g12))
            Column(Modifier.weight(1f)) {
                Text(title, style = SkinC.style(SkinC.Role.TITLE, p.ink, fonts), maxLines = 1)
                Spacer(Modifier.height(SkinC.S.g2))
                Text(
                    "مستحق: " + Digits.num(due.size) + " · محفوظ: " + Digits.num(deck.size),
                    style = SkinC.style(SkinC.Role.CAPTION, p.inkSoft, fonts),
                    maxLines = 1,
                )
            }
        }
        Spacer(Modifier.height(SkinC.S.g8))

        if (due.isEmpty()) {
            Text(emptyText, style = SkinC.style(SkinC.Role.BODY, p.inkSoft, fonts), maxLines = 2)
            return@Column
        }
        due.take(5).forEachIndexed { i, item ->
            Row(Modifier.fillMaxWidth().padding(vertical = SkinC.S.g6), verticalAlignment = Alignment.CenterVertically) {
                Text(
                    item.title,
                    style = SkinC.style(SkinC.Role.BODY, p.ink, fonts),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f),
                )
                // «حفظت» = ٤ و«نسيت» = ١: الزرّين بياخدوا نفس درجات SM-2 المعروفة، فالحساب في [Hifz] وحده.
                listOf("حفظت" to 4, "نسيت" to 1).forEach { (label, q) ->
                    Spacer(Modifier.width(SkinC.S.g6))
                    Box(
                        Modifier
                            .clip(RoundedCornerShape(SkinC.R.chip))
                            .background(if (q >= Hifz.PASS) p.gold.copy(alpha = DesignTokens.ICON_SLOT_TINT_ALPHA) else p.surface)
                            .border(
                                dpx(DesignTokens.DIVIDER_DP),
                                p.ink.copy(alpha = DesignTokens.DIVIDER_ALPHA),
                                RoundedCornerShape(SkinC.R.chip),
                            )
                            .zadClickable(
                                indication = LocalIndication.current,
                                interactionSource = remember { MutableInteractionSource() },
                            ) {
                                HifzStore.review(item.id, q, HifzStore.today())
                                tick++
                                onChanged()
                            }
                            // توكن اللمس **بعد** الـclickable: قبله مساحة اللمس بتفضل أصغر من ٤٤.
                            .heightIn(min = dpx(DesignTokens.TOUCH_TARGET_DP.toFloat()))
                            // ٢٠٢٦-١٢-١٢: تاج فعل لكل زر — هارنس الزراير بيعدّد ويضغط بالاسم،
                            // وزر بلا تاج = صفر دليل. الرقم فهرس الصف عشان يتدوّر عليه بالترتيب.
                            .testTag("hifz_srs_" + (if (q >= Hifz.PASS) "done" else "forgot") + "_" + i)
                            .padding(horizontal = SkinC.S.g8),
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(label, style = SkinC.style(SkinC.Role.CAPTION, p.inkSoft, fonts), maxLines = 1)
                    }
                }
            }
            if (i < minOf(due.size, 5) - 1) SkinC.Hairline(p)
        }
    }
}
