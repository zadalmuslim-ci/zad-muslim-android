/* © زاد المسلم · 2026 */
package com.zadmuslim.app2

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.dp

/**
 * شاشة «أيقونة التطبيق» — ١١ اختيارًا: الأصلية + ١٠ بدائل.
 *
 * كل صف بيعرض الأيقونة نفسها من `res` ([Image] على الـmipmap المشحون، مش رسم بالكود)، واسمها،
 * واللون، وعلامة «المختارة». الضغط بيندّه [AppIcons.select] اللي بيقلب الـactivity-alias عند
 * النظام، فاللانشر بيحدّث الأيقونة من غير ما التطبيق يتقفل.
 *
 * التاجات: appicons_list · appicons_head · appicons_now · appicons_row_<n> · appicons_name_<n> ·
 * appicons_mark_<n> (المختارة). الصفوف بترتيب ثابت: الأصلية (0) وبعدها 1..10.
 */

/**
 * 2026-12-12: `painterResource` بيرفض أي XML **مش vector ومش صورة نقطية**، و`mipmap-anydpi-v26/*.xml`
 * هو `adaptive-icon` — يعني القايمة كانت بتقع عند أول صف على أندرويد ٨+ (على الجهاز، مش في التست بس).
 * الطريق الصح: نقرا الـ**Drawable** (بيتعامل مع adaptive-icon) ونرسمه على Bitmap مرة واحدة.
 * صفر تغيير في الأصول: نفس المورد، طريقة تحميل مختلفة.
 *
 * **والفشل مش بيسكت:** لو الـDrawable مش متاح، بنرسم مربّع رمادى واسم الأيقونة حرفه الأول، وبنكتب
 * `Log.w` بالـid — لأن أيقونة شفافة معناها المستخدم شايف فراغ ومش عارف ليه.
 */
private fun mipmapPainter(ctx: android.content.Context, id: Int, label: String): androidx.compose.ui.graphics.painter.Painter {
    val d = try { ctx.getDrawable(id) } catch (e: Throwable) { null }
    val w = d?.intrinsicWidth?.takeIf { it > 0 } ?: 96
    val h = d?.intrinsicHeight?.takeIf { it > 0 } ?: 96
    val bmp = android.graphics.Bitmap.createBitmap(w, h, android.graphics.Bitmap.Config.ARGB_8888)
    val c = android.graphics.Canvas(bmp)
    if (d != null) {
        d.setBounds(0, 0, w, h)
        d.draw(c)
    } else {
        c.drawColor(0xFFBDBDBD.toInt())
        val paint = android.graphics.Paint().apply {
            color = 0xFF37474F.toInt(); textSize = h * 0.5f; isAntiAlias = true
            textAlign = android.graphics.Paint.Align.CENTER
        }
        c.drawText(label.take(1), w / 2f, h * 0.5f + h * 0.18f, paint)
        android.util.Log.w("AppIcons", "mipmap drawable unavailable id=$id label=$label — placeholder drawn")
    }
    return androidx.compose.ui.graphics.painter.BitmapPainter(bmp.asImageBitmap())
}

