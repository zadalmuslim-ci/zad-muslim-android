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
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * اسأل التطبيق: موقف واحد بيرجع منه جوابين — آية من المصحف المشحون بتفسيرها، ونصوص من المكتبة
 * المشحونة بمصدرها (اسم الكتاب).
 *
 * المحرك هو [CorpusSearchIndex] — نفس محرك شاشة «بحث شامل» اللي بيقرا الفهرس المشحون
 * `oi_search.idx.gz`. قبل كده كان `KBank` اللي بيقرا `data/search/*.js` من حزمة `gap252`
 * المتقاعدة (`Packs.kt:12`)، فكان بيرجّع صفر نتيجة دايمًا. مفيش نت ومفيش توليد نص:
 * كل حرف بيظهر للمستخدم جاي من الفهرس المشحون في التطبيق، وجنبه اسم اللي جابه.
 */
@Composable
fun AnswerScreen() {
    val d = ZadIdentity.current
    val p = zadPalette(d)
    var q by remember { mutableStateOf("") }
    var generation by remember { mutableIntStateOf(0) }
    var hits by remember { mutableStateOf(listOf<AnswerHit>()) }
    var running by remember { mutableStateOf(false) }

    val ayah = remember(q) { zadAnswerSituation(q) }

    // الفهرس المشحون بيتفتح مرة واحدة، زي شاشة «بحث شامل» بالظبط.
    LaunchedEffect(Unit) {
        val js = Assets.oiIndexOrStart()
        withContext(Dispatchers.IO) { CorpusSearchIndex.ensure(Oi.load(Assets.oi), js) }
    }

    LaunchedEffect(generation) {
        val text = q.trim()
        if (text.length < 2) { hits = emptyList(); running = false; return@LaunchedEffect }
        val my = generation
        hits = emptyList(); running = true
        val r = withContext(Dispatchers.Default) { CorpusSearchIndex.search(text, 12) }
        if (generation != my) return@LaunchedEffect
        hits = r?.hits?.map { AnswerHit(answerLabel(it), it.snippet) } ?: emptyList()
        running = false
    }

    LazyColumn(
        Modifier.fillMaxSize().testTag("answer_screen"),
        contentPadding = PaddingValues(bottom = dockReserve())
    ) {
        item(key = "t") {
            ZadLargeTitle("اسأل التطبيق", d, p, tag = "answer_title", sub = "اكتب موقفك، والجواب من المصحف والكتب اللي جوه التطبيق، بمصدره")
        }
        item(key = "f") {
            OutlinedTextField(
                value = q,
                onValueChange = { q = it; generation++ },
                label = { Text("مثال: الصبر على البلاء") },
                modifier = Modifier.zadFieldGlass().fillMaxWidth()
                    .padding(horizontal = dpx(V2.Space.S3.toFloat()), vertical = dpx(V2.Space.S1.toFloat()))
                    .testTag("answer_field")
            )
        }
        val a = ayah
        if (a != null) {
            item(key = "ayah") {
                Column(
                    Modifier.fillMaxWidth()
                        .padding(horizontal = dpx(V2.Space.S3.toFloat()), vertical = dpx(V2.Space.S1.toFloat()))
                        .background(p.raised, V2.Shape.card())
                        .border(dpx(V2.Shape.HAIRLINE.toFloat()), p.border, V2.Shape.card())
                        .padding(dpx(V2.Space.S3.toFloat()))
                        .testTag("answer_ayah_card")
                ) {
                    V2Type("من القرآن", V2.Role.LABEL, p.primary, tag = "answer_ayah_src")
                    Spacer(Modifier.height(dpx(V2.Space.S1.toFloat())))
                    // نص قرآني: الزوج بقى توكن مسمّى (AYAH_TEXT_SP/AYAH_LINE_SP = ٢٤/٤٠). كان ٢٢/٤٢ رقم مكتوب بالإيد
                    // واتقرّب لدرجات السلّم بقرار المالك 2026-12-12 بعد معاينة قبل/بعد: نفس عدد السطور.
                    Text(a.text, color = p.ink, fontSize = spx(DesignTokens.AYAH_TEXT_SP), lineHeight = spx(DesignTokens.AYAH_LINE_SP), textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth())
                    Spacer(Modifier.height(dpx(V2.Space.S2.toFloat())))
                    V2Type(
                        ar("سورة ${a.surahName} · آية ${a.ayah}"),
                        V2.Role.CAPTION, p.inkMuted,
                        modifier = Modifier.fillMaxWidth(), textAlign = TextAlign.Center,
                    )
                }
            }
        }
        if (q.trim().length >= 2) {
            item(key = "hdr") {
                V2Type(
                    when {
                        running && hits.isEmpty() -> "بيدوّر في المكتبة…"
                        // الفهرس مش جاهز ≠ «مفيش نتايج». قبل كده الاتنين كانوا بيقولوا نفس الكلمة.
                        CorpusSearchIndex.state !is CorpusSearchIndex.State.Ready ->
                            "فهرس البحث لسه بيتجهّز — مش إن مفيش نتيجة"
                        CorpusSearchIndex.lastQueryFault != null ->
                            "البحث مش شغال: " + CorpusSearchIndex.lastQueryFault
                        hits.isEmpty() -> "مفيش نص في المكتبة بكلامك ده"
                        else -> "من المكتبة — ${ar(hits.size)} نص"
                    },
                    V2.Role.BODY, p.inkMuted,
                    modifier = Modifier.fillMaxWidth()
                        .padding(horizontal = dpx(V2.Space.S3.toFloat()), vertical = dpx(V2.Space.S1.toFloat())),
                    tag = "answer_hdr",
                )
            }
        }
        items(hits.size) { i ->
            val h = hits[i]
            Column(
                Modifier.fillMaxWidth()
                    .padding(horizontal = dpx(V2.Space.S3.toFloat()), vertical = dpx(V2.Space.S1.toFloat() / 2f))
                    .background(p.surface, V2.Shape.iconSquare())
                    .border(dpx(V2.Shape.HAIRLINE.toFloat()), p.border, V2.Shape.iconSquare())
                    .padding(horizontal = dpx(V2.Space.S2.toFloat()), vertical = dpx(V2.Space.S1.toFloat()))
                    .testTag("answer_hit_$i")
            ) {
                V2Type(h.label, V2.Role.LABEL, p.primary, tag = "answer_hit_src_$i")
                Spacer(Modifier.height(dpx(V2.Space.S1.toFloat() / 2f)))
                V2Type(h.text, V2.Role.H2, p.inkMuted)
            }
        }
    }
}

/** صف نتيجة واحد على الشاشة: اسم المصدر، ونص الفقرة زي ما الفهرس المشحون رجّعها. */
private data class AnswerHit(val label: String, val text: String)

/** اسم المصدر من الفهرس المشحون — اسم الكتاب، والجزء لو معروف. */
private fun answerLabel(h: zadcore.search.SearchHit): String {
    val b = CorpusSearchIndex.hitBookName(h)
    val base = if (b.isBlank()) "كتاب" else b
    return if (h.volume > 0) base + " · ج" + h.volume else base
}
