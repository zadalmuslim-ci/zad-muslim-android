/* © زاد المسلم · 2026 */
package com.zadmuslim.app2

import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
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
            Row(Modifier.fillMaxWidth().padding(horizontal = DesignTokens.WHERE_PAD_H_DP.dp, vertical = dpx(ZadIdentity.space(2))), horizontalArrangement = Arrangement.spacedBy(DesignTokens.WHERE_GAP_DP.dp)) {
                Text(if (last in 1..total) "وقفت عند صفحة $last" else "لسه ما بدأتش", color = p.primary, fontSize = DesignTokens.TEXT_13_SP.sp,
                    modifier = Modifier.weight(1f, fill = false).testTag("where_stop"),
                    maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text("علاماتك: ${marks.size}", color = p.inkMuted, fontSize = DesignTokens.TEXT_13_SP.sp,
                    modifier = Modifier.weight(1f, fill = false).testTag("where_marks"),
                    maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
        }
        items(rows) { r ->
            Row(
                Modifier.fillMaxWidth().padding(horizontal = DesignTokens.WHERE_GAP_DP.dp, vertical = DesignTokens.WHERE_PAD_V_DP.dp),
                horizontalArrangement = Arrangement.spacedBy(dpx(ZadIdentity.space(1)))
            ) {
                for (c in 0 until PER_ROW) {
                    val page = r * PER_ROW + c + 1
                    if (page > total) {
                        Box(Modifier.weight(1f).heightIn(min = DesignTokens.WHERE_ROW_MIN_DP.dp))
                    } else {
                        val isLast = page == last
                        val isMark = marks.contains(page)
                        Box(
                            Modifier
                                .weight(1f)
                                .heightIn(min = DesignTokens.WHERE_ROW_MIN_DP.dp)
                                .background(if (isLast) p.primary else p.raised, zadShape(d, 8))
                                .border(dpx(DesignTokens.HAIRLINE_DP), if (isMark) p.primary else p.border, zadShape(d, 8))
                                .zadClickable { Nav.go("mushaf", page) }
                                .testTag("where_page_$page"),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                "$page",
                                color = if (isLast) p.onPrimary else p.inkMuted,
                                fontSize = DesignTokens.TEXT_11_SP.sp,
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
