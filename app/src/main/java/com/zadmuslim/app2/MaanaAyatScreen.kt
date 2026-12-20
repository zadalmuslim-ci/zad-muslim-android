/* © زاد المسلم · 2026 */
package com.zadmuslim.app2

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import com.zadmuslim.app2.ui.Pad

/**
 * «معنى الآية بالعامية» — **بلا أي صياغة من عندنا**.
 *
 * قرار المالك 2026-12-21: المعنى المعروض هو **نص التفسير الميسر نفسه** كما هو من الحزمة المشحونة
 * (`Tafsir.ayahs("muyassar", …)`)، ونص الآية الأصلي ظاهر فوقه في نفس الصف. ممنوع تأليف، ممنوع تلخيص،
 * وممنوع تسميته «تفسير» — العنوان بيقول «المعنى (نص التفسير الميسر كما هو)» والمصدر مكتوب مع كل آية.
 *
 * لو الحزمة مش على الجهاز: الصف بيقولها بصراحة («مش جاهز على الجهاز — بيتحمّل مع حزمة المحتوى»)
 * وبيفضل يعرض نص الآية. مفيش صف فاضي ومفيش معنى مخترع.
 */
@Composable
fun MaanaAyatScreen() {
    var surah by remember { mutableIntStateOf(1) }
    val s = Data.quran.getOrNull(surah - 1)
    // التفسير بيتقرا مرة واحدة لكل سورة (مش مع كل إعادة رسم).
    val meanings = remember(surah) {
        runCatching { Tafsir.ayahs("muyassar", surah, s?.verses?.size ?: 0) }
            .onFailure { ErrLog.log("MAANA", "muyassar read failed: " + (it.message ?: it.javaClass.simpleName)) }
            .getOrDefault(emptyList())
    }
    Column(Modifier.fillMaxSize().padding(Pad.s12).testTag("maana_root")) {
        Text("معنى الآية — نص التفسير الميسر كما هو", style = MaterialTheme.typography.titleLarge)
        Row(Modifier.fillMaxWidth().padding(vertical = Pad.s6)) {
            ZadTextButton({ if (surah > 1) surah-- }, Modifier.testTag("maana_prev")) { Text("السورة السابقة") }
            Text(
                (s?.let { ar(surah.toString()) + ". " + it.name } ?: "—"),
                Modifier.padding(horizontal = Pad.s8).testTag("maana_surah"),
            )
            ZadTextButton({ if (surah < Data.quran.size) surah++ }, Modifier.testTag("maana_next")) { Text("السورة التالية") }
        }
        if (s == null) {
            Text("السور مش محمّلة.", Modifier.testTag("maana_missing"))
            return@Column
        }
        LazyColumn(Modifier.fillMaxWidth().testTag("maana_list")) {
            itemsIndexed(s.verses) { i, verse ->
                val n = i + 1
                val m = meanings.firstOrNull { it.first == n }?.second
                Text("﴿ " + verse + " ﴾", Modifier.testTag("maana_ayah_$n"))
                Text(
                    if (m.isNullOrBlank()) "المعنى مش جاهز على الجهاز — بيتحمّل مع حزمة المحتوى."
                    else "المعنى (نص التفسير الميسر كما هو): " + m,
                    style = MaterialTheme.typography.bodySmall,
                    modifier = Modifier.testTag("maana_text_$n"),
                )
                if (!m.isNullOrBlank()) {
                    Text(
                        "المصدر: التفسير الميسر · " + ar(surah.toString()) + ":" + ar(n.toString()),
                        style = MaterialTheme.typography.bodySmall,
                        modifier = Modifier.testTag("maana_src_$n"),
                    )
                }
                Text("", Modifier.padding(vertical = Pad.s3))
            }
        }
    }
}
