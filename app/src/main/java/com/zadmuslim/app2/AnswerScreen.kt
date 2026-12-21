/* © زاد المسلم · 2026 */
package com.zadmuslim.app2

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.TextButton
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
    var answer by remember { mutableStateOf<AnswerEngine.Answer?>(null) }
    var running by remember { mutableStateOf(false) }
    var full by remember { mutableStateOf(false) }

    val ayah = remember(q) { zadAnswerSituation(q) }

    LaunchedEffect(generation) {
        val text = q.trim()
        if (text.length < 2) { answer = null; running = false; return@LaunchedEffect }
        val my = generation
        answer = null; running = true; full = false
        // ٢١ ديسمبر ٢٠٢٦: الشاشة بتمشي على [Answers.ask] — محرك الجواب الوحيد. قبل كده كانت
        // بتنادي `CorpusSearchIndex.search` وترسم قايمة نتايج وتسميها «اسأل التطبيق».
        val a = withContext(Dispatchers.Default) {
            try { Answers.ask(text) } catch (e: Throwable) { null }
        }
        if (generation != my) return@LaunchedEffect
        answer = a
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
        val a0 = ayah
        if (a0 != null) {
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
                    Text(a0.text, color = p.ink, fontSize = spx(DesignTokens.AYAH_TEXT_SP), lineHeight = spx(DesignTokens.AYAH_LINE_SP), textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth())
                    Spacer(Modifier.height(dpx(V2.Space.S2.toFloat())))
                    V2Type(
                        ar("سورة ${a0.surahName} · آية ${a0.ayah}"),
                        V2.Role.CAPTION, p.inkMuted,
                        modifier = Modifier.fillMaxWidth(), textAlign = TextAlign.Center,
                    )
                }
            }
        }
        val ans = answer
        if (q.trim().length >= 2) {
            item(key = "hdr") {
                V2Type(
                    when {
                        running -> "بيدوّر في الكتب…"
                        ans == null -> "مش قادر يفتح المكتبة دلوقتي"
                        ans.status == AnswerEngine.Status.ANSWER -> "الجواب"
                        else -> "مفيش نص بيجاوب على السؤال ده"
                    },
                    V2.Role.BODY, p.inkMuted,
                    modifier = Modifier.fillMaxWidth()
                        .padding(horizontal = dpx(V2.Space.S3.toFloat()), vertical = dpx(V2.Space.S1.toFloat())),
                    tag = "answer_hdr",
                )
            }
        }
        if (ans != null && ans.status == AnswerEngine.Status.ANSWER) {
            item(key = "ans") {
                Column(
                    Modifier.fillMaxWidth()
                        .padding(horizontal = dpx(V2.Space.S3.toFloat()), vertical = dpx(V2.Space.S1.toFloat()))
                        .background(p.raised, V2.Shape.card())
                        .border(dpx(V2.Shape.HAIRLINE.toFloat()), p.border, V2.Shape.card())
                        .padding(dpx(V2.Space.S3.toFloat()))
                        .testTag("answer_passage")
                ) {
                    // نص الجواب بحروفه من المستند المشحون — مفيش جملة من عندنا.
                    Text(if (full) ans.fullText else ans.passage, color = p.ink, fontSize = spx(DesignTokens.SIT_TEXT_SP), lineHeight = spx(DesignTokens.SIT_LINE_SP))
                    Spacer(Modifier.height(dpx(V2.Space.S2.toFloat())))
                    V2Type(ans.sourceLine, V2.Role.CAPTION, p.inkMuted, tag = "answer_source")
                    if (ans.truncated || full) {
                        Spacer(Modifier.height(dpx(V2.Space.S1.toFloat())))
                        // 2026-12-21 (A1): حد لمس ٤٤dp — كان TextButton خام بهوامش Material (٤٠dp)،
                        // والزرار ده بيتلمس بالإيد على موبايل. نفس حد ZadTextButton.
                        TextButton(onClick = { full = !full },
                            modifier = Modifier.heightIn(min = dpx(DesignTokens.TOUCH_TARGET_DP.toFloat())).testTag("answer_full")) {
                            Text(if (full) "اقصر" else "النص كامل", color = p.primary)
                        }
                    }
                }
            }
        }
        if (ans != null && ans.status != AnswerEngine.Status.ANSWER) {
            item(key = "near") {
                V2Type("أقرب ٣ مواضع — مش جواب", V2.Role.CAPTION, p.inkMuted,
                    modifier = Modifier.fillMaxWidth().padding(horizontal = dpx(V2.Space.S3.toFloat()), vertical = dpx(V2.Space.S1.toFloat())),
                    tag = "answer_nearest_hdr")
            }
            items(ans.nearest.size) { i ->
                val r = ans.nearest[i]
                Column(
                    Modifier.fillMaxWidth()
                        .padding(horizontal = dpx(V2.Space.S3.toFloat()), vertical = dpx(V2.Space.S1.toFloat() / 2f))
                        .background(p.surface, V2.Shape.iconSquare())
                        .border(dpx(V2.Shape.HAIRLINE.toFloat()), p.border, V2.Shape.iconSquare())
                        .padding(horizontal = dpx(V2.Space.S2.toFloat()), vertical = dpx(V2.Space.S1.toFloat()))
                        .testTag("answer_nearest_$i")
                ) {
                    V2Type(r.bookName.ifBlank { r.bookKey }, V2.Role.LABEL, p.primary)
                    Spacer(Modifier.height(dpx(V2.Space.S1.toFloat() / 2f)))
                    V2Type(r.title, V2.Role.BODY, p.inkMuted)
                }
            }
        }
    }
}
