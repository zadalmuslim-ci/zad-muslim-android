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
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.style.TextOverflow

/**
 * شاشة «الحج والعمرة» (`hajj`) — مستهلكة [HajjGuide].
 *
 * تبويبين (عمرة · حج)، والخطوة الحالية في بطاقة، وتحتها «الشرح» و«الدعاء» و«أخطاء شائعة» —
 * **كلها من المحتوى**: أي حقل فاضي مش بيتعرض، ومفيش نص مناسك مكتوب في الكود.
 * وضع «أنا في الخطوة» = الموضع المحفوظ + زرارين (السابق/الجاية) بارتفاع لمس كامل + شريط تقدّم.
 */
@Composable
fun HajjGuideScreen(
    dark: Boolean,
    fonts: SkinCFonts,
    title: String,
    emptyText: String,
    duaLabel: String,
    mistakesLabel: String,
    prevLabel: String,
    nextLabel: String,
) {
    val p = SkinC.pal(dark)
    var track by remember { mutableStateOf(HajjGuide.Track.OMRA) }
    var tick by remember { mutableIntStateOf(0) }
    val rites = remember(track, tick) { HajjGuide.rites(track) }
    val pos = remember(track, tick) { HajjGuide.position(track) }
    val rite = rites.getOrNull(pos)

    Column(Modifier.fillMaxSize().background(p.bg).padding(horizontal = SkinC.S.gutter)) {
        Spacer(Modifier.height(SkinC.S.g20))
        Text(title, style = SkinC.style(SkinC.Role.HEADLINE, p.ink, fonts), maxLines = 1, modifier = Modifier.testTag("hajj_title"))
        Spacer(Modifier.height(SkinC.S.g12))

        // التبويبين: نفس عرض الشريحة، والحالة بلون + حد (مش لون بس).
        Row(Modifier.fillMaxWidth()) {
            HajjGuide.Track.values().forEachIndexed { i, t ->
                if (i > 0) Spacer(Modifier.width(SkinC.S.g8))
                val on = t == track
                Box(
                    Modifier.weight(1f).heightIn(min = dpx(DesignTokens.TOUCH_TARGET_DP.toFloat()))
                        .clip(RoundedCornerShape(SkinC.R.chip))
                        .background(if (on) p.gold else p.surface)
                        .border(
                            dpx(DesignTokens.DIVIDER_DP),
                            if (on) p.gold else p.ink.copy(alpha = DesignTokens.DIVIDER_ALPHA),
                            RoundedCornerShape(SkinC.R.chip),
                        )
                        .clickable(
                            indication = LocalIndication.current,
                            interactionSource = remember { MutableInteractionSource() },
                        ) { track = t; tick++ }
                        .heightIn(min = dpx(DesignTokens.TOUCH_TARGET_DP.toFloat())),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(t.label, style = SkinC.style(SkinC.Role.LABEL, if (on) p.bg else p.inkSoft, fonts), maxLines = 1, modifier = Modifier.testTag("hajj_track_" + t.name))
                }
            }
        }

        Spacer(Modifier.height(SkinC.S.g16))
        if (rite == null) {
            Text(emptyText, style = SkinC.style(SkinC.Role.BODY, p.inkSoft, fonts), maxLines = 3, modifier = Modifier.testTag("hajj_empty"))
            return@Column
        }

        // شريط التقدّم + العدد
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Text(HajjGuide.counter(track), style = SkinC.style(SkinC.Role.CAPTION, p.inkSoft, fonts), maxLines = 1, modifier = Modifier.testTag("hajj_counter"))
            Spacer(Modifier.weight(1f))
            Box(Modifier.width(dpx(DesignTokens.PAGE_JUMP_W_DP)).height(dpx(DesignTokens.DIVIDER_DP))
                .background(p.ink.copy(alpha = DesignTokens.DIVIDER_ALPHA))) {
                Box(
                    Modifier.fillMaxWidth(HajjGuide.progress(track)).height(dpx(DesignTokens.DIVIDER_DP))
                        .background(p.gold),
                )
            }
        }
        Spacer(Modifier.height(SkinC.S.g12))

        Column(Modifier.weight(1f)) {
            Box(
                Modifier.fillMaxWidth().weight(1f).clip(RoundedCornerShape(SkinC.R.card)).background(p.surface)
                    .border(
                        dpx(DesignTokens.DIVIDER_DP),
                        p.ink.copy(alpha = DesignTokens.DIVIDER_ALPHA),
                        RoundedCornerShape(SkinC.R.card),
                    )
                    .padding(SkinC.S.g16),
            ) {
                Column(Modifier.verticalScroll(rememberScrollState())) {
                    Text(rite.title, style = SkinC.style(SkinC.Role.TITLE, p.ink, fonts), maxLines = 2)
                    Spacer(Modifier.height(SkinC.S.g8))
                    Text(rite.body, style = SkinC.style(SkinC.Role.BODY, p.ink, fonts))
                    if (rite.dua.isNotEmpty()) {
                        Spacer(Modifier.height(SkinC.S.g12))
                        Text(duaLabel, style = SkinC.style(SkinC.Role.CAPTION, p.gold, fonts), maxLines = 1)
                        Spacer(Modifier.height(SkinC.S.g4))
                        Text(rite.dua, style = SkinC.style(SkinC.Role.BODY, p.ink, fonts))
                    }
                    if (rite.mistakes.isNotEmpty()) {
                        Spacer(Modifier.height(SkinC.S.g12))
                        Text(mistakesLabel, style = SkinC.style(SkinC.Role.CAPTION, p.inkSoft, fonts), maxLines = 1)
                        Spacer(Modifier.height(SkinC.S.g4))
                        Text(rite.mistakes, style = SkinC.style(SkinC.Role.BODY, p.inkSoft, fonts))
                    }
                }
            }
            Spacer(Modifier.height(SkinC.S.g16))
            // سكة الخطوات: كل خطوة برقمها، الحالية ذهبية، والضغط بينقلك. بتستخدم المساحة وبتبيّن المكان.
            rites.chunked(5).forEach { row ->
                Row(Modifier.fillMaxWidth().padding(bottom = SkinC.S.g8)) {
                    row.forEach { r ->
                        val i = rites.indexOf(r)
                        val on = i == pos
                        Box(
                            Modifier.weight(1f).heightIn(min = dpx(DesignTokens.TOUCH_TARGET_DP.toFloat()))
                                .clip(RoundedCornerShape(SkinC.R.chip))
                                .background(if (on) p.gold else p.surface)
                                .border(
                                    dpx(DesignTokens.DIVIDER_DP),
                                    if (on) p.gold else p.ink.copy(alpha = DesignTokens.DIVIDER_ALPHA),
                                    RoundedCornerShape(SkinC.R.chip),
                                )
                                .clickable(
                                    indication = LocalIndication.current,
                                    interactionSource = remember { MutableInteractionSource() },
                                ) { HajjGuide.setPosition(track, i); tick++ }
                                .heightIn(min = dpx(DesignTokens.TOUCH_TARGET_DP.toFloat())),
                            contentAlignment = Alignment.Center,
                        ) {
                            Text(
                                SkinC.num(i + 1),
                                style = SkinC.style(SkinC.Role.LABEL, if (on) p.bg else p.inkSoft, fonts),
                                maxLines = 1,
                            )
                        }
                        if (i != row.last().let { rites.indexOf(it) }) Spacer(Modifier.width(SkinC.S.g8))
                    }
                }
            }
        }

        // السابق / الجاية — ٤٨dp، والجاية ذهبية لأنها الأساسية.
        Row(Modifier.fillMaxWidth().padding(bottom = SkinC.S.g16)) {
            NavButton(prevLabel, false, HajjGuide.atStart(track), p, fonts) {
                HajjGuide.prev(track); tick++
            }
            Spacer(Modifier.width(SkinC.S.g12))
            NavButton(nextLabel, true, HajjGuide.atEnd(track), p, fonts) {
                HajjGuide.next(track); tick++
            }
        }
    }
}

@Composable
private fun androidx.compose.foundation.layout.RowScope.NavButton(
    label: String,
    primary: Boolean,
    dim: Boolean,
    p: SkinC.Pal,
    fonts: SkinCFonts,
    onClick: () -> Unit,
) {
    Box(
        Modifier.weight(1f).heightIn(min = dpx(DesignTokens.TOUCH_TARGET_DP.toFloat()))
            .clip(RoundedCornerShape(SkinC.R.button))
            .background(if (primary) p.gold else p.surface)
            .border(
                dpx(DesignTokens.DIVIDER_DP),
                if (primary) p.gold else p.ink.copy(alpha = DesignTokens.DIVIDER_ALPHA),
                RoundedCornerShape(SkinC.R.button),
            )
            .clickable(
                indication = LocalIndication.current,
                interactionSource = remember { MutableInteractionSource() },
                enabled = !dim,
            ) { onClick() }
            .heightIn(min = dpx(DesignTokens.TOUCH_TARGET_DP.toFloat())),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            label,
            style = SkinC.style(
                SkinC.Role.LABEL,
                if (primary) p.bg else p.ink.copy(alpha = if (dim) DesignTokens.MUTED_INK_ALPHA else 1f),
                fonts,
            ),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}
