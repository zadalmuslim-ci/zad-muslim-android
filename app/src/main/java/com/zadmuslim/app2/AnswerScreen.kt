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
import zadcore.AnswerEngine

/**
 * اسأل التطبيق: موقف واحد بيرجع منه جوابين — آية من المصحف المشحون بتفسيرها، ونصوص من المكتبة
 * المشحونة بمصدرها (اسم الكتاب).
 *
 * المحرك هو [KBank] اللي بيدوّر في كل المجموعات المشحونة، مش فهرس جديد. مفيش نت ومفيش توليد نص:
 * كل حرف بيظهر للمستخدم جاي من حزمة في التطبيق، وجنبه اسم اللي جابه.
 */
@Composable
fun AnswerScreen() {
    val d = ZadIdentity.current
    val p = zadPalette(d)
    var q by remember { mutableStateOf("") }
    var generation by remember { mutableIntStateOf(0) }
    var hits by remember { mutableStateOf(listOf<KBank.Hit>()) }
    var running by remember { mutableStateOf(false) }
    var note by remember { mutableStateOf<String?>(null) }
    var ans by remember { mutableStateOf<AnswerEngine.Answer?>(null) }

    val ayah = remember(q) { zadAnswerSituation(q) }

    LaunchedEffect(generation) {
        val text = q.trim()
        if (text.length < 2) { hits = emptyList(); note = null; running = false; return@LaunchedEffect }
        val my = generation
        hits = emptyList(); note = null; running = true
        // 2026-12-14: كان `KBank.searchStream("الكل", …)`، ومصدره `data/search/manifest.js` — وده مش في أي
        // باك مشحون (موجود بس في `gap252` المتقاعد، `LIMITS.md:126`)، فالقايمة كانت بتفضل فاضية على الجهاز
        // كمان. الفهرس المشحون فعلًا هو `CorpusSearchIndex` (ببصمة في Integrity)، وبيعطي نفس اللي الكارت
        // بيرسمه: مقتطف + اسم الكتاب + موضع. صفر بايت زيادة.
        // 2026-12-21: الشاشة بقت بتنادي `zadcore.AnswerEngine` نفسه اللي `gate_answer_guard.py` بيختبره.
        // قبل كده كانت بتعرض «أقرب نص» من غير شرط الجواب، فالأسئلة اللي مش في المكتبة كانت بتاخد
        // ترجمة أو حديث في الإسناد كأنه جواب — والبوابة كانت خضرا لأنها بتختبر محرك الشاشة مش بتستدعيه.
        val r = withContext(Dispatchers.Default) {
            try {
                AnswerEngine.ask(
                    index = CorpusSearchIndex.searchIndex(),
                    query = text,
                    resolve = { k, o -> ZsiBooks.doc(k, o) },
                    catOf = { k -> CorpusSearchIndex.catOf(k) },
                )
            } catch (e: Throwable) { null }
        }
        if (generation != my) return@LaunchedEffect
        ans = r
        if (r == null) {
            note = "فهرس المكتبة مش متاح دلوقتي"
        } else when (r.status) {
            AnswerEngine.Status.NO_INDEX ->
                note = "فهرس المكتبة مش متاح دلوقتي"
            AnswerEngine.Status.ANSWER -> { note = null; hits = emptyList() }
            else -> {
                note = "مفيش نص في المكتبة بكلامك ده"
                hits = r.nearest.map { ref ->
                    KBank.Hit(
                        "lib",
                        ref.bookName,
                        ref.bookKey,
                        ZsiBooks.volume(ref.bookKey),
                        ref.ordinal,
                        ref.title,
                    )
                }
            }
        }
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
        val a2 = ans
        if (a2 != null && a2.status == AnswerEngine.Status.ANSWER) {
            item(key = "answer") {
                Column(
                    Modifier.fillMaxWidth()
                        .padding(horizontal = dpx(V2.Space.S3.toFloat()), vertical = dpx(V2.Space.S1.toFloat()))
                        .background(p.raised, V2.Shape.card())
                        .border(dpx(V2.Shape.HAIRLINE.toFloat()), p.border, V2.Shape.card())
                        .padding(dpx(V2.Space.S3.toFloat()))
                        .testTag("answer_engine_card")
                ) {
                    V2Type(a2.sourceLine, V2.Role.LABEL, p.primary, tag = "answer_engine_src")
                    Spacer(Modifier.height(dpx(V2.Space.S1.toFloat())))
                    // نص الجواب بحروفه من القسم المشحون — مفيش توليد ومفيش صياغة من عند التطبيق.
                    Text(a2.passage, color = p.ink, fontSize = spx(ZadIdentity.textSp(ZadIdentity.Role.BODY)), lineHeight = spx(ScreenTokens.SEARCH_BODY_LINE_SP))
                    if (a2.truncated) {
                        Spacer(Modifier.height(dpx(V2.Space.S1.toFloat())))
                        V2Type("الجواب مقطع — النص كامل في «${a2.title}»", V2.Role.CAPTION, p.inkMuted)
                    }
                }
            }
        }
        if (q.trim().length >= 2) {
            item(key = "hdr") {
                V2Type(
                    when {
                        note != null -> note!!
                        running && hits.isEmpty() -> "بيدوّر في المكتبة…"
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
