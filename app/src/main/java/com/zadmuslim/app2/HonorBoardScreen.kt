/* © زاد المسلم · 2026 */
package com.zadmuslim.app2

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import com.zadmuslim.app2.deeds.DeedCalendar
import com.zadmuslim.app2.deeds.DeedsStore
import com.zadmuslim.app2.deeds.HonorBoard

/**
 * اللوحة الشرفية: أعمال المستخدم الأربعة مرتّبين على إنجازه هو.
 *
 * مفيش شبكة ومفيش أسماء ناس تانيين: اللوحة بتقيس صاحبها. السجل جاي من `DeedsStore` نفسه
 * اللي «خزنة الأعمال» بتكتب فيه، فمفيش نسخة تانية من البيانات.
 */
@Composable
fun HonorBoardScreen(tag: String = "honor") {
    val ctx = LocalContext.current
    val d = ZadIdentity.current
    val p = zadPalette(d)
    val log = remember { DeedsStore.load(ctx) }
    val today = remember { DeedsStore.today() }
    val civil = remember { DeedCalendar.civilOf(today) }
    val rows = remember(log, today) { HonorBoard.rows(log, today, civil.year, civil.month) }

    Column(Modifier.fillMaxSize().padding(dpx(ZadIdentity.space(4)))) {
        Text(
            "اللوحة الشرفية",
            style = ZadStyle(ZadIdentity.Role.HEADLINE, d),
            modifier = Modifier.padding(bottom = dpx(ZadIdentity.space(2))).testTag(tag + "_title"),
        )
        // 2026-12-13 (توصيل): «سجلي وإنجازاتي» و«أرشيف الصدقة الجارية» كانوا بيتخزنوا ومحدش بيقراهم.
        // اللوحة هي مكانهم الطبيعي: هي اللي بتقيس صاحبها.
        val streak = remember { UserDataDigest.streak("salahLog", UserDataDigest.todayEpochDay(ctx)) }
        val sadaqa = remember { UserDataDigest.count("sadaqa") }
        // 2026-12-13 (توصيل): «سجل العبادات» كان بيتخزن ومحدش بيقراه — اللوحة بتقراه مع السلسلة.
        val ibadah = remember { UserDataDigest.count("b20Ibadah") }
        // 2026-12-13 (توصيل — الموجة ١): أسبوعك الإيماني · لوحة الحياة · لوحتي الروحية.
        // التلاتة لوحات بتتخزن ومحدش بيقراها؛ اللوحة الشرفية هي مكانها.
        val iweek = remember { UserDataDigest.count("iweek") }
        val lifeChart = remember { UserDataDigest.count("lifeChart") }
        val spiritDash = remember { UserDataDigest.count("spiritDash") }
        Text(
            "سلسلة تسجيل: " + ar(streak) + " يوم · صدقات مسجّلة: " + ar(sadaqa) + " · سجل العبادات: " + ar(ibadah),
            style = ZadStyle(ZadIdentity.Role.CAPTION, d),
            modifier = Modifier.padding(bottom = dpx(ZadIdentity.space(2))).testTag(tag + "_digest"),
        )
        Text(
            "أسبوعك الإيماني: " + ar(iweek) + " · لوحة الحياة: " + ar(lifeChart) + " · لوحتي الروحية: " + ar(spiritDash),
            style = ZadStyle(ZadIdentity.Role.CAPTION, d),
            modifier = Modifier.padding(bottom = dpx(ZadIdentity.space(2))).testTag(tag + "_boards"),
        )
        if (HonorBoard.leader(rows) == null) {
            Text(
                "مفيش أي يوم مسجَّل لسه — سجّل عملك في «خزنة الأعمال»، واللوحة هتترتب لوحدها.",
                style = ZadStyle(ZadIdentity.Role.BODY, d),
                modifier = Modifier.testTag(tag + "_empty"),
            )
            return@Column
        }
        Text(
            "ترتيب أعمالك أنت — مفيش مقارنة بحد تاني.",
            style = ZadStyle(ZadIdentity.Role.CAPTION, d),
            modifier = Modifier.padding(bottom = dpx(ZadIdentity.space(2))).testTag(tag + "_note"),
        )
        LazyColumn(
            Modifier.fillMaxSize(),
            contentPadding = PaddingValues(bottom = dockReserve()),
        ) {
            items(rows.size, key = { i -> i }) { i ->
                val r = rows[i]
                ZadListRow(
                    d = d, p = p,
                    title = ar(i + 1) + ". " + r.deed.label,
                    sub = ar(HonorBoard.line(r)),
                    showDivider = i != rows.size - 1,
                )
            }
        }
    }
}
