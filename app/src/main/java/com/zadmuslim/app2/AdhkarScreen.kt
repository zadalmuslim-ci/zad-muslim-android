/* © زاد المسلم · 2026 */
package com.zadmuslim.app2

import androidx.compose.foundation.LocalIndication
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.interaction.MutableInteractionSource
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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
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

/**
 * شاشة الأذكار (`adhkarSabah` · `adhkarMasa` حسب التبويب المفتوح) — مستهلكة [AdhkarData].
 *
 * **النص بيتعرض حرفيًا** زي ما هو في الأصل (بلا تشكيل مضاف ولا تصحيح)، **والعدد ما بيتعرضش** لأن
 * الأصل كل قيمه `null` — [AdhkarData.Dhikr.countLabel] بترجّع فاضي وده اللي الشاشة بتستخدمه.
 * **وسطر المصدر** بيظهر بس للأذكار اللي ليها `hadith_number`.
 * **وسطر الرخصة** ثابت في آخر الشاشة: [AdhkarData.LICENSE_NOTE].
 */
@Composable
fun AdhkarScreen(
    dark: Boolean,
    fonts: SkinCFonts,
    title: String,
    items: List<AdhkarData.Dhikr>,
    /** الباب اللي الشاشة بتفتح عليه. الافتراضي ٠ (أول باب) — نفس سلوك الشاشة قبل الإضافة. */
    startTab: Int = 0,
) {
    val p = SkinC.pal(dark)
    val chapters = remember(items) { AdhkarData.chapters(items) }
    var tab by remember(items, startTab) { mutableIntStateOf(startTab.coerceIn(0, maxOf(0, chapters.size - 1))) }
    val shown = chapters.getOrNull(tab)?.second ?: emptyList()

    Column(Modifier.fillMaxSize().background(p.bg).padding(horizontal = SkinC.S.gutter)) {
        Spacer(Modifier.height(SkinC.S.g20))
        Text(title, style = SkinC.style(SkinC.Role.HEADLINE, p.ink, fonts), maxLines = 1)
        Spacer(Modifier.height(SkinC.S.g12))

        // التبويبات من أسماء الأبواب نفسها — مفيش اسم مكتوب في الكود.
        Row(Modifier.fillMaxWidth()) {
            chapters.forEachIndexed { i, ch ->
                if (i > 0) Spacer(Modifier.width(SkinC.S.g8))
                val on = i == tab
                Box(
                    Modifier.weight(1f).heightIn(min = dpx(DesignTokens.TOUCH_TARGET_DP.toFloat()))
                        .clip(RoundedCornerShape(SkinC.R.chip))
                        .background(if (on) p.gold else p.surface)
                        .border(
                            dpx(DesignTokens.DIVIDER_DP),
                            if (on) p.gold else p.ink.copy(alpha = DesignTokens.DIVIDER_ALPHA),
                            RoundedCornerShape(SkinC.R.chip),
                        )
                        .testTag("adhkar_tab_" + i)
                        .testTag("azkar_open").zadClickable(
                            indication = LocalIndication.current,
                            interactionSource = remember { MutableInteractionSource() },
                        ) { tab = i }
                        .heightIn(min = dpx(DesignTokens.TOUCH_TARGET_DP.toFloat())),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        ch.first,
                        style = SkinC.style(SkinC.Role.CAPTION, if (on) p.bg else p.inkSoft, fonts),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
        }
        Spacer(Modifier.height(SkinC.S.g12))

        LazyColumn(Modifier.weight(1f).testTag("adhkar_list")) {
            items(shown) { d ->
                Box(
                    Modifier.fillMaxWidth().padding(bottom = SkinC.S.g8).testTag("adhkar_item_" + d.itemIndex)
                        .clip(RoundedCornerShape(SkinC.R.card)).background(p.surface)
                        .border(
                            dpx(DesignTokens.DIVIDER_DP),
                            p.ink.copy(alpha = DesignTokens.DIVIDER_ALPHA),
                            RoundedCornerShape(SkinC.R.card),
                        )
                        .padding(SkinC.S.g16),
                ) {
                    Column {
                        // النص حرفي — بلا أي معالجة.
                        Text(d.text, style = SkinC.style(SkinC.Role.BODY, p.ink, fonts))
                        val count = d.countLabel()
                        val src = d.sourceLine()
                        if (count.isNotEmpty()) {
                            Spacer(Modifier.height(SkinC.S.g8))
                            Text(
                                "× " + count,
                                style = SkinC.style(SkinC.Role.CAPTION, p.gold, fonts),
                                maxLines = 1,
                            )
                        }
                        if (src.isNotEmpty()) {
                            Spacer(Modifier.height(SkinC.S.g8))
                            Text(src, style = SkinC.style(SkinC.Role.CAPTION, p.inkSoft, fonts), maxLines = 1)
                        }
                    }
                }
            }
            item {
                // الرخصة ظاهرة، مش مخفية.
                Text(
                    AdhkarData.LICENSE_NOTE,
                    style = SkinC.style(SkinC.Role.CAPTION, p.inkSoft, fonts),
                    modifier = Modifier.padding(vertical = SkinC.S.g12),
                )
            }
        }
    }
}
