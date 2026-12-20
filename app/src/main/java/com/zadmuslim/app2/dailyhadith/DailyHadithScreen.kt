/* © زاد المسلم · 2026 */
package com.zadmuslim.app2.dailyhadith

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.TextStyle
import com.zadmuslim.app2.DesignTokens
import com.zadmuslim.app2.Text
import com.zadmuslim.app2.ZadCard
import com.zadmuslim.app2.ZadIdentity
import com.zadmuslim.app2.ZadRule
import com.zadmuslim.app2.ZadTextButton
import com.zadmuslim.app2.ZadType
import com.zadmuslim.app2.ar
import com.zadmuslim.app2.deeds.DeedCalendar
import com.zadmuslim.app2.dpx
import com.zadmuslim.app2.plural
import com.zadmuslim.app2.zadClickable
import com.zadmuslim.app2.zadPalette

/**
 * شاشة «حديث اليوم»: حديث النهارده كامل، وأرشيف الأيام اللي فاتت، وبحث في الأحاديث، ومشاركة الكارت كصورة.
 *
 * كل المحتوى من الأصل المشحون ([DailyHadith])، وكل اختيار حتمي بالتاريخ — فالأرشيف مش مخزَّن،
 * بيتحسب من نفس القاعدة اللي اختارت حديث النهارده. مفيش شبكة، ومفيش صلاحيات.
 */
