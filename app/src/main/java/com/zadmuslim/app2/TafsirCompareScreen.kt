/* © زاد المسلم · 2026 */
package com.zadmuslim.app2

import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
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
 * مقارنة التفاسير: نفس الآية في الخمس تفاسير المشحونة، واحد تحت التاني في شاشة واحدة.
 *
 * ده مش محتاج ولا بايت جديد: التفاسير الخمسة (الجلالين، البغوي، السعدي، الميسر، المختصر) متشحنة أصلًا
 * في [Tafsir]، والشاشة بتقرا منها. التحميل بره الخيط الرئيسي لأن أول فتح لكتاب بيفكّ حزمة.
 *
 * التدفق: سورة ← آية ← مقارنة. الحالة محلية للشاشة، فمفيش تنقّل ولا وسائط.
 */
private val COMPARE_BOOKS = listOf(
    "jalalayn" to "الجلالين",
    "baghawi" to "معالم التنزيل",
    "sadi_qenc" to "تيسير الكريم الرحمن",
    "muyassar" to "التفسير الميسر",
    "mokhtasar" to "المختصر في التفسير"
)

@Composable
fun TafsirCompareScreen() {
    val d = ZadIdentity.current
    val p = zadPalette(d)
    var surah by remember { mutableStateOf<Int?>(null) }
    var ayah by remember { mutableStateOf<Int?>(null) }

    val s = surah
    val a = ayah

    if (s == null) {
        LazyColumn(
            Modifier.fillMaxSize().testTag("cmp_surahs"),
            contentPadding = PaddingValues(bottom = dockReserve())
        ) {
            item(key = "t") {
                ZadLargeTitle("مقارنة التفاسير", d, p, tag = "cmp_title", sub = "نفس الآية في خمس تفاسير، واحد تحت التاني")
            }
            items(Data.quran.size) { i ->
                val sr = Data.quran.getOrNull(i) ?: return@items
                Text(
                    "${i + 1}. ${sr.name}",
                    color = p.ink,
                    fontSize = spx(ZadIdentity.textSp(ZadIdentity.Role.BODY)),
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { surah = i + 1 }
                        .heightIn(min = dpx(DesignTokens.TOUCH_TARGET_DP.toFloat()))
                        .padding(horizontal = dpx(ZadIdentity.space(6)), vertical = dpx(ScreenTokens.PAD_14_DP))
                        .testTag("cmp_surah_${i + 1}")
                )
            }
        }
        return
    }

    if (a == null) {
        val sr = Data.quran.getOrNull(s - 1) ?: return
        LazyColumn(
            Modifier.fillMaxSize().testTag("cmp_ayahs"),
            contentPadding = PaddingValues(bottom = dockReserve())
        ) {
            item(key = "t") {
                ZadLargeTitle(sr.name, d, p, tag = "cmp_ayah_title", sub = "اختار آية تشوف تفسيرها في الخمسة")
            }
            items(sr.verses.size) { i ->
                Text(
                    "${i + 1}. ${sr.verses[i]}",
                    color = p.ink,
                    fontSize = spx(ZadIdentity.textSp(ZadIdentity.Role.BODY)),
                    lineHeight = spx(ScreenTokens.CMP_BODY_LINE_SP),
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { ayah = i + 1 }
                        .heightIn(min = dpx(DesignTokens.TOUCH_TARGET_DP.toFloat()))
                        .padding(horizontal = dpx(ZadIdentity.space(6)), vertical = dpx(ZadIdentity.space(4)))
                        .testTag("cmp_ayah_${i + 1}")
                )
            }
        }
        return
    }

    val sr = Data.quran.getOrNull(s - 1) ?: return
    val ayahText = sr.verses.getOrNull(a - 1).orEmpty()
    var texts by remember(s, a) { mutableStateOf(List<String?>(COMPARE_BOOKS.size) { null }) }
    var loading by remember(s, a) { mutableStateOf(true) }
    LaunchedEffect(s, a) {
        texts = withContext(Dispatchers.IO) { COMPARE_BOOKS.map { Tafsir.text(it.first, s, a) } }
        loading = false
    }

    Column(
        Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = dpx(ZadIdentity.space(5)))
            .padding(top = dpx(ZadIdentity.space(4)), bottom = dockReserve())
            .testTag("cmp_view")
    ) {
        Text("سورة ${sr.name} · آية $a", color = p.primary, fontSize = spx(ScreenTokens.CMP_LABEL_SP), modifier = Modifier.fillMaxWidth(), textAlign = TextAlign.Center)
        Spacer(Modifier.height(dpx(ScreenTokens.PAD_10_DP)))
        Column(
            Modifier
                .fillMaxWidth()
                .background(p.raised, zadShape(d, 24))
                .border(dpx(DesignTokens.HAIRLINE_DP), p.border, zadShape(d, 24))
                .padding(horizontal = dpx(ScreenTokens.PAD_18_DP), vertical = dpx(ZadIdentity.space(6)))
                .testTag("cmp_ayah_card")
        ) {
            Text(ayahText, color = p.ink, fontSize = spx(ScreenTokens.CMP_AYAH_SP), lineHeight = spx(ScreenTokens.CMP_AYAH_LINE_SP), textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth())
        }
        Spacer(Modifier.height(dpx(ZadIdentity.space(5))))
        COMPARE_BOOKS.forEachIndexed { i, (_, title) ->
            Column(
                Modifier
                    .fillMaxWidth()
                    .padding(bottom = dpx(ScreenTokens.PAD_14_DP))
                    .background(p.surface, zadShape(d, 20))
                    .border(dpx(DesignTokens.HAIRLINE_DP), p.border, zadShape(d, 20))
                    .padding(horizontal = dpx(ZadIdentity.space(5)), vertical = dpx(ScreenTokens.PAD_14_DP))
                    .testTag("cmp_book_${COMPARE_BOOKS[i].first}")
            ) {
                Text(title, color = p.primary, fontSize = spx(ScreenTokens.CMP_TITLE_SP), fontWeight = FontWeight.Bold)
                Spacer(Modifier.height(dpx(ZadIdentity.space(2))))
                val t = texts.getOrNull(i)
                Text(
                    when {
                        t != null -> t
                        loading -> "…"
                        else -> "لا يوجد تفسير لهذه الآية في $title"
                    },
                    color = p.inkMuted,
                    fontSize = spx(ScreenTokens.CMP_TEXT_SP),
                    lineHeight = spx(ScreenTokens.CMP_TEXT_LINE_SP)
                )
            }
        }
    }
}
