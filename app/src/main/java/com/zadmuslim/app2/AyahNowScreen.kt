/* © زاد المسلم · 2026 */
package com.zadmuslim.app2

import androidx.activity.compose.PredictiveBackHandler
import androidx.compose.animation.ExperimentalSharedTransitionApi
import androidx.compose.animation.SharedTransitionLayout
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.CancellationException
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

/**
 * 2026-12-11 (أول شاشة على نظام v2 كامل): الشاشة دي بقت مرجع الوصل، مش شكل جديد:
 *
 *  · **[ZadThemeV2]** بيلبس اللوحة والـMaterialTheme بألوان v2 — قبل كده الشاشة كانت بتاخد التوكنز من
 *    `zadPalette` بس، وأي مكوّن Material3 جوّاها كان بياخد ألوان السمة القديمة.
 *  · **[v2Background]** بيرسم تدرّج الخلفية من الطبقة نفسها، بدل `Brush.verticalGradient(page, surface)`
 *    اللي كان مكتوب بالإيد في الشاشة.
 *  · **[v2space]** بياخد المسافات من شبكة ٨ بالاسم — مكان `dpx(V2.Space.Sn.toFloat())` المتكرر.
 *  · **[GlassV2]** بيشيل صف أزرار الحالة (تحكّم، مش نص شرعي). **كارت الآية والتفكير بيفضلوا على سطح مصمت**
 *    (`p.raised`) — قاعدة G33: النص الشرعي مش على زجاج.
 *  · **[ZadDirectedSwitch]** بيحوّل بين الآيات باتجاه الحركة (تقدّم/رجوع) بدل التبديل الفوري.
 *  · **[ZadSharedBounds]** بيخلّي كارت الآية هو العنصر المشترك بين الحالتين، فنطاقه بيتحوّل مش يختفي.
 *  · **[ZadStateLayer]** بيحمل حالة تحميل التفسير: المحتوى بيفضل في مكانه والمؤشر فوقه.
 *  · **[rememberBackProgress]** + `PredictiveBackHandler`: سحبة الرجوع بتحرّك لوح التفسير مع صباع
 *    المستخدم، وإتمامها بيقفل اللوح — الرجوع التالي بيخرج من الشاشة زي العادي.
 */
