/* © زاد المسلم · 2026 */
package com.zadmuslim.app2

import androidx.compose.foundation.LocalIndication
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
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
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.style.TextOverflow
import java.time.LocalDate

/**
 * «مستحق النهارده» — مستهلك [HifzSrs]. عدد فوق، وبطاقات تحتها، وكل بطاقة فيها أربع ضغطات تقييم
 * (نسيت = ١ · صعب = ٣ · جيد = ٤ · سهل = ٥). الجدول كله محلي في المخزن المشفّر — صفر شبكة.
 *
 * التقييم بيتكتب فورًا (`HifzSrs.review`)، والعنصر بيختفي من القائمة لأنه اتحرك لميعاد جاي.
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
    val today = remember(tick) { LocalDate.now() }
    val due = remember(tick) { HifzSrs.due(today) }
    val known = remember(tick) { HifzSrs.knownCount() }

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
                    "مستحق: " + SkinC.num(due.size) + " · محفوظ: " + SkinC.num(known),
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
        due.take(5).forEachIndexed { i, card ->
            Row(Modifier.fillMaxWidth().padding(vertical = SkinC.S.g6), verticalAlignment = Alignment.CenterVertically) {
                Text(
                    card.id,
                    style = SkinC.style(SkinC.Role.BODY, p.ink, fonts),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f),
                )
                listOf("نسيت" to 1, "صعب" to 3, "جيد" to 4, "سهل" to 5).forEach { (label, q) ->
                    Spacer(Modifier.width(SkinC.S.g6))
                    Box(
                        Modifier
                            .heightIn(min = dpx(DesignTokens.TOUCH_TARGET_DP.toFloat()))
                            .clip(RoundedCornerShape(SkinC.R.chip))
                            .background(if (q >= 4) p.gold.copy(alpha = DesignTokens.ICON_SLOT_TINT_ALPHA) else p.surface)
                            .border(
                                dpx(DesignTokens.DIVIDER_DP),
                                p.ink.copy(alpha = DesignTokens.DIVIDER_ALPHA),
                                RoundedCornerShape(SkinC.R.chip),
                            )
                            .clickable(
                                indication = LocalIndication.current,
                                interactionSource = remember { MutableInteractionSource() },
                            ) {
                                HifzSrs.review(card.id, q, LocalDate.now())
                                tick++
                                onChanged()
                            }
                            .heightIn(min = dpx(DesignTokens.TOUCH_TARGET_DP.toFloat()))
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