@Composable
fun AppIconsScreen(tag: String = "appicons") {
    val d = ZadIdentity.current
    val p = v2Palette(d)
    val ctx = LocalContext.current
    var cur by remember { mutableIntStateOf(AppIcons.current) }
    var failed by remember { mutableStateOf(false) }
    val rows = remember { listOf(null) + AppIcons.ALL }   // null = الأصلية

    LazyColumn(
        Modifier.fillMaxSize().testTag("${tag}_list"),
        contentPadding = PaddingValues(bottom = dockReserve()),
    ) {
        item(key = "head") {
            ZadLargeTitle(
                "أيقونة التطبيق",
                d,
                p,
                tag = "${tag}_head",
                sub = "اختر أيقونة، بتتغيّر على شاشة التطبيقات على طول",
            )
        }
        item(key = "now") {
            Column(Modifier.fillMaxWidth().padding(horizontal = dpx(d.rowPadDp), vertical = dpx(ZadIdentity.space(2)))) {
                ZadType(
                    text = "الحالية: " + AppIcons.labelOf(cur),
                    role = ZadIdentity.Role.LABEL,
                    d = d,
                    color = p.inkMuted,
                    tag = "${tag}_now",
                )
                ZadType(
                    text = ar(AppIcons.count) + " بديلًا مشحونًا في التطبيق، وكل واحدة أصل PNG مش رسم بالكود",
                    role = ZadIdentity.Role.CAPTION,
                    d = d,
                    color = p.inkMuted,
                )
                if (failed) {
                    ZadType(
                        text = "النظام رفض تغيير الأيقونة على الجهاز ده. الاختيار ما اتغيّرش.",
                        role = ZadIdentity.Role.CAPTION,
                        d = d,
                        color = p.primaryInk,
                        tag = "${tag}_failed",
                    )
                }
            }
        }
        items(rows.size, key = { "i$it" }) { i ->
            val icon = rows[i]
            val n = icon?.n ?: AppIcons.DEFAULT
            val selected = n == cur
            Row(
                Modifier
                    .fillMaxWidth()
                    .testTag("${tag}_row_$n")
                    .zadClickable(kind = HapticKind.COMMIT) {
                        failed = !AppIcons.select(ctx, n)
                        cur = AppIcons.current
                    }
                    .heightIn(min = dpx(DesignTokens.TOUCH_TARGET_DP.toFloat()))
                    .padding(horizontal = dpx(d.rowPadDp), vertical = dpx(ZadIdentity.space(2))),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Image(
                    painter = mipmapPainter(ctx, icon?.mipmap ?: R.mipmap.ic_launcher, icon?.name ?: "ز"),
                    contentDescription = if (icon == null) "أيقونة التطبيق الأصلية" else "معاينة أيقونة التطبيق",
                    modifier = Modifier
                        .size(dpx(ZadIdentity.space(14)))
                        .clip(zadShape(d, 16))
                        .border(dpx(DesignTokens.HAIRLINE_DP), p.border, zadShape(d, 16))
                        .testTag("${tag}_pic_$n"),
                )
                Column(Modifier.weight(1f).padding(start = dpx(ZadIdentity.space(3)))) {
                    ZadType(
                        text = AppIcons.labelOf(n),
                        role = ZadIdentity.Role.TITLE,
                        d = d,
                        color = p.ink,
                        maxLines = 1,
                        tag = "${tag}_name_$n",
                    )
                    ZadType(
                        text = if (icon == null) "المشحونة مع التطبيق" else icon.note,
                        role = ZadIdentity.Role.CAPTION,
                        d = d,
                        color = p.inkMuted,
                        maxLines = 1,
                    )
                }
                if (selected) {
                    Box(
                        Modifier
                            .size(dpx(ZadIdentity.space(6)))
                            .background(p.primary, zadShape(d, 99))
                            .testTag("${tag}_mark_$n"),
                    )
                } else {
                    Box(Modifier.size(dpx(ZadIdentity.space(6))))
                }
            }
            if (i < rows.size - 1) {
                Box(
                    Modifier
                        .fillMaxWidth()
                        .padding(start = dpx(d.rowPadDp + ZadIdentity.space(14)))
                        .size(dpx(DesignTokens.HAIRLINE_DP))
                        .background(p.border.copy(alpha = 0.5f)),
                )
            }
        }
        item(key = "foot") {
            ZadType(
                text = "بعض اللانشرات بتأخد ثانية لحد ما تعرض الأيقونة الجديدة، ومفيش داعي تقفل التطبيق.",
                role = ZadIdentity.Role.CAPTION,
                d = d,
                color = p.inkMuted,
                modifier = Modifier.padding(horizontal = dpx(d.rowPadDp), vertical = dpx(ZadIdentity.space(3))),
                tag = "${tag}_foot",
            )
        }
    }
}
