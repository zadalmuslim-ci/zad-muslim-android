/* © زاد المسلم · 2026 */
package com.zadmuslim.app2

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.Alignment
import androidx.compose.ui.draw.clip
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag

/**
 * Item 12, the visible half: twenty-two themes, each shown with its own colours, corner radius, border,
 * letterform and button style, so switching one changes the look and not only the hue. Robolectric opens this
 * screen on the JVM, and its pixels are rendered on the JVM as well (IconMockupTest does exactly that), so no
 * device is needed to see or to check what it draws.
 */
@Composable
fun Themes22Screen(tag: String = "themes22") {
    val list = Themes41.all()
    LazyColumn(Modifier.fillMaxSize().testTag("${tag}_list")) {
        item(key = "head") {
            Column(Modifier.padding(dpx(ZadIdentity.space(4)))) {
                Text("السمات", fontSize = spx(ZadIdentity.textSp(ZadIdentity.Role.TITLE)), modifier = Modifier.testTag("${tag}_head"))
                Text("المواصفة ${Themes22.SPEC.size} · الكتالوج ${Themes41.all().size} · الحالية: ${Themes22.Chosen.name}", fontSize = spx(ZadIdentity.textSp(ZadIdentity.Role.LABEL)), modifier = Modifier.testTag("${tag}_now"))
            }
        }
        items(list.size, key = { "t" + list[it].name }) { i ->
            val t = list[i]
            val sh = Themes22.shapeFor(t)
            val primary = hex(t.primary)
            val bg = hex(t.background)
            val surface = hex(t.surface)
            val shape = RoundedCornerShape(dpx(sh.radiusDp.toFloat()))
            Column(
                Modifier
                    .fillMaxWidth()
                    // 2026-12-13: الثيم ما بيتغيّرش على الشاشة غير لما يتكتب على القرص.
                    .testTag("themes22_pick").zadClickable { Themes22.Chosen.select(t.name) }
                    .heightIn(min = dpx(DesignTokens.TOUCH_TARGET_DP.toFloat()))
                    .background(Brush.verticalGradient(listOf(hex(t.bgTop), hex(t.bgBottom))))
                    .border(dpx(sh.borderDp.toFloat()), primary.copy(alpha = 0.55f), shape)
                    .padding(dpx(ZadIdentity.space(4)))
                    .testTag("${tag}_row_$i")
            ) {
                Row {
                    Text(t.name, color = hex(t.text), fontSize = spx(ZadIdentity.textSp(ZadIdentity.Role.BODY)), modifier = Modifier.testTag("${tag}_name_$i"))
                    Text("  ·  ${sh.fontKey} · نصف قطر ${sh.radiusDp} · إطار ${sh.borderDp} · ${sh.buttonStyle} · ${t.mode} · صبغة ${t.hueDeg}°",
                        color = hex(t.text), fontSize = spx(ZadIdentity.textSp(ZadIdentity.Role.CAPTION)), modifier = Modifier.testTag("${tag}_shape_$i"))
                }
                Row(Modifier.padding(top = dpx(ZadIdentity.space(2)))) {
                    Box(primary, shape, "${tag}_sw_p_$i")
                    Box(surface, shape, "${tag}_sw_s_$i")
                    Box(hex(t.accent), shape, "${tag}_sw_a_$i")
                    Box(hex(t.blob), shape, "${tag}_sw_b_$i")
                    // 2026-12-20: التوكنين اللي كانوا بيتحسبوا في كل مستهلك لوحده — الحد والحبر الثانوي.
                    Box(hex(t.line), shape, "${tag}_sw_l_$i")
                    Box(hex(t.muted), shape, "${tag}_sw_m_$i")
                    Text("  تباين " + ar("%.2f / %.2f / %.2f".format(
                        Themes22.ratioOnPrimary(t), Themes22.ratioOnBackground(t), Themes22.ratioOnSurface(t))),
                        color = hex(t.text), fontSize = spx(ZadIdentity.textSp(ZadIdentity.Role.CAPTION)), modifier = Modifier.testTag("${tag}_ct_$i"))
                }
                // 2026-12-13: المواصفة المعلنة «**دايرة مركزية مش بلاطات متزحلقة**» — والكود ماكانش فيه
                // دايرة خالص، كان مستطيل بزوايا مدوّرة (`RoundedCornerShape(radiusDp)`). الدايرة هنا
                // قطرها من `radiusDp` نفسه: الـband = radius*2 + tile*2، وجواها **عنصر مركزي واحد**.
                val tileDp = ZadIdentity.space(5)
                val band = dpx((sh.radiusDp * 2 + tileDp * 2).toFloat())
                androidx.compose.foundation.layout.Box(
                    Modifier.fillMaxWidth().padding(top = dpx(ZadIdentity.space(2))),
                    contentAlignment = Alignment.Center,
                ) {
                    androidx.compose.foundation.layout.Box(
                        Modifier.size(band).clip(CircleShape)
                            .background(Brush.radialGradient(listOf(primary, bg)))
                            .border(dpx(sh.borderDp.toFloat()), primary.copy(alpha = 0.55f), CircleShape)
                            .testTag("${tag}_circle_$i"),
                        contentAlignment = Alignment.Center,
                    ) {
                        androidx.compose.foundation.layout.Box(
                            Modifier.size(dpx(tileDp.toFloat())).clip(CircleShape).background(surface)
                                .border(dpx(DesignTokens.HAIRLINE_DP.toFloat()), Color(DesignTokens.SWATCH_RIM), CircleShape)
                                .testTag("${tag}_circle_center_$i"),
                        )
                    }
                }
                // 2026-12-12: سطر `t.layout` **رجّع** بعد ما اتشال بالغلط. النص ده مش لافتة: 
                // `HomeScreen.kt:98` بيمرّره على `HomeLayout.of(...)` اللي بيرسمه فعلًا،
                // و`HomeLayoutTest` بيثبّت التخطيط المتوقّع لكل سمة بالاسم.
                Text("توكنز ٧ · حد " + ar("%.1f".format(Themes22.contrast(t.line, t.background))) +
                    " · لكنة-نص " + ar("%.1f".format(Themes22.contrast(t.accentSoft, t.background))) +
                    " · ذهبي " + ar("%.1f".format(Themes22.contrast(ThemeTokens.goldOf(t.background, t.mode == "dark"), t.background))),
                    color = hex(t.text), fontSize = spx(ZadIdentity.textSp(ZadIdentity.Role.CAPTION)), modifier = Modifier.testTag("${tag}_tok_$i"))
                Text(t.layout, color = hex(t.text), fontSize = spx(ZadIdentity.textSp(ZadIdentity.Role.CAPTION)), modifier = Modifier.testTag("${tag}_layout_$i"))
                Text(t.cardShape + " · بطاقة " + ar(t.cardRadiusDp),
                    color = hex(t.text), fontSize = spx(ZadIdentity.textSp(ZadIdentity.Role.CAPTION)), modifier = Modifier.testTag("${tag}_card_$i"))
                // A sample button in this theme's own shape: raised, flat or outlined.
                Row(
                    Modifier
                        .padding(top = dpx(ZadIdentity.space(3)))
                        // ارتفاع أدنى بدل ارتفاع ثابت: ١٤sp × ١٫٣٥ = ١٨٫٩dp عند ١٠٠٪ لكن ٣٧٫٨dp عند ٢٠٠٪،
                        // فالـ٣٤dp الثابتة كانت بتقص النص عند أكبر حجم خط.
                        .heightIn(min = dpx(ZadIdentity.space(8)))
                        .background(if (sh.buttonStyle == "outlined") surface else primary, shape)
                        .border(if (sh.buttonStyle == "outlined") dpx(ZadIdentity.space(0)) else dpx(ZadIdentity.NO_BORDER_DP.toFloat()), primary, shape)
                        .padding(horizontal = dpx(ZadIdentity.space(4))),
                ) {
                    Text("زر السمة · ${t.buttonShape}", color = if (sh.buttonStyle == "outlined") primary else hex(Themes22.onPrimary(t)),
                        fontSize = spx(ZadIdentity.textSp(ZadIdentity.Role.LABEL)), modifier = Modifier.testTag("${tag}_btn_$i"))
                }
            }
        }
    }
}

@Composable
private fun Box(c: Color, shape: RoundedCornerShape, tag: String) {
    androidx.compose.foundation.layout.Box(Modifier.padding(end = dpx(ZadIdentity.space(2))).size(dpx(ZadIdentity.space(5))).background(c, shape).border(dpx(DesignTokens.HAIRLINE_DP.toFloat()), Color(DesignTokens.SWATCH_RIM), shape).testTag(tag))
}

private fun hex(h: String): Color = Color(android.graphics.Color.parseColor(h))
