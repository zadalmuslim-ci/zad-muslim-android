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
    val list = Themes37.all()
    LazyColumn(Modifier.fillMaxSize().testTag("${tag}_list")) {
        item(key = "head") {
            Column(Modifier.padding(dpx(ZadIdentity.space(4)))) {
                Text("السمات", fontSize = spx(ZadIdentity.textSp(ZadIdentity.Role.TITLE)), modifier = Modifier.testTag("${tag}_head"))
                Text("الحالية: ${Themes22.Chosen.name}", fontSize = spx(ZadIdentity.textSp(ZadIdentity.Role.LABEL)), modifier = Modifier.testTag("${tag}_now"))
                // مواصفة التصميم (٢٢ سمة بخطوطها وأشكالها) + الكتالوج المعروض (٣٧). الرقمان مقروءان هنا
                // عشان يبان الفرق لو أي واحد اتغيّر — مش تزيين.
                Text("المواصفة ${Themes22.SPEC.size} · الكتالوج ${Themes37.all().size}",
                    fontSize = spx(ZadIdentity.textSp(ZadIdentity.Role.CAPTION)), modifier = Modifier.testTag("${tag}_counts"))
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
                    .zadClickable { Themes22.Chosen.select(t.name) }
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
                    // 2026-12-20: التوكنين اللي كانوا بيتحسبوا جوّه كل مستهلك لوحده — الحد والحبر الثانوي.
                    // بقوا توكنز مقروءة من السمة، والشاشة بتعرضهم زي باقي الخمسة.
                    Box(hex(t.line), shape, "${tag}_sw_l_$i")
                    Box(hex(t.muted), shape, "${tag}_sw_m_$i")
                    Text("  تباين " + ar("%.2f / %.2f / %.2f".format(
                        Themes22.ratioOnPrimary(t), Themes22.ratioOnBackground(t), Themes22.ratioOnSurface(t))),
                        color = hex(t.text), fontSize = spx(ZadIdentity.textSp(ZadIdentity.Role.CAPTION)), modifier = Modifier.testTag("${tag}_ct_$i"))
                }
                // سبعة توكنز، سطر واحد: الحد والحبر الثانوي واللكنة-كنص مقيسين على أرضية السمة.
                Text("توكنز ٧ · حد " + ar("%.1f".format(Themes22.contrast(t.line, t.background))) +
                    " · لكنة-نص " + ar("%.1f".format(Themes22.contrast(t.accentSoft, t.background))) +
                    " · ذهبي " + ar("%.1f".format(Themes22.contrast(ThemeTokens.goldOf(t.background, t.mode == "dark"), t.background))),
                    color = hex(t.text), fontSize = spx(ZadIdentity.textSp(ZadIdentity.Role.CAPTION)), modifier = Modifier.testTag("${tag}_tok_$i"))
                // 2026-12-12: سطر `t.layout` **رجّع** بعد ما اتشال بالغلط. النص ده مش لافتة: 
                // `HomeScreen.kt:98` بيمرّره على `HomeLayout.of(...)` اللي بيرسمه فعلًا،
                // و`HomeLayoutTest` بيثبّت التخطيط المتوقّع لكل سمة بالاسم.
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
                    // 2026-12-20: حبر الزرار من السمة نفسها ([Themes22.onPrimary]) مش أبيض ثابت.
                    // على لكنة فاتحة (ملاكيت #65ECDA مثلًا) الأبيض ١٫٤:١ — يعني نص الزرار مش مقروء.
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