@Composable
fun DailyHadithScreen() {
    val d = ZadIdentity.current
    val p = zadPalette(d)
    val ctx = LocalContext.current
    // 2026-12-13: نفس دالة اليوم اللي الرئيسية بتستعملها — يوم واحد في التطبيق كله.
    val today = remember { DailyHadith.todayEpoch(System.currentTimeMillis(), java.util.TimeZone.getDefault()) }
    val entries = remember { DailyHadith.load(ctx) }
    var selected by remember { mutableStateOf<DailyHadithEntry?>(null) }
    var query by remember { mutableStateOf("") }
    var shareMsg by remember { mutableStateOf("") }
    var page by remember { mutableIntStateOf(0) }

    val todays = remember(entries, today) { DailyHadith.ofDay(today) }

    Box(Modifier.fillMaxSize().background(p.surface)) {
        Column(
            Modifier.fillMaxSize().verticalScroll(rememberScrollState())
                .padding(horizontal = dpx(d.rowPadDp))
                .padding(top = dpx(ZadIdentity.space(4)), bottom = dpx(ZadIdentity.space(6))),
        ) {
            val shown = selected
            if (shown != null) {
                DetailPage(d, p, shown, onBack = { selected = null },
                    onShare = {
                        shareMsg = if (HadithCardImage.share(ctx, shown)) "الصورة جاهزة في قائمة المشاركة"
                        else "مش قادر أجهّز الصورة"
                    })
                if (shareMsg.isNotEmpty())
                    ZadType(shareMsg, ZadIdentity.Role.CAPTION, d, p.inkMuted,
                        modifier = Modifier.padding(top = dpx(ZadIdentity.space(2))).testTag("dh_share_msg"))
                return@Column
            }

            ZadType("حديث اليوم", ZadIdentity.Role.HEADLINE, d, p.ink,
                modifier = Modifier.fillMaxWidth(), tag = "dh_title")
            val civil = DeedCalendar.civilOf(today)
            ZadType(
                ar(civil.day) + " / " + ar(civil.month) + " / " + ar(civil.year),
                ZadIdentity.Role.CAPTION, d, p.inkMuted,
                modifier = Modifier.fillMaxWidth().padding(top = dpx(ZadIdentity.space(1))).testTag("dh_date"),
            )

            if (todays == null) {
                ZadType(DailyHadith.EMPTY, ZadIdentity.Role.BODY, d, p.inkMuted,
                    modifier = Modifier.padding(top = dpx(ZadIdentity.space(4))).testTag("dh_empty"))
            } else {
                FullCard(d, p, todays, onShare = {
                    shareMsg = if (HadithCardImage.share(ctx, todays)) "الصورة جاهزة في قائمة المشاركة"
                    else "مش قادر أجهّز الصورة"
                })
                if (shareMsg.isNotEmpty())
                    ZadType(shareMsg, ZadIdentity.Role.CAPTION, d, p.inkMuted,
                        modifier = Modifier.padding(top = dpx(ZadIdentity.space(2))).testTag("dh_share_msg_alt"))
            }

            // ===== البحث =====
            ZadRule(d, p, insetStartDp = 0f, tag = "dh_rule_search")
            ZadType("ابحث في الأحاديث", ZadIdentity.Role.LABEL, d, p.inkMuted,
                modifier = Modifier.padding(top = dpx(ZadIdentity.space(3))).testTag("dh_search_head"))
            BasicTextField(
                value = query,
                onValueChange = { query = it },
                textStyle = TextStyle(color = p.ink),
                modifier = Modifier.fillMaxWidth().padding(top = dpx(ZadIdentity.space(2)))
                    .heightIn(min = dpx(DesignTokens.TOUCH_TARGET_DP.toFloat()))
                    .background(p.raised, RoundedCornerShape(dpx(ZadIdentity.space(2))))
                    .border(dpx(DesignTokens.HAIRLINE_DP), p.border, RoundedCornerShape(dpx(ZadIdentity.space(2))))
                    .padding(dpx(ZadIdentity.space(2))).testTag("dh_search_field"),
            )
            val results = remember(query, entries) {
                if (query.trim().isEmpty()) emptyList() else DailyHadith.search(query)
            }
            if (query.trim().isNotEmpty()) {
                ZadType(
                    if (results.isEmpty()) "مفيش نتيجة" else ar(results.size) + " " + plural(results.size, "نتيجة", "نتيجتان", "نتائج"),
                    ZadIdentity.Role.CAPTION, d, p.inkMuted,
                    modifier = Modifier.padding(top = dpx(ZadIdentity.space(2))).testTag("dh_search_count"),
                )
                for (e in results) HitRow(d, p, e, onOpen = { selected = e })
            }

            // ===== الأرشيف =====
            ZadRule(d, p, insetStartDp = 0f, tag = "dh_rule_archive")
            ZadType("أرشيف الأيام", ZadIdentity.Role.LABEL, d, p.inkMuted,
                modifier = Modifier.padding(top = dpx(ZadIdentity.space(3))).testTag("dh_archive_head"))
            val archive = remember(entries, today, page) { DailyHadith.archive(today - page * 30, 30) }
            if (archive.isEmpty()) {
                ZadType("مفيش أرشيف معروض", ZadIdentity.Role.CAPTION, d, p.inkMuted,
                    modifier = Modifier.padding(top = dpx(ZadIdentity.space(2))).testTag("dh_archive_empty"))
            }
            for ((day, e) in archive) {
                val civil2 = DeedCalendar.civilOf(day)
                Row(
                    Modifier.fillMaxWidth().padding(top = dpx(ZadIdentity.space(2)))
                        .heightIn(min = dpx(DesignTokens.TOUCH_TARGET_DP.toFloat()))
                        .zadClickable { selected = e }
                        .heightIn(min = dpx(DesignTokens.TOUCH_TARGET_DP.toFloat()))
                        .testTag("dh_arch_" + day),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    ZadType(
                        ar(civil2.day) + "/" + ar(civil2.month),
                        ZadIdentity.Role.CAPTION, d, p.inkMuted,
                        tag = "dh_arch_date_" + day,
                    )
                    Column(Modifier.weight(1f).padding(start = dpx(ZadIdentity.space(3)))) {
                        ZadType(e.source, ZadIdentity.Role.CAPTION, d, p.ink,
                            maxLines = 1, tag = "dh_arch_src_" + day)
                        ZadType(matnOf(e), ZadIdentity.Role.CAPTION, d, p.inkMuted,
                            maxLines = 2, tag = "dh_arch_txt_" + day)
                    }
                    ZadType(e.grade, ZadIdentity.Role.CAPTION, d, p.primaryInk)
                }
            }
            Row(Modifier.fillMaxWidth().padding(top = dpx(ZadIdentity.space(3))),
                horizontalArrangement = Arrangement.spacedBy(dpx(ZadIdentity.space(2)))) {
                ZadTextButton({ if (page > 0) page -= 1 }, Modifier.heightIn(min = dpx(DesignTokens.TOUCH_TARGET_DP.toFloat())).testTag("dh_prev")) { Text("أحدث") }
                ZadTextButton({ page += 1 }, Modifier.heightIn(min = dpx(DesignTokens.TOUCH_TARGET_DP.toFloat())).testTag("dh_next")) { Text("أقدم") }
            }

            ZadType(
                ar(DailyHadith.count()) + " " + plural(DailyHadith.count(), "حديثًا", "حديثان", "أحاديث") +
                    " · " + DailyHadith.license(),
                ZadIdentity.Role.CAPTION, d, p.inkMuted,
                modifier = Modifier.padding(top = dpx(ZadIdentity.space(4))).testTag("dh_license"),
            )
        }
    }
}

