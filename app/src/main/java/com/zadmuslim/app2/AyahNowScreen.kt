/* © زاد المسلم · 2026 */
package com.zadmuslim.app2

import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * آية اللحظة: المستخدم بيقول حالته بكلمة واحدة، والتطبيق بيجيب آية واحدة بس — مش مكتبة.
 * نص الآية من البيانات المشحونة (Data.quran)، والتفسير من تفسير السعدي أو الميسر المشحونين.
 * مفيش نص ديني مكتوب بإيد هنا: الاختيار الوحيد اللي مكتوب هو سبب اختيار الآية للحالة.
 */
private data class Mood(val label: String, val surah: Int, val ayah: Int, val why: String)

private val MOODS = listOf(
    Mood("خايف", 3, 173, "لما الخوف يزنقك، الآية بترجّعك لحسبي الله ونعم الوكيل."),
    Mood("زعلان", 9, 40, "الحزن مش عيب، والآية بتفكّرك إن ربنا معاك."),
    Mood("مهموم", 94, 5, "الهم بيجي قبل اليسر مش بعده."),
    Mood("تايه", 1, 6, "لما متعرفش الطريق، أول حاجة تطلبها الهداية."),
    Mood("محتاج", 65, 3, "الرزق والكفاية مربوطين بالتوكل."),
    Mood("شاكر", 14, 7, "الشكر مش كلام، الشكر وعد من ربنا بالزيادة.")
)

@Composable
fun AyahNowScreen() {
    val d = ZadIdentity.current
    val p = zadPalette(d)
    var mood by remember { mutableStateOf(MOODS[0]) }
    var share by remember { mutableStateOf(false) }

    val surah = Data.quran.getOrNull(mood.surah - 1)
    val ayahText = surah?.verses?.getOrNull(mood.ayah - 1).orEmpty()
    // التفسير بيتقرا من حزمة مشحونة (٧ ميجا) — لو اتحمّل جوه التركيب الشاشة بتتعلّق أول فريم.
    // فبيتحمّل في LaunchedEffect على IO، والشاشة بتظهر فورًا وبعدها التفسير بيوصل.
    var tafsir by remember(mood) { mutableStateOf<String?>(null) }
    LaunchedEffect(mood) {
        tafsir = withContext(Dispatchers.IO) {
            Tafsir.text("sadi_qenc", mood.surah, mood.ayah) ?: Tafsir.text("muyassar", mood.surah, mood.ayah)
        }
    }

    Column(
        Modifier
            .fillMaxSize()
            .background(Brush.verticalGradient(listOf(p.page, p.surface)))
            .padding(horizontal = dpx(V2.Space.S3.toFloat()), vertical = dpx(V2.Space.S4.toFloat()))
            .testTag("ayah_now")
    ) {
        V2Type("قول حالك بكلمة، وهيوصلك آية واحدة بس.", V2.Role.BODY, p.inkMuted)
        Spacer(Modifier.height(dpx(V2.Space.S3.toFloat())))

        // صفّين تلاتة-تلاتة: الصف الواحد بسحب أفقي كان بيقطع «شاكر» عند حرف الشاشة.
        MOODS.chunked(3).forEach { row ->
            Row(
                Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(dpx(V2.Space.S1.toFloat())),
            ) {
                for (m in row) {
                    val on = m.label == mood.label
                    Box(
                        Modifier
                            .weight(1f)
                            .background(if (on) p.primary else p.raised, V2.Shape.card())
                            .border(dpx(V2.Shape.HAIRLINE.toFloat()), p.border, V2.Shape.card())
                            .clickable { mood = m }
                            // حد اللمس من التوكن بعد الـclickable (G87/L1): مساحة اللمس مش الشكل.
                            .heightIn(min = dpx(DesignTokens.TOUCH_TARGET_DP.toFloat()))
                            .padding(vertical = dpx(V2.Space.S2.toFloat()))
                            .testTag("mood_" + m.label),
                        contentAlignment = Alignment.Center
                    ) {
                        V2Type(m.label, V2.Role.H2, if (on) p.onPrimary else p.ink)
                    }
                }
            }
            Spacer(Modifier.height(dpx(V2.Space.S1.toFloat())))
        }

        Spacer(Modifier.height(dpx(V2.Space.S4.toFloat())))

        Column(
            Modifier
                .fillMaxWidth()
                .background(p.raised, V2.Shape.card())
                .border(dpx(V2.Shape.HAIRLINE.toFloat()), p.border, V2.Shape.card())
                .padding(horizontal = dpx(V2.Space.S4.toFloat()), vertical = dpx(V2.Space.S4.toFloat()))
                .testTag("ayah_card")
        ) {
            // نص قرآني: ٢٧/٥٢ مقاس مالك، ما اتغيّرش.
            Text(
                ayahText,
                color = p.ink,
                fontSize = 27.sp,
                lineHeight = 52.sp,
                textAlign = TextAlign.Center,
                modifier = Modifier.fillMaxWidth()
            )
            Spacer(Modifier.height(dpx(V2.Space.S2.toFloat())))
            V2Type(
                "سورة " + (surah?.name ?: "") + " · آية " + mood.ayah,
                V2.Role.LABEL, p.primary,
                modifier = Modifier.fillMaxWidth(), textAlign = TextAlign.Center,
            )
            Spacer(Modifier.height(dpx(V2.Space.S3.toFloat())))
            val tf = tafsir
            if (!tf.isNullOrBlank()) {
                V2Type(tf.take(260), V2.Role.BODY, p.inkMuted)
            }
        }

        Spacer(Modifier.height(dpx(V2.Space.S3.toFloat())))
        V2Type(mood.why, V2.Role.BODY, p.ink)
        Spacer(Modifier.height(dpx(V2.Space.S2.toFloat())))
        V2Type(
            "آية واحدة كل مرة — مفيش قايمة تلخبطك.",
            V2.Role.CAPTION, p.inkMuted,
            modifier = Modifier.fillMaxWidth(),
        )
        Spacer(Modifier.height(dpx(V2.Space.S3.toFloat())))
        // مشاركة الآية كصورة: نفس الآية اللي قدامه، بالخط والزخرفة بتاعة المصحف.
        ZadTextButton(
            onClick = { share = true },
            modifier = Modifier.testTag("ayah_now_share"),
        ) { Text("شارك الآية كصورة") }
        Spacer(Modifier.weight(1f))
    }
    if (share) {
        AyahShareScreen(surah = mood.surah, ayah = mood.ayah, tag = "ayah_now_share_sheet")
    }
}
