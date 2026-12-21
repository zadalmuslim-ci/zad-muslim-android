/* © زاد المسلم · 2026 */
package com.zadmuslim.app2

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag

/**
 * شاشة «الأرقام» — الإعداد الوحيد اللي بيحكم شكل كل رقم في التطبيق.
 *
 * مفيش تحويل هنا: الشاشة بتغيّر [Digits.mode] بس، وكل شاشة تانية بتقرا من [Digits.num].
 * لأن `mode` حالة Compose، الشاشات اللي مفتوحة بتتحدّث في نفس اللحظة.
 *
 * التاجات: `digits_head` · `digits_now` · `digits_<mode>` · `digits_sample_<mode>`.
 */
@Composable
fun DigitsScreen(tag: String = "digits") {
    val cur = Digits.mode
    LazyColumn(Modifier.fillMaxWidth().testTag("${tag}_list")) {
        item(key = "head") {
            Column(Modifier.padding(dpx(ZadIdentity.space(4)))) {
                Text("الأرقام", fontSize = spx(ZadIdentity.textSp(ZadIdentity.Role.TITLE)), modifier = Modifier.testTag("${tag}_head"))
                Text(
                    "شكل الأرقام في كل الشاشات: المواقيت، العدّادات، التواريخ، الأسعار.",
                    fontSize = spx(ZadIdentity.textSp(ZadIdentity.Role.CAPTION)),
                    modifier = Modifier.testTag("${tag}_now"),
                )
            }
        }
        items(DIGIT_MODES.size) { i ->
            val m = DIGIT_MODES[i]
            val on = cur == m.id
            Column(
                Modifier
                    .fillMaxWidth()
                    .zadClickable { Digits.set(m.id) }
                    .heightIn(min = dpx(DesignTokens.TOUCH_TARGET_DP.toFloat()))
                    .padding(dpx(ZadIdentity.space(4)))
                    .testTag("${tag}_${m.id}")
            ) {
                Row {
                    Text(
                        (if (on) "✓  " else "     ") + m.title,
                        fontSize = spx(ZadIdentity.textSp(ZadIdentity.Role.BODY)),
                        modifier = Modifier.testTag("${tag}_label_${m.id}"),
                    )
                    Text(
                        "   " + m.sample,
                        fontSize = spx(ZadIdentity.textSp(ZadIdentity.Role.CAPTION)),
                        modifier = Modifier.testTag("${tag}_sample_${m.id}"),
                    )
                }
                Text(
                    m.sub,
                    fontSize = spx(ZadIdentity.textSp(ZadIdentity.Role.CAPTION)),
                )
            }
        }
    }
}

/** الاختيارات التلاتة. [sample] رقم ثابت بيتعرض بشكل كل اختيار — عرض بس، مش محتوى. */
private class DigitMode(val id: String, val title: String, val sub: String, val sample: String)

private val DIGIT_MODES = listOf(
    DigitMode(Digits.AUTO, "تلقائي", "عربي في النصوص، ولاتيني في الأرقام الكبيرة اللي فوق ٢٤sp", "١٢٣٤٥٦٧٨٩"),
    DigitMode(Digits.AR, "عربي", "أرقام عربية-هندية في كل الشاشات", "١٢٣٤٥٦٧٨٩"),
    DigitMode(Digits.LAT, "لاتيني", "أرقام لاتينية في كل الشاشات", "0123456789"),
)
