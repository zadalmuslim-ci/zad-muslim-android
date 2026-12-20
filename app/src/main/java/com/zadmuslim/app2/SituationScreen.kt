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
 * اسأل بموقفك: المستخدم بيكتب اللي حصل له بكلامه، والتطبيق يرجّع له آية من المصحف المشحون
 * وتفسيرها، بموضعها. مفيش توليد نص ديني ولا نت: المطابقة بكلمات الموقف، والنص من [Data.quran]،
 * والتفسير من [Tafsir].
 *
 * الموقف اللي مفيش له مدخل في [SITUATIONS] بيتحوّل لبحث في نص المصحف نفسه، فمفيش «مفيش نتيجة».
 */
private class Situation(val keys: List<String>, val picks: List<Pair<Int, Int>>)

private val SITUATIONS = listOf(
    Situation(listOf("خوف", "خايف", "خوفا", "رعب", "قلق", "خوفني"), listOf(3 to 173, 9 to 51, 20 to 46)),
    Situation(listOf("حزن", "زعلان", "زعل", "مكتئب", "اكتئاب", "ضايق", "تعبان"), listOf(9 to 40, 94 to 5, 3 to 139)),
    Situation(listOf("فقر", "فلوس", "رزق", "محتاج", "دين", "قرض"), listOf(65 to 3, 11 to 6, 2 to 245)),
    Situation(listOf("مرض", "مريض", "وجع", "شفا", "شفاء", "عملية"), listOf(26 to 80, 21 to 83, 41 to 44)),
    Situation(listOf("ذنب", "غلطت", "توبة", "معصية", "استغفار"), listOf(39 to 53, 25 to 70, 20 to 82)),
    Situation(listOf("صبر", "مستحمل", "بصبر", "صابر"), listOf(2 to 153, 3 to 200, 39 to 10)),
    Situation(listOf("شكر", "شاكر", "نعمة", "الحمد"), listOf(14 to 7, 2 to 152, 16 to 18)),
    Situation(listOf("وحدة", "وحيد", "لوحدي", "غريب"), listOf(2 to 186, 57 to 4, 50 to 16)),
    Situation(listOf("ظلم", "مظلوم", "ظالم", "حقي"), listOf(42 to 41, 4 to 148, 26 to 227)),
    Situation(listOf("موت", "مات", "وفاة", "فقدت", "جنازة"), listOf(2 to 156, 3 to 185, 29 to 57)),
    Situation(listOf("سفر", "مسافر", "سفرا"), listOf(43 to 13, 2 to 286, 4 to 101)),
    Situation(listOf("زواج", "جوز", "عريس", "خطوبة"), listOf(30 to 21, 24 to 32, 25 to 74)),
    Situation(listOf("ولد", "عيال", "أطفال", "ابني", "بنتي"), listOf(25 to 74, 66 to 6, 31 to 13)),
    Situation(listOf("فشل", "فشلت", "خسرت", "مشروع"), listOf(3 to 139, 12 to 87, 65 to 3)),
    Situation(listOf("نوم", "أرق", "سهران", "مش بنام"), listOf(78 to 9, 30 to 23, 2 to 255))
)

internal class SituationAnswer(val surah: Int, val ayah: Int, val surahName: String, val text: String, val why: String)

/** بيختار آية للموقف: أول تطابق بكلمات المدخل، وإلا بحث في نص المصحف بكلام المستخدم. */
internal fun zadAnswerSituation(input: String): SituationAnswer? {
    val q = zadNormAyah(input.trim())
    if (q.length < 2) return null
    val hit = SITUATIONS.firstOrNull { s -> s.keys.any { zadNormAyah(it) in q } }
    if (hit != null) {
        val (s, a) = hit.picks.first()
        val sr = Data.quran.getOrNull(s - 1) ?: return null
        val text = sr.verses.getOrNull(a - 1) ?: return null
        return SituationAnswer(s, a, sr.name, text, "دي الآية اللي بتقابل الموقف ده")
    }
    // مفيش موقف معروف: بحث بكلامه هو في نص المصحف.
    val words = q.split(' ', '\n', '،', '.', '؟', '!').filter { it.length >= 3 }.take(4)
    for (w in words) {
        val r = zadCompleteAyah(w, 1).firstOrNull()
        if (r != null) return SituationAnswer(r.surah, r.ayah, r.surahName, r.text, "لقيتها بكلمة «$w» من كلامك")
    }
    return null
}

