/* © زاد المسلم · 2026 */
package com.zadmuslim.app2.muhasaba

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.LayoutDirection
import com.zadmuslim.app2.DesignTokens
import com.zadmuslim.app2.SkinC
import com.zadmuslim.app2.ZadIdentity
import com.zadmuslim.app2.ZadVectors
import com.zadmuslim.app2.VIcon
import com.zadmuslim.app2.ar
import com.zadmuslim.app2.dpx
import com.zadmuslim.app2.spx
import com.zadmuslim.app2.zadClickable

/**
 * مدخل «محاسبة النفس» على الرئيسية — ضغطة واحدة من أول الشاشة.
 *
 * المشكلة اللي الملف ده بيحلها: الشاشة كانت مسجّلة في `defs()` وبتفتح، بس مدخلها الوحيد كان
 * البلاطة العامة رقم ١٧٧ من ١٨٦ — يعني ٢٩ مجموعة سكرول. «موصولة بالحساب ومدفونة بالواقع»
 * = صفر قيمة. السطر ده بيعرض حالة النهارده المقيسة من السجل نفسه، والضغط بيفتح الشاشة.
 *
 * مفيش رقم ثابت هنا: عدد الأسئلة من `MuhasabaBank.plan(اليوم)`، والمُجاب من السجل، والدرجة من
 * `MuhasabaLog.score`. اليوم من `MuhasabaStore.today()` — نفس التحويل الوحيد للزمن في البند كله.
 */
@Composable
fun MuhasabaHomeRow(dark: Boolean, onOpen: () -> Unit) {
    val p = SkinC.pal(dark)
    val ctx = LocalContext.current
    val day = MuhasabaStore.today()
    val plan = remember(day) { MuhasabaBank.plan(day) }
    val log = remember(day) { MuhasabaStore.load(ctx) }
    val total = plan.size
    val answered = log.answered(day)
    val state = if (answered == 0) {
        "لسه ما سجّلتش النهاردة · " + ar(total) + " سؤال"
    } else {
        ar(answered) + " من " + ar(total) + " · درجة " + ar(log.score(day)) + "٪"
    }
    val shape = RoundedCornerShape(SkinC.R.chip)
    Row(
        Modifier
            .fillMaxWidth()
            .clip(shape)
            .background(p.surface)
            .border(dpx(DesignTokens.DIVIDER_DP), p.ink.copy(alpha = DesignTokens.DIVIDER_ALPHA), shape)
            .zadClickable(onClick = onOpen)
            .heightIn(min = dpx(DesignTokens.TOUCH_TARGET_DP.toFloat()))
            .padding(horizontal = dpx(DesignTokens.SPACE[3].toFloat()), vertical = dpx(DesignTokens.SPACE[2].toFloat()))
            .testTag("home_muhasaba"),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(dpx(DesignTokens.SPACE[1].toFloat()))) {
            Text(
                "محاسبة النفس",
                color = p.ink,
                fontSize = spx(ZadIdentity.textSp(ZadIdentity.Role.LABEL)),
                maxLines = 1,
                softWrap = false,
            )
            Text(
                state,
                color = p.inkSoft,
                fontSize = spx(ZadIdentity.textSp(ZadIdentity.Role.CAPTION)),
                maxLines = 1,
                softWrap = false,
            )
        }
        Spacer(Modifier.width(SkinC.S.g8))
        // السهم بيتقلب في RTL: «افتح الشاشة» بيشاور ناحية نهاية السطر.
        val rtl = LocalLayoutDirection.current == LayoutDirection.Rtl
        Icon(
            ZadVectors.of(VIcon.CHEVRON),
            null,
            Modifier.size(SkinC.S.inlineIcon).graphicsLayer { scaleX = if (rtl) -1f else 1f },
            tint = p.inkSoft,
        )
    }
}