@OptIn(ExperimentalSharedTransitionApi::class)
@Composable
fun AyahNowScreen() {
    val d = ZadIdentity.current
    val theme = Theme22Material.active()
    val p = zadPalette(d)
    var moodIdx by remember { mutableStateOf(0) }
    var forward by remember { mutableStateOf(true) }
    var share by remember { mutableStateOf(false) }
    var tafsirOpen by remember { mutableStateOf(true) }
    // التفسير بيتقرا من حزمة مشحونة (٧ ميجا) — لو اتحمّل جوه التركيب الشاشة بتتعلّق أول فريم.
    // فبيتحمّل في LaunchedEffect على IO لكل حالة على حدة، والشاشة بتظهر فورًا والتفسير بيوصل بعدها.
    var tafsirByMood by remember { mutableStateOf<Map<String, String>>(emptyMap()) }
    val mood = MOODS[moodIdx]
    LaunchedEffect(mood.label) {
        if (tafsirByMood.containsKey(mood.label)) return@LaunchedEffect
        val t = withContext(Dispatchers.IO) {
            Tafsir.text("sadi_qenc", mood.surah, mood.ayah) ?: Tafsir.text("muyassar", mood.surah, mood.ayah)
        }
        // "" معناها «اتقرا ومفيش تفسير» — تفرق عن null اللي معناها «لسه بيتحمّل»، فالتحميل ما يفضلش معلق.
        tafsirByMood = tafsirByMood + (mood.label to (t ?: ""))
    }

    // الرجوع التنبئي: النسبة بتيجي من سحبة النظام نفسها، فاللوح بيتحرّك مع الصباع (صفر نابض أثناء السحب).
    val back = rememberBackProgress()
    PredictiveBackHandler(enabled = tafsirOpen) { events ->
        try {
            events.collect { e -> back.drag(e.progress) }
            back.complete()
            tafsirOpen = false
        } catch (c: CancellationException) {
            back.cancel()
            throw c
        }
    }

    ZadThemeV2(V2.forTheme(theme)) {
        Box(
            Modifier
                .fillMaxSize()
                .background(v2Background(theme))
                .testTag("ayah_now")
        ) {
            SharedTransitionLayout {
                val shared = this
                Column(
                    Modifier
                        .fillMaxSize()
                        .padding(horizontal = v2space(3), vertical = v2space(4))
                ) {
                    V2Type("قول حالك بكلمة، وهيوصلك آية واحدة بس.", V2.Role.BODY, p.inkMuted)
                    Spacer(Modifier.height(v2space(3)))

                    // الزجاج هنا على أزرار التحكّم بس — مش على النص الشرعي.
                    GlassV2(
                        modifier = Modifier.fillMaxWidth().testTag("ayah_now_chips"),
                        shape = V2.Shape.card(),
                    ) {
                        Column(Modifier.padding(v2space(2))) {
                            // صفّين تلاتة-تلاتة: الصف الواحد بسحب أفقي كان بيقطع «شاكر» عند حرف الشاشة.
                            MOODS.chunked(3).forEach { row ->
                                Row(
                                    Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(v2space(1)),
                                ) {
                                    for (m in row) {
                                        val on = m.label == mood.label
                                        Box(
                                            Modifier
                                                .weight(1f)
                                                .background(if (on) p.primary else p.raised, V2.Shape.card())
                                                .border(dpx(V2.Shape.HAIRLINE.toFloat()), p.border, V2.Shape.card())
                                                .testTag("ayahNow_open").zadClickable {
                                                    val to = MOODS.indexOf(m)
                                                    if (to != moodIdx) {
                                                        forward = to > moodIdx
                                                        moodIdx = to
                                                    }
                                                }
                                                // حد اللمس من التوكن بعد الـclickable (G87/L1): مساحة اللمس مش الشكل.
                                                .heightIn(min = dpx(DesignTokens.TOUCH_TARGET_DP.toFloat()))
                                                .padding(vertical = v2space(2))
                                                .testTag("mood_" + m.label),
                                            contentAlignment = Alignment.Center
                                        ) {
                                            V2Type(m.label, V2.Role.H2, if (on) p.onPrimary else p.ink)
                                        }
                                    }
                                }
                                Spacer(Modifier.height(v2space(1)))
                            }
                        }
                    }

                    Spacer(Modifier.height(v2space(4)))

                    ZadDirectedSwitch(target = moodIdx, forward = forward) { idx ->
                        // AnimatedContentScope هو الـAnimatedVisibilityScope اللي بيتلزم لـSharedBounds.
                        val vis = this
                        val m = MOODS[idx]
                        val surah = Data.quran.getOrNull(m.surah - 1)
                        val ayahText = surah?.verses?.getOrNull(m.ayah - 1).orEmpty()
                        val tf = tafsirByMood[m.label]
                        with(shared) {
                            ZadSharedBounds(
                                key = "ayah_now_card",
                                visibilityScope = vis,
                                modifier = Modifier.fillMaxWidth(),
                            ) {
                                Column(
                                    Modifier
                                        .fillMaxWidth()
                                        // سطح مصمت للنص الشرعي (G33) — الزجاج مش هنا.
                                        .background(p.raised, V2.Shape.card())
                                        .border(dpx(V2.Shape.HAIRLINE.toFloat()), p.border, V2.Shape.card())
                                        .padding(horizontal = v2space(4), vertical = v2space(4))
                                        .testTag("ayah_card")
                                ) {
                                    // نص قرآني: الحجم توكن (٢٦)، وارتفاع السطر ٥٢ مستثنى بسببه المكتوب (A2_EXCEPTIONS) — قرار الوكيل 2026-12-12.
                                    Text(
                                        ayahText,
                                        color = p.ink,
                                        fontSize = spx(DesignTokens.AYAH_NOW_TEXT_SP),
                                        lineHeight = spx(DesignTokens.AYAH_NOW_LINE_SP),
                                        textAlign = TextAlign.Center,
                                        modifier = Modifier.fillMaxWidth()
                                    )
                                    Spacer(Modifier.height(v2space(2)))
                                    V2Type(
                                        "سورة " + (surah?.name ?: "") + " · آية " + m.ayah,
                                        V2.Role.LABEL, p.primary,
                                        modifier = Modifier.fillMaxWidth(), textAlign = TextAlign.Center,
                                    )
                                    Spacer(Modifier.height(v2space(3)))
                                    if (tafsirOpen) {
                                        ZadStateLayer(
                                            enabled = !tf.isNullOrBlank(),
                                            loading = tf == null,
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .heightIn(min = dpx(ZadIdentity.space(10)))
                                                .graphicsLayer { alpha = 1f - back.value },
                                        ) {
                                            V2Type(
                                                if (tf.isNullOrBlank()) "التفسير مش متاح في الحزمة المشحونة" else tf.take(260),
                                                V2.Role.BODY, p.inkMuted,
                                                modifier = Modifier.testTag("ayah_now_tafsir"),
                                            )
                                        }
                                    } else {
                                        ZadTextButton(
                                            { tafsirOpen = true },
                                            modifier = Modifier.testTag("ayah_now_tafsir_again"),
                                        ) { Text("اعرض التفسير") }
                                    }
                                }
                            }
                        }
                    }

                    Spacer(Modifier.height(v2space(3)))
                    V2Type(mood.why, V2.Role.BODY, p.ink)
                    Spacer(Modifier.height(v2space(2)))
                    V2Type(
                        "آية واحدة كل مرة — مفيش قايمة تلخبطك.",
                        V2.Role.CAPTION, p.inkMuted,
                        modifier = Modifier.fillMaxWidth(),
                    )
                    Spacer(Modifier.height(v2space(3)))
                    // مشاركة الآية كصورة: نفس الآية اللي قدامه، بالخط والزخرفة بتاعة المصحف.
                    ZadTextButton(
                        onClick = { share = true },
                        modifier = Modifier.testTag("ayah_now_share"),
                    ) { Text("شارك الآية كصورة") }
                    Spacer(Modifier.weight(1f))
                }
            }
        }
    }
    if (share) {
        AyahShareScreen(surah = mood.surah, ayah = mood.ayah, tag = "ayah_now_share_sheet")
    }
}