@Composable
fun SituationScreen() {
    val d = ZadIdentity.current
    val p = zadPalette(d)
    var q by remember { mutableStateOf("") }
    val answer = remember(q) { zadAnswerSituation(q) }
    var tafsir by remember(q) { mutableStateOf<String?>(null) }
    LaunchedEffect(q) {
        tafsir = null
        val a = answer ?: return@LaunchedEffect
        tafsir = withContext(Dispatchers.IO) {
            Tafsir.text("sadi_qenc", a.surah, a.ayah) ?: Tafsir.text("muyassar", a.surah, a.ayah)
        }
    }

    LazyColumn(
        Modifier.fillMaxSize().testTag("situation_screen"),
        contentPadding = PaddingValues(bottom = dockReserve())
    ) {
        item(key = "t") {
            ZadLargeTitle("اسأل بموقفك", d, p, tag = "situation_title", sub = "اكتب اللي حصل لك بكلامك، والتطبيق يرجّع لك آية وتفسيرها")
        }
        item(key = "f") {
            OutlinedTextField(
                value = q,
                onValueChange = { q = it },
                label = { Text("مثال: أنا خايف من الفشل") },
                modifier = Modifier
                    .zadFieldGlass()
                    .fillMaxWidth()
                    .padding(horizontal = dpx(V2.Space.S3.toFloat()), vertical = dpx(V2.Space.S1.toFloat()))
                    .testTag("situation_field")
            )
        }
        val a = answer
        if (a != null) {
            item(key = "card") {
                Column(
                    Modifier
                        .fillMaxWidth()
                        .padding(horizontal = dpx(V2.Space.S3.toFloat()), vertical = dpx(V2.Space.S2.toFloat()))
                        .background(p.raised, V2.Shape.card())
                        .border(dpx(V2.Shape.HAIRLINE.toFloat()), p.border, V2.Shape.card())
                        .padding(horizontal = dpx(V2.Space.S3.toFloat()), vertical = dpx(V2.Space.S4.toFloat()))
                        .testTag("situation_card")
                ) {
                    // نص قرآني: توكنات مسمّاة (٢٤/٤٢). كان ٢٣/٤٤ مكتوب بالإيد واتقرّب بقرار المالك 2026-12-12.
                    Text(a.text, color = p.ink, fontSize = spx(DesignTokens.SIT_TEXT_SP), lineHeight = spx(DesignTokens.SIT_LINE_SP), textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth())
                    Spacer(Modifier.height(dpx(V2.Space.S2.toFloat())))
                    V2Type(
                        ar("سورة ${a.surahName} · آية ${a.ayah}"),
                        V2.Role.LABEL, p.primary,
                        modifier = Modifier.fillMaxWidth(), textAlign = TextAlign.Center,
                        tag = "situation_src",
                    )
                    Spacer(Modifier.height(dpx(V2.Space.S1.toFloat() / 2f)))
                    V2Type(
                        a.why, V2.Role.CAPTION, p.inkMuted,
                        modifier = Modifier.fillMaxWidth(), textAlign = TextAlign.Center,
                    )
                }
            }
            item(key = "tafsir") {
                Column(Modifier.fillMaxWidth().padding(horizontal = dpx(V2.Space.S3.toFloat()))) {
                    V2Type("التفسير", V2.Role.LABEL, p.primary, tag = "situation_tafsir_title")
                    Spacer(Modifier.height(dpx(V2.Space.S1.toFloat() / 2f)))
                    val t = tafsir
                    V2Type(
                        when {
                            t != null -> t
                            else -> "…"
                        },
                        V2.Role.BODY, p.inkMuted,
                    )
                }
            }
        } else if (q.trim().length >= 2) {
            item(key = "none") {
                V2Type(
                    "مفيش آية بكلامك ده. جرّب كلمة واحدة: خوف، حزن، رزق، صبر.",
                    V2.Role.BODY, p.inkMuted,
                    modifier = Modifier.fillMaxWidth()
                        .padding(horizontal = dpx(V2.Space.S3.toFloat()), vertical = dpx(V2.Space.S2.toFloat())),
                    tag = "situation_none",
                )
            }
        }
    }
}
