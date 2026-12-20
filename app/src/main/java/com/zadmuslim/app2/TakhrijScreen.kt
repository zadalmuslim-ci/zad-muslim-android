/* جميع الحقوق محفوظة — دار حمزة للنشر والتوزيع */
/* © زاد المسلم · 2026 */
package com.zadmuslim.app2

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material3.OutlinedTextField
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import com.zadmuslim.app2.ui.Pad
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * تخريج الحديث: المستخدم بيكتب حديثًا أو جزءًا منه، والشاشة تقول له في أي كتب وأبواب ورد وبرقمه في كل كتاب.
 *
 * كل الأرقام اللي بتظهر جاية من ملفات الكتب نفسها. لو المطابقة مش عالية، الشاشة بتقول «مفيش تطابق مضبوط»
 * ومش بتعرض أقرب حاجة شبهه — التخمين في حديث النبي أخطر من إننا نقول مش عارفين.
 */
@Composable
fun TakhrijScreen() {
    val d = ZadIdentity.current
    val p = zadPalette(d)
    var q by remember { mutableStateOf("") }
    var run by remember { mutableStateOf<TakhrijIndex.Run?>(null) }
    var busy by remember { mutableStateOf(false) }
    var generation by remember { mutableIntStateOf(0) }
    var stage by remember { mutableStateOf("") }

    LaunchedEffect(generation) {
        val my = generation
        val query = q
        if (query.trim().length < 4) { run = null; busy = false; stage = ""; return@LaunchedEffect }
        busy = true
        run = null
        stage = "جاري تحميل الكتب"
        val r = withContext(Dispatchers.Default) {
            TakhrijIndex.search(query, isCancelled = { my != generation }, onProgress = { _, label -> stage = label })
        }
        if (my == generation) { run = r; busy = false; stage = "" }
    }

    val r = run
    LazyColumn(
        Modifier.fillMaxSize().testTag("takhrij_screen"),
        contentPadding = PaddingValues(bottom = dockReserve()),
    ) {
        item(key = "t") {
            ZadLargeTitle(
                "تخريج الحديث", d, p, tag = "takhrij_title",
                sub = "اكتب حديثًا أو جزءًا منه: يطلع لك في أي كتب وأبواب ورد، ورقمه في كل كتاب",
            )
        }
        item(key = "f") {
            OutlinedTextField(
                textStyle = AppFont.fieldTextStyle(),
                value = q,
                onValueChange = { q = it; generation++ },
                singleLine = false,
                label = { Text("مثال: إنما الأعمال بالنيات") },
                modifier = Modifier.zadFieldGlass().fillMaxWidth().padding(Pad.s12).testTag("takhrij_field"),
            )
        }
        item(key = "s") {
            val line = when {
                busy -> stage.ifEmpty { "جاري البحث" } + "…"
                r == null -> "المطابقة عالية فقط: مفيش تخمين، ومفيش رقم حديث مش من الكتاب."
                r.reliable -> "لقيت " + ar(r.hits.size) + " موضع في " + ar(r.bookCount) + " كتاب من " +
                    ar(r.scanned) + " حديث في " + ar((r.millis / 1000).toInt()) + " ثانية"
                else -> r.reason
            }
            Text(
                line, color = p.inkMuted, fontSize = Type.caption,
                modifier = Modifier.fillMaxWidth().padding(horizontal = Pad.s12).testTag("takhrij_state"),
            )
        }
        if (r != null && r.booksMissing > 0) {
            item(key = "m") {
                Text(
                    "حزمة المحتوى فيها " + ar(r.booksMissing) + " كتاب مش بيتقرأ دلوقتي — استورد حزمة المحتوى وارجع",
                    color = p.inkMuted, fontSize = Type.caption,
                    modifier = Modifier.fillMaxWidth().padding(horizontal = Pad.s12, vertical = Pad.s4)
                        .testTag("takhrij_missing"),
                )
            }
        }
        if (r != null && r.reliable) {
            items(r.hits.size, key = { "h$it" }) { i ->
                val h = r.hits[i]
                Column(
                    Modifier.fillMaxWidth().padding(horizontal = Pad.s12, vertical = Pad.s6)
                        .testTag("takhrij_hit_$i"),
                ) {
                    Text(
                        h.book + " · " + h.kit + " · " + h.bab,
                        color = p.primary, fontSize = Type.caption,
                        modifier = Modifier.testTag("takhrij_hit_src_$i"),
                    )
                    Text(
                        "حديث رقم " + ar(h.num),
                        color = p.ink, fontSize = Type.label,
                        modifier = Modifier.testTag("takhrij_hit_num_$i"),
                    )
                    Text(
                        h.snippet, color = p.inkMuted, fontSize = Type.caption,
                        modifier = Modifier.testTag("takhrij_hit_text_$i"),
                    )
                    // 2026-12-11 (قرار المالك): ملف أحكام الترمذي المشحون كان مصدره غير موثّق ومحتواه عمل
                    // محققين معاصرين مش داخل رخصة CC BY 4.0 — اتشال هو وقارئه. السطر بيفضل بيقول الحقيقة
                    // بدل ما يسكت: «غير متوفرة». الدين مسجّل في tools/CONTENT_BACKLOG.tsv.
                    if (h.book.contains("الترمذي")) {
                        Text(
                            "درجة الترمذي: غير متوفرة",
                            color = p.inkMuted,
                            fontSize = Type.caption,
                            modifier = Modifier.testTag("takhrij_hit_grade_$i"),
                        )
                    }
                }
            }
        }
        if (r != null && !r.reliable && r.reason.isNotEmpty()) {
            item(key = "none") {
                Text(
                    "مفيش تطابق مضبوط. جرّب جزء أطول من نص الحديث، أو اكتبه من غير تشكيل.",
                    color = p.inkMuted, fontSize = Type.caption,
                    modifier = Modifier.fillMaxWidth().padding(horizontal = Pad.s12, vertical = Pad.s6)
                        .testTag("takhrij_none"),
                )
            }
        }
    }
}
