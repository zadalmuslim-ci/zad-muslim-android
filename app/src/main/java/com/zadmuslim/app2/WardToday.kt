/* © زاد المسلم · 2026 */
package com.zadmuslim.app2

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp

/** مدة ظهور مؤشّر التحديث في الرئيسية — حركة، مش قياس: التحديث نفسه بيحصل في نفس اللحظة. */
internal const val REFRESH_SPINNER_MS = 600L

/**
 * بطاقة «ورد النهاردة» وشعلة الأيام المتصلة — تعريف واحد بيرسم في الرئيسية (التخطيط العادي
 * والتخطيط الزخرفي) وجوّه اللوحة الجانبية. مفيش نسختين من نفس النص أو نفس الرقم.
 *
 * كل الأرقام من [WardDay] (واللي بياخدها من محرّك الختمة/المراجعة)، فالبطاقة واللوحة والشاشات
 * ما بيختلفوش على رقم. الشعلة **مرسومة بالمسارات** من ألوان السمة الأساسية ([ZadIdentity.Palette.primary])
 * — مفيش لون جديد ومفيش صورة ومفيش شخصية كرتونية.
 */
@Composable
fun WardTodayCard(
    modifier: Modifier = Modifier,
    compact: Boolean = false,
    onOpen: (String, Int) -> Unit = { id, a -> Nav.go(id, a) },
) {
    val d = ZadIdentity.current
    val p = zadPalette(d)
    val ctx = LocalContext.current
    // رقم الإصدار: أي «خلصت وردي» من أي مكان بيزوّده، فالبطاقة واللوحة بيتحدّثوا سوا.
    val stamp = WardDay.version.intValue
    val streak = remember(stamp, ctx) { WardDay.view(ctx) }
    val ward = remember(stamp, ctx) { WardDay.todayWard(ctx) }
    val label = remember(stamp, ctx) { WardDay.dayLabel(ctx) }
    CardGlass(modifier.fillMaxWidth().testTag("ward_card")) {
        Column(Modifier.fillMaxWidth().padding(dpx(ZadIdentity.space(4)))) {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                StreakFlame(streak.streak)
                Spacer(Modifier.weight(1f))
                ZadType(
                    text = stateText(streak),
                    role = ZadIdentity.Role.CAPTION,
                    d = d,
                    color = p.inkMuted,
                    tag = "ward_state",
                )
            }
            ZadType(
                text = label,
                role = ZadIdentity.Role.LABEL,
                d = d,
                color = p.inkMuted,
                modifier = Modifier.padding(top = dpx(ZadIdentity.space(2))),
                tag = "ward_day",
            )
            ZadType(
                text = ward.detail,
                role = ZadIdentity.Role.BODY,
                d = d,
                color = p.ink,
                modifier = Modifier.padding(top = dpx(ZadIdentity.space(1))),
                tag = "ward_detail",
            )
            // الكسر بيبان، ما بيتخبّاش: «فاتك يوم» بنص صريح، مش شعلة صفر وبس.
            if (streak.broken) {
                ZadType(
                    text = resetText(streak.missed),
                    role = ZadIdentity.Role.CAPTION,
                    d = d,
                    color = p.inkMuted,
                    modifier = Modifier.padding(top = dpx(ZadIdentity.space(2))),
                    tag = "ward_reset_note",
                )
            }
            if (!compact) {
                Row(
                    Modifier.fillMaxWidth().padding(top = dpx(ZadIdentity.space(3))),
                    horizontalArrangement = Arrangement.spacedBy(dpx(ZadIdentity.space(2))),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    ZadFilledButton(
                        onClick = {
                            if (!streak.todayDone && WardDay.markDone(ctx)) {
                                WardDay.version.intValue = WardDay.version.intValue + 1
                            }
                        },
                        enabled = !streak.todayDone,
                        modifier = Modifier.testTag("ward_done"),
                    ) { Text(if (streak.todayDone) "خلصت النهاردة" else "خلصت وردي") }
                    ZadTextButton(
                        onClick = { onOpen(ward.route, ward.page) },
                        modifier = Modifier.testTag("ward_open"),
                    ) { Text("افتح الورد") }
                }
            }
        }
    }
}

/** نص الحالة بلغة المستخدم: خلص / مستمر / وقفت / لسه. */
internal fun stateText(v: zadcore.WardStreak.View): String = when {
    v.todayDone -> "خلصت ورد النهاردة"
    v.broken -> "الشعلة وقفت"
    v.streak > 0 -> "مستمر من " + ar(v.streak) + " يوم"
    else -> "لسه ما بدأتش"
}

/** نص الكسر: عدد الأيام اللي فاتت من غير ورد، والبداية من تاني. */
internal fun resetText(missed: Int): String =
    if (missed <= 1) "فاتك يوم كامل من غير ورد، فالشعلة رجعت صفر. النهاردة بداية جديدة."
    else "فاتك " + ar(missed) + " يوم من غير ورد، فالشعلة رجعت صفر. النهاردة بداية جديدة."

/**
 * الشعلة والرقم. الشكل من مسارين منحنيين على نفس لون السمة الأساسي، والقلب أفتح بشفافية من
 * نفس اللون — صفر ألوان جديدة، وصفر صور، وحجمها من سلّم أيقونات الاتجاه.
 */
@Composable
fun StreakFlame(count: Int, modifier: Modifier = Modifier) {
    val d = ZadIdentity.current
    val p = zadPalette(d)
    Row(modifier.testTag("ward_streak"), verticalAlignment = Alignment.CenterVertically) {
        Canvas(Modifier.size(dpx(d.iconRowDp))) {
            val w = size.width
            val h = size.height
            val flame = Path().apply {
                moveTo(w * 0.5f, 0f)
                cubicTo(w * 0.98f, h * 0.34f, w * 0.86f, h * 0.80f, w * 0.5f, h)
                cubicTo(w * 0.14f, h * 0.80f, w * 0.02f, h * 0.34f, w * 0.5f, 0f)
                close()
            }
            drawPath(flame, p.primary)
            drawCircle(p.onPrimary.copy(alpha = 0.55f), radius = w * 0.15f, center = Offset(w * 0.5f, h * 0.68f))
        }
        ZadType(
            text = ar(count),
            role = ZadIdentity.Role.TITLE,
            d = d,
            color = p.primaryInk,
            modifier = Modifier.padding(start = dpx(ZadIdentity.space(1))),
            tag = "ward_streak_count",
        )
    }
}
