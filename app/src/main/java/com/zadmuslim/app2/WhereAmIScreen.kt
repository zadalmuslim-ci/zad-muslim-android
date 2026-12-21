/* © زاد المسلم · 2026 */
package com.zadmuslim.app2

import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.sp

/**
 * أنا فين: خريطة الـ٦٠٤ صفحة كلها في شاشة واحدة. كل صفحة مربّع، والصفحة اللي وقفت عندها
 * بلون بارز، وعلاماتك بإطار. تدوس على أي صفحة تفتحها في المصحف.
 *
 * مفيش بيانات جديدة: [Store.lastRead] و[Store.bookmarks] موجودين أصلًا، والخريطة رسم للـ٦٠٤ رقم.
 */
private const val PER_ROW = 10

@Composable
fun WhereAmIScreen() {
    val d = ZadIdentity.current
    val p = zadPalette(d)
    val last = Store.lastRead
    val marks = Store.bookmarks
    val total = 604
    val rows = (total + PER_ROW - 1) / PER_ROW

    LazyColumn(
        Modifier.fillMaxSize().testTag("where_screen"),
        contentPadding = PaddingValues(bottom = dockReserve())
    ) {
        item(key = "t") {
            ZadLargeTitle("أنا فين", d, p, tag = "where_title", sub = "٦٠٤ صفحة في نظرة — اللي وقفت عندها وعلاماتك")
        }
        item(key = "legend") {
            Row(
                Modifier.fillMaxWidth()
                    .padding(horizontal = dpx(DesignTokens.WHERE_LEGEND_PAD_X_DP), vertical = dpx(ZadIdentity.space(2))),
                horizontalArrangement = Arrangement.spacedBy(dpx(DesignTokens.SCREEN_MARGIN.toFloat())),
            ) {
                Text(if (last in 1..total) "وقفت عند صفحة $last" else "لسه ما بدأتش", color = p.primary, fontSize = spx(DesignTokens.WHERE_TEXT_SP),
                    modifier = Modifier.weight(1f, fill = false).testTag("where_stop"),
                    maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text("علاماتك: ${Digits.num(ar(marks.size))}", color = p.inkMuted, fontSize = spx(DesignTokens.WHERE_TEXT_SP),
                    modifier = Modifier.weight(1f, fill = false).testTag("where_marks"),
                    maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
        }
        items(rows) { r ->
            Row(
                Modifier.fillMaxWidth().padding(
                    horizontal = dpx(DesignTokens.SCREEN_MARGIN.toFloat()),
                    vertical = dpx(DesignTokens.WHERE_ROW_PAD_Y_DP),
                ),
                horizontalArrangement = Arrangement.spacedBy(dpx(ZadIdentity.space(1)))
            ) {
                for (c in 0 until PER_ROW) {
                    val page = r * PER_ROW + c + 1
                    if (page > total) {
                        Box(Modifier.weight(1f).heightIn(min = dpx(DesignTokens.WHERE_CELL_MIN_H_DP)))
                    } else {
                        val isLast = page == last
                        val isMark = marks.contains(page)
                        Box(
                            Modifier
                                .weight(1f)
                                // 2026-12-12 (G172): الهدف التفاعلي كان ٣٤dp — تحت أرضية ٤٤.
                                // `minimumInteractiveComponentSize` بتوسّع مساحة اللمس لـ٤٨ بلا تغيير الشكل المرئي،
                                // فالحجم اللي المستخدم شايفه زي ما هو والهدف بقى مطابق.
                                .heightIn(min = dpx(DesignTokens.WHERE_CELL_MIN_H_DP))
                                .minimumInteractiveComponentSize()
                                .background(if (isLast) p.primary else p.raised, zadShape(d, 8))
                                .border(dpx(DesignTokens.HAIRLINE_DP), if (isMark) p.primary else p.border, zadShape(d, 8))
                                .testTag("whereAmI_open").zadClickable { Nav.go("mushaf", page) }
                                .testTag("where_page_$page"),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                "$page",
                                color = if (isLast) p.onPrimary else p.inkMuted,
                                fontSize = spx(DesignTokens.WHERE_HINT_SP),
                                modifier = Modifier.padding(vertical = dpx(ZadIdentity.space(1))),
                                fontWeight = if (isMark || isLast) FontWeight.Bold else FontWeight.Normal,
                                textAlign = TextAlign.Center
                            )
                        }
                    }
                }
            }
        }
    }
}
