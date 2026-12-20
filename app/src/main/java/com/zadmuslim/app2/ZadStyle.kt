/* جميع الحقوق محفوظة — دار حمزة للنشر والتوزيع */
/* © زاد المسلم · 2026 */
package com.zadmuslim.app2

import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight

/**
 * خط الاتجاه كـ[TextStyle]: نفس سلّم [ZadIdentity.TypeScale] اللى [ZadType] بيقرا منه،
 * بس بيرجّع TextStyle عشان كل `Text(..., style = …)` موجود يفضل زي ما هو وما يتلمسش.
 *
 * ليه الملف ده: كان فيه ١٤٧ موضع على `MaterialTheme.typography` في الشجرة. خط Material مش بيعرف
 * الاتجاه أصلًا، فكل النصوص دي كانت بتتجاهل سلّم أ/ب/ج (الحجم وارتفاع السطر والوزن). الجسر هنا
 * بيرجّع الصف من سلّم الاتجاه المختار، فالنص بيتغيّر مع الاتجاه زي باقي النظام.
 */
fun ZadStyle(role: ZadIdentity.Role, d: ZadIdentity.Direction = ZadIdentity.current): TextStyle {
    val s = d.type.of(role)
    return TextStyle(fontSize = spx(s.size), lineHeight = spx(s.line), fontWeight = FontWeight(s.weight))
}
