/* © زاد المسلم · 2026 */
package com.zadmuslim.app2

import androidx.compose.foundation.LocalIndication
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.foundation.text.KeyboardOptions

/**
 * شاشة حاسبة الزكاة (`zakat`). كل الأرقام من [ZakatCalc] — الشاشة بتجمع مدخلات وبتعرض نتيجة،
 * **ومفيش فتوى هنا**: النصاب والمقدار معروضين كأرقام بحدودهم، والسعر يدخله المستخدم ويتحفظ.
 *
 * السعر الافتراضي **صفر**: لو المستخدم مدخلش سعر، الحاسبة بتقول «محتاج سعر» ومش بتطلع رقم مخترع.
 */
@Composable
fun ZakatScreen(
    dark: Boolean,
    fonts: SkinCFonts,
    title: String,
    needPriceText: String,
    sourceNote: String,
) {
    val p = SkinC.pal(dark)
    var goldG by remember { mutableStateOf("") }
    var karat by remember { mutableIntStateOf(21) }
    var goldPrice by remember { mutableStateOf(priceText("gold")) }
    var silverG by remember { mutableStateOf("") }
    var silverPrice by remember { mutableStateOf(priceText("silver")) }
    var cash by remember { mutableStateOf("") }
    var business by remember { mutableStateOf("") }
    var receivables by remember { mutableStateOf("") }
    var debts by remember { mutableStateOf("") }

    val r = remember(goldG, karat, goldPrice, silverG, silverPrice, cash, business, receivables, debts) {
        ZakatCalc.compute(
            num(goldG), karat, num(goldPrice),
            num(silverG), num(silverPrice),
            num(cash), num(business), num(receivables), num(debts),
        )
    }

    Column(
        Modifier.fillMaxSize().background(p.bg).verticalScroll(rememberScrollState())
            .padding(horizontal = SkinC.S.gutter),
    ) {
        Spacer(Modifier.height(SkinC.S.g20))
        Text(title, style = SkinC.style(SkinC.Role.HEADLINE, p.ink, fonts), maxLines = 1)
        Spacer(Modifier.height(SkinC.S.g16))

        // النتيجة أول حاجة — المستخدم بيفتح الشاشة عشان يشوف الرقم.
        Box(
            Modifier.fillMaxWidth().clip(RoundedCornerShape(SkinC.R.card)).background(p.surface)
                .border(
                    dpx(DesignTokens.DIVIDER_DP),
                    p.ink.copy(alpha = DesignTokens.DIVIDER_ALPHA),
                    RoundedCornerShape(SkinC.R.card),
                )
                .padding(SkinC.S.g16),
        ) {
            Column {
                Text(
                    modifier = Modifier.testTag("zakat_status"),
                    text = when (r.status) {
                        ZakatCalc.Status.DUE -> "الزكاة الواجبة"
                        ZakatCalc.Status.BELOW_NISAB -> "تحت النصاب"
                        ZakatCalc.Status.NEED_PRICE -> "محتاج سعر"
                    },
                    style = SkinC.style(SkinC.Role.CAPTION, p.inkSoft, fonts),
                    maxLines = 1,
                )
                Spacer(Modifier.height(SkinC.S.g4))
                Text(
                    modifier = Modifier.testTag("zakat_due"),
                    text = when (r.status) {
                        ZakatCalc.Status.DUE -> money(r.due)
                        ZakatCalc.Status.BELOW_NISAB -> money(r.net)
                        ZakatCalc.Status.NEED_PRICE -> needPriceText
                    },
                    style = SkinC.style(SkinC.Role.TITLE, if (r.status == ZakatCalc.Status.DUE) p.gold else p.ink, fonts),
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
                Spacer(Modifier.height(SkinC.S.g8))
                Text(
                    modifier = Modifier.testTag("zakat_nisab"),
                    text = (if (r.status == ZakatCalc.Status.NEED_PRICE) "النصاب: —" else "النصاب: " + money(r.nisab)) +
                        " · المقدار " + ZakatCalc.rateText(),
                    style = SkinC.style(SkinC.Role.CAPTION, p.inkSoft, fonts),
                    maxLines = 1,
                )
            }
        }

        Spacer(Modifier.height(SkinC.S.g16))
        // المدخلات: كل وعاء بسطر، والسعر بحقل مستقل بيتحفظ.
        ZakatField("الذهب (جرام)", goldG, { goldG = it }, p, fonts, tag = "zakat_gold")
        Row(Modifier.fillMaxWidth().padding(vertical = SkinC.S.g4), verticalAlignment = Alignment.CenterVertically) {
            Text("العيار", style = SkinC.style(SkinC.Role.LABEL, p.ink, fonts), modifier = Modifier.weight(1f))
            ZakatCalc.KARATS.forEach { k ->
                Spacer(Modifier.width(SkinC.S.g6))
                val on = k == karat
                Box(
                    Modifier.heightIn(min = dpx(DesignTokens.TOUCH_TARGET_DP.toFloat()))
                        .clip(RoundedCornerShape(SkinC.R.chip))
                        .testTag("zakat_karat_" + k)
                        .background(if (on) p.gold else p.surface)
                        .clickable(
                            indication = LocalIndication.current,
                            interactionSource = remember { MutableInteractionSource() },
                        ) { karat = k }
                        .heightIn(min = dpx(DesignTokens.TOUCH_TARGET_DP.toFloat()))
                        .padding(horizontal = SkinC.S.g12),
                    contentAlignment = Alignment.Center,
                ) { Text(SkinC.num(k), style = SkinC.style(SkinC.Role.CAPTION, if (on) p.bg else p.inkSoft, fonts)) }
            }
        }
        ZakatField("سعر جرام الذهب عيار ٢٤", goldPrice, { goldPrice = it; ZakatCalc.savePrice("gold", num(it)) }, p, fonts, tag = "zakat_goldprice")
        ZakatField("الفضة (جرام)", silverG, { silverG = it }, p, fonts, tag = "zakat_silver")
        ZakatField("سعر جرام الفضة", silverPrice, { silverPrice = it; ZakatCalc.savePrice("silver", num(it)) }, p, fonts, tag = "zakat_silverprice")
        ZakatField("النقد", cash, { cash = it }, p, fonts, tag = "zakat_cash")
        ZakatField("عروض التجارة", business, { business = it }, p, fonts, tag = "zakat_business")
        ZakatField("ديون لك", receivables, { receivables = it }, p, fonts, tag = "zakat_receivables")
        ZakatField("ديون عليك", debts, { debts = it }, p, fonts, tag = "zakat_debts")

        Spacer(Modifier.height(SkinC.S.g16))
        // المصدر مكتوب على الشاشة — الأرقام دي مش من عندنا.
        Text(sourceNote, style = SkinC.style(SkinC.Role.CAPTION, p.inkSoft, fonts), maxLines = 3)
        Spacer(Modifier.height(SkinC.S.g24))
    }
}

@Composable
private fun ZakatField(
    label: String,
    value: String,
    onChange: (String) -> Unit,
    p: SkinC.Pal,
    fonts: SkinCFonts,
    tag: String = "",
) {
    Row(
        Modifier.fillMaxWidth().heightIn(min = dpx(DesignTokens.TOUCH_TARGET_DP.toFloat()))
            .padding(vertical = SkinC.S.g4),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(label, style = SkinC.style(SkinC.Role.LABEL, p.ink, fonts), maxLines = 1, modifier = Modifier.weight(1f))
        Spacer(Modifier.width(SkinC.S.g8))
        Box(
            Modifier.width(dpx(DesignTokens.PAGE_JUMP_W_DP)).heightIn(min = dpx(DesignTokens.TOUCH_TARGET_DP.toFloat()))
                .clip(RoundedCornerShape(SkinC.R.chip)).background(p.surface)
                .padding(horizontal = SkinC.S.g8),
            contentAlignment = Alignment.CenterEnd,
        ) {
            BasicTextField(
                value = value,
                onValueChange = { t -> onChange(t.filter { it.isDigit() || it == '.' }) },
                singleLine = true,
                textStyle = SkinC.style(SkinC.Role.BODY, p.ink, fonts),
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                modifier = Modifier.fillMaxWidth().testTag(tag),
            )
        }
    }
}

private fun num(s: String): Double = s.trim().toDoubleOrNull() ?: 0.0

private fun priceText(key: String): String {
    val v = ZakatCalc.savedPrice(key)
    return if (v <= 0.0) "" else v.toString()
}

/** «٧٬٥٦٢٫٥٠» — فاصل آلاف عربي وفاصل عشري عربي. */
private fun money(v: Double): String {
    val neg = v < 0
    val whole = kotlin.math.abs(v).toLong()
    val frac = kotlin.math.round((kotlin.math.abs(v) - whole) * 100).toInt()
    val s = whole.toString().reversed().chunked(3).joinToString("٬").reversed()
    val digits = "\u0660\u0661\u0662\u0663\u0664\u0665\u0666\u0667\u0668\u0669"
    fun conv(t: String) = t.map { c -> if (c in '0'..'9') digits[c - '0'] else c }.joinToString("")
    val out = conv(s) + "٫" + conv((if (frac < 10) "0" + frac else "" + frac))
    return if (neg) "−" + out else out
}
