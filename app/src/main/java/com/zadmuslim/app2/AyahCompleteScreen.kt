/* © زاد المسلم · 2026 */
package com.zadmuslim.app2

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material3.OutlinedTextField
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/**
 * كمّل الآية: المستخدم فاكر أولها بس. بيكتب اللي فاكره، والتطبيق يطلّع الآية كاملة بموضعها.
 *
 * البحث محلي بالكامل فوق [Data.quran] المشحون — مفيش فهرس جديد ولا بايت جديد. التطبيع بيشيل التشكيل
 * ويوحّد الألف والياء والتاء المربوطة، لأن اللي بيكتب من الذاكرة بيكتب بلا تشكيل وبإملاء مختلف.
 */
/**
 * تطبيع نص البحث — دالة واحدة للتطبيق كله: [zadcore.SearchNorm].
 *
 * 2026-12-13: كان هنا نسخة محلية بتشيل ٠٦٤B–٠٦٥٢ و٠٦٧٠ و٠٦٤٠ بس. الفاضل جوّه الكلمة: السكون
 * U+06E1 (٣٧٬١٤٨ موضع في ٥٩٨١ آية)، المدّة U+0653 (٥٬٦٥٢)، وU+08F0–08F2 (٦٬٦٤٣) — فالكلمة عمرها
 * ما بتتطابق مع استعلام مكتوب عادي: ٧٬٨٧٠ من ١٤٬٦٣٧ كلمة قرآنية (٥٣٫٨٪) مش بتتلاقى، ومثال الشاشة
 * المكتوب في Screens.kt:268 («قل هو الله») كان بيرجّع صفر آية. النسخة اتشالت.
 */
internal fun zadNormAyah(s: String): String = zadcore.SearchNorm.norm(s)

internal class AyahHit(val surah: Int, val ayah: Int, val surahName: String, val text: String)

/** بحث بالجزء اللي فاكره. بيطلع كل آية فيها النص ده، بحد أقصى [limit]. */
internal fun zadCompleteAyah(query: String, limit: Int = 40): List<AyahHit> {
    val q = zadNormAyah(query.trim())
    if (q.length < 2) return emptyList()
    val out = ArrayList<AyahHit>()
    for (si in Data.quran.indices) {
        val sr = Data.quran[si]
        for (vi in sr.verses.indices) {
            val v = sr.verses[vi]
            if (zadcore.SearchNorm.hit(v, q)) {
                out.add(AyahHit(si + 1, vi + 1, sr.name, v))
                if (out.size >= limit) return out
            }
        }
    }
    return out
}

@Composable
fun AyahCompleteScreen() {
    val d = ZadIdentity.current
    val p = zadPalette(d)
    var q by remember { mutableStateOf("") }
    val hits = remember(q) { zadCompleteAyah(q) }

    LazyColumn(
        Modifier.fillMaxSize().testTag("complete_screen"),
        contentPadding = PaddingValues(bottom = dockReserve())
    ) {
        item(key = "t") {
            ZadLargeTitle("كمّل الآية", d, p, tag = "complete_title", sub = "اكتب اللي فاكره من أولها، وهيطلع لك كاملة")
        }
        item(key = "f") {
            OutlinedTextField(
                value = q,
                onValueChange = { q = it },
                singleLine = true,
                label = { Text("مثال: قل هو الله") },
                modifier = Modifier
                    .zadFieldGlass()
                    .fillMaxWidth()
                    .padding(horizontal = dpx(V2.Space.S3.toFloat()), vertical = dpx(V2.Space.S1.toFloat()))
                    .testTag("complete_field")
            )
        }
        if (q.trim().length >= 2) {
            item(key = "c") {
                V2Type(
                    if (hits.isEmpty()) "مفيش آية فيها النص ده" else "لقيت ${hits.size} آية",
                    V2.Role.BODY, p.inkMuted,
                    modifier = Modifier.fillMaxWidth()
                        .padding(horizontal = dpx(V2.Space.S3.toFloat()), vertical = dpx(V2.Space.S1.toFloat())),
                    tag = "complete_count",
                )
            }
        }
        items(hits.size) { i ->
            val h = hits[i]
            Column(
                Modifier
                    .fillMaxWidth()
                    .padding(horizontal = dpx(V2.Space.S3.toFloat()), vertical = dpx(V2.Space.S1.toFloat() / 2f))
                    .background(p.raised, V2.Shape.card())
                    .border(dpx(V2.Shape.HAIRLINE.toFloat()), p.border, V2.Shape.card())
                    .padding(horizontal = dpx(V2.Space.S2.toFloat()), vertical = dpx(V2.Space.S2.toFloat()))
                    .testTag("complete_hit_$i")
            ) {
                V2Type(ar("سورة ${h.surahName} · آية ${h.ayah}"), V2.Role.LABEL, p.primary, tag = "complete_src_$i")
                Spacer(Modifier.height(dpx(V2.Space.S1.toFloat() / 2f)))
                // نص قرآني: توكنات مسمّاة (١٦/٣٢). كان ١٧/٣٢ مكتوب بالإيد واتقرّب بقرار الوكيل 2026-12-12.
                Text(h.text, color = p.ink, fontSize = spx(DesignTokens.AYAH_SMALL_TEXT_SP), lineHeight = spx(DesignTokens.AYAH_SMALL_LINE_SP))
            }
        }
    }
}