@Composable
private fun FullCard(
    d: ZadIdentity.Direction,
    p: ZadIdentity.Palette,
    e: DailyHadithEntry,
    onShare: () -> Unit,
) {
    var withChain by remember(e) { mutableStateOf(false) }
    ZadCard(d, p, Modifier.fillMaxWidth().padding(top = dpx(ZadIdentity.space(3)))) {
        HadithOrnament(p.primary, p.border, Modifier.fillMaxWidth())
        ZadType(if (withChain) e.text else matnOf(e), ZadIdentity.Role.TITLE, d, p.ink,
            modifier = Modifier.padding(top = dpx(ZadIdentity.space(2))).testTag("dh_text"))
        ZadType(e.source, ZadIdentity.Role.CAPTION, d, p.inkMuted,
            modifier = Modifier.padding(top = dpx(ZadIdentity.space(2))).testTag("dh_source"))
        ZadType("الدرجة: " + e.grade, ZadIdentity.Role.LABEL, d, p.primaryInk,
            modifier = Modifier.padding(top = dpx(ZadIdentity.space(1))).testTag("dh_grade"))
        ZadType(e.gradeBasis, ZadIdentity.Role.CAPTION, d, p.inkMuted,
            modifier = Modifier.padding(top = dpx(ZadIdentity.space(1))).testTag("dh_grade_basis"))
        if (!e.bab.isNullOrEmpty())
            ZadType(e.bab, ZadIdentity.Role.CAPTION, d, p.inkMuted,
                modifier = Modifier.padding(top = dpx(ZadIdentity.space(1))).testTag("dh_bab"))
        Row(Modifier.fillMaxWidth().padding(top = dpx(ZadIdentity.space(3))),
            horizontalArrangement = Arrangement.spacedBy(dpx(ZadIdentity.space(2)))) {
            ZadTextButton({ withChain = !withChain }, Modifier.heightIn(min = dpx(DesignTokens.TOUCH_TARGET_DP.toFloat())).testTag("dh_chain_toggle")) {
                Text(if (withChain) "المتن فقط" else "النص بالسند")
            }
            ZadTextButton(onShare, Modifier.heightIn(min = dpx(DesignTokens.TOUCH_TARGET_DP.toFloat())).testTag("dh_share")) { Text("شارك كصورة") }
        }
    }
}

@Composable
private fun HitRow(d: ZadIdentity.Direction, p: ZadIdentity.Palette, e: DailyHadithEntry, onOpen: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().padding(top = dpx(ZadIdentity.space(2)))
            .heightIn(min = dpx(DesignTokens.TOUCH_TARGET_DP.toFloat()))
            .zadClickable(onClick = onOpen)
            .heightIn(min = dpx(DesignTokens.TOUCH_TARGET_DP.toFloat()))
            .testTag("dh_hit_" + e.id),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f)) {
            ZadType(e.source, ZadIdentity.Role.CAPTION, d, p.ink)
            ZadType(matnOf(e), ZadIdentity.Role.CAPTION, d, p.inkMuted, maxLines = 2)
        }
        ZadType(e.grade, ZadIdentity.Role.CAPTION, d, p.primaryInk)
    }
}

@Composable
private fun DetailPage(
    d: ZadIdentity.Direction,
    p: ZadIdentity.Palette,
    e: DailyHadithEntry,
    onBack: () -> Unit,
    onShare: () -> Unit,
) {
    ZadTextButton(onBack, Modifier.heightIn(min = dpx(DesignTokens.TOUCH_TARGET_DP.toFloat())).testTag("dh_back")) { Text("الأرشيف") }
    ZadType(e.source, ZadIdentity.Role.HEADLINE, d, p.ink,
        modifier = Modifier.fillMaxWidth().padding(top = dpx(ZadIdentity.space(2))).testTag("dh_detail_src"))
    HadithOrnament(p.primary, p.border, Modifier.fillMaxWidth().padding(top = dpx(ZadIdentity.space(2))))
    ZadType(e.text, ZadIdentity.Role.BODY, d, p.ink,
        modifier = Modifier.padding(top = dpx(ZadIdentity.space(2))).testTag("dh_detail_text"))
    if (e.bab.isNotEmpty())
        ZadType(e.bab, ZadIdentity.Role.CAPTION, d, p.inkMuted,
            modifier = Modifier.padding(top = dpx(ZadIdentity.space(2))).testTag("dh_detail_bab"))
    ZadType("الدرجة: " + e.grade + " — " + e.gradeBasis, ZadIdentity.Role.CAPTION, d, p.primaryInk,
        modifier = Modifier.padding(top = dpx(ZadIdentity.space(2))).testTag("dh_detail_grade"))
    ZadTextButton(onShare, Modifier.padding(top = dpx(ZadIdentity.space(3))).testTag("dh_detail_share")) {
        Text("شارك كصورة")
    }
}
