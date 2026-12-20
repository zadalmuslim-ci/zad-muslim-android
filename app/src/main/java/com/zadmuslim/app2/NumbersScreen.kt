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
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import zadcore.NumberIndex
import com.zadmuslim.app2.ui.Pad

/**
 * «خزانة الأرقام» — كل لفظ عددي في المصحف: قيمته، كام مرة، والألفاظ اللي جت بيها، وكل موضع بنصه.
 *
 * القراءة مرة واحدة على خيط خلفي. البحث بالرقم (٧ أو ٧٠) أو باللفظ (سبع · سبعون).
 * الشاشة بتقول صريح: ده عدّ ألفاظ في النص، مش تفسير ومش حكم.
 */
@Composable
fun NumbersVaultScreen() {
    val d = ZadIdentity.current
    val p = v2Palette(d)
    var hits by remember { mutableStateOf<List<NumberIndex.Hit>>(emptyList()) }
    var rows by remember { mutableStateOf<List<NumberIndex.Row>>(emptyList()) }
    var ready by remember { mutableStateOf(false) }
    var q by remember { mutableStateOf("") }
    // 2026-12-14: حفظ موضع القراءة من هنا كان بيتبلع — سطر واحد بيقول للمستخدم إن الموضع ما اتحفظش.
    var saveNote by remember { mutableStateOf<String?>(null) }

    LaunchedEffect(Unit) {
        val h = withContext(Dispatchers.Default) { NumberIndex.scan(Data.quran) }
        hits = h
        rows = NumberIndex.histogram(h)
        ready = true
    }
    val shown = remember(q, hits) { if (q.isBlank()) emptyList() else NumberIndex.search(hits, q) }

    LazyColumn(
        Modifier.fillMaxSize().testTag("numbers_screen"),
        contentPadding = PaddingValues(bottom = dockReserve()),
    ) {
        item(key = "t") {
            ZadLargeTitle(
                "خزانة الأرقام", d, p, tag = "numbers_title",
                sub = "كل لفظ عددي في المصحف المشحون بموضعه وقيمته. عدّ ألفاظ في النص، مش تفسير ومش حكم.",
            )
        }
        item(key = "s") {
            val line = when {
                !ready -> "بيفحص المصحف — ٦٠٤ صفحة…"
                hits.isEmpty() -> "مفيش ألفاظ عددية مقروءة"
                q.isBlank() -> ar(hits.size) + " موضع · " + ar(rows.size) + " قيمة · اضغط قيمة تشوف مواضعها"
                shown.isEmpty() -> "مفيش موضع للرقم أو اللفظ ده"
                else -> ar(shown.size) + " موضع"
            }
            Text(
                line, color = p.inkMuted, fontSize = spx(ScreenTokens.TEXT_13_SP),
                modifier = Modifier.fillMaxWidth().padding(horizontal = dpx(ScreenTokens.PAD_20_DP), vertical = Pad.s6).testTag("numbers_status"),
            )
        }
        item(key = "save_note") {
            saveNote?.let {
                Text(it, color = p.inkMuted, fontSize = spx(ScreenTokens.TEXT_12_SP),
                    modifier = Modifier.fillMaxWidth().padding(horizontal = dpx(ScreenTokens.PAD_20_DP)).testTag("numbers_save_note"))
            }
        }
        item(key = "f") {
            OutlinedTextField(
                value = q,
                onValueChange = { q = it },
                singleLine = true,
                label = { Text("رقم (٧) أو لفظ (سبع · سبعون)") },
                modifier = Modifier.zadFieldGlass().fillMaxWidth().padding(horizontal = dpx(ScreenTokens.PAD_18_DP), vertical = Pad.s8).testTag("numbers_field"),
            )
        }
        if (q.isBlank()) {
            items(rows.size) { i ->
                val r = rows[i]
                Column(
                    Modifier.fillMaxWidth().padding(horizontal = Pad.s16, vertical = Pad.s6).testTag("numbers_row_$i")
                        .testTag("numbersVault_a").zadClickable { q = r.value.toString() }
                        .padding(horizontal = dpx(ScreenTokens.PAD_14_DP), vertical = dpx(ScreenTokens.PAD_10_DP)),
                ) {
                    Text(ar(r.value) + " · " + ar(r.count) + " مرة", color = p.primary, fontSize = spx(ScreenTokens.TEXT_SMALL_SP),
                        modifier = Modifier.testTag("numbers_row_value_$i"))
                    Text(r.words.joinToString(" · "), color = p.inkMuted, fontSize = spx(ScreenTokens.TEXT_12_SP),
                        modifier = Modifier.testTag("numbers_row_words_$i"))
                }
            }
        } else {
            items(shown.size) { i ->
                val h = shown[i]
                Column(
                    Modifier.fillMaxWidth().padding(horizontal = Pad.s16, vertical = Pad.s6).testTag("numbers_hit_$i")
                        .testTag("numbersVault_b").zadClickable {
                            saveNote = Store.setResume(h.surah, h.ayah)
                            Nav.go("surah", h.surah)
                        }
                        .padding(horizontal = dpx(ScreenTokens.PAD_14_DP), vertical = dpx(ScreenTokens.PAD_10_DP)),
                ) {
                    Text(ar("سورة " + h.surahName + " · آية " + h.ayah) + " · " + h.word + " = " + ar(h.value),
                        color = p.primary, fontSize = spx(ScreenTokens.TEXT_12_SP), modifier = Modifier.testTag("numbers_hit_src_$i"))
                    Text(h.text, color = p.ink, fontSize = spx(ScreenTokens.TEXT_SMALL_SP), lineHeight = spx(ScreenTokens.LINE_28_SP), maxLines = 3)
                }
            }
        }
    }
}
