/* © زاد المسلم · 2026 */
package com.zadmuslim.app2

import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row as LayoutRow
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import com.zadmuslim.app2.ui.Pad
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * «بنك المعرفة» على الفهرس المشحون.
 *
 * 2026-12-14 (قرار main): الشاشة كانت على `KBank` اللي بيقرا `data/search/*.js` من حزمة `gap252`
 * **المتقاعدة** (`Packs.kt:12`). المانيفست ده مش في أي حزمة بيشحنها التطبيق ولا بيستوردها
 * (`zad_corpus.pack` = ٣٧٢ مدخل، صفر تحت `data/search/`)، فالشاشة كانت بتعرض صفر دايمًا.
 * المحرك بقى [CorpusSearchIndex] — نفس محرك «بحث شامل» — اللي بيقرا `oi_search.idx.gz` المشحون.
 *
 * **اللي اتشال، والسبب:** صفوف المجموعات الأربعة (القرآن والتفسير · الحديث · الفقه والفتاوى · الأذكار)
 * كانت **مفاتيح شاردات** في `data/search`، والجيل الجديد مفيهوش شاردات ولا عدّاد لكل مجموعة.
 * `CorpusSearchIndex` بيوفّر أرقام الكوربس كله (`State.Ready.books` و`paragraphs`) — فالسطر بقى
 * `الفهرس: N كتاب · M فقرة`، **من غير صفر ومن غير تقدير**. عدّاد لكل كتاب/مجموعة اتسجّل كبند بعد التسليم.
 */
@Composable
fun KbankCorpusScreen() {
    var query by remember { mutableStateOf("") }
    var generation by remember { mutableIntStateOf(0) }
    var hits by remember { mutableStateOf(listOf<zadcore.search.SearchHit>()) }
    var running by remember { mutableStateOf(false) }

    // نفس نداء شاشة «بحث شامل» بالحرف: الفهرس بيتفتح مرة واحدة من الأصول المشحونة.
    LaunchedEffect(Unit) {
        val js = Assets.oiIndexOrStart()
        withContext(Dispatchers.IO) { CorpusSearchIndex.ensure(Oi.load(Assets.oi), js) }
    }

    LaunchedEffect(generation) {
        val q = query.trim()
        val my = generation
        if (q.length < 2) { hits = emptyList(); running = false; return@LaunchedEffect }
        hits = emptyList(); running = true
        val r = withContext(Dispatchers.Default) { CorpusSearchIndex.search(q, 40) }
        if (generation != my) return@LaunchedEffect
        hits = r?.hits ?: emptyList()
        running = false
    }

    // خريطة «كنوز المعرفة»: جزء من الشاشة نفسها (مفيش ScreenDef جديد)، وبتظهر لما مربع البحث فاضي.
    val kmap = remember { KMapData.parse(Assets.kmap) }
    Column(Modifier.fillMaxWidth()) {
        if (query.isBlank()) {
            if (kmap.isNotEmpty()) {
                ZadKnowledgeMap(
                    countries = kmap,
                    modifier = Modifier.fillMaxWidth().height(dpx(DesignTokens.KBANK_PANEL_H_DP)),
                )
            } else {
                // ملف المحتوى مش موجود: بنقولها بالنص، مش بنرسم خريطة فاضية توهم إن فيه بيانات.
                Text(
                    "خريطة كنوز المعرفة محتاجة ملف world_map.js في الأصول",
                    style = MaterialTheme.typography.bodySmall,
                    modifier = Modifier.fillMaxWidth().padding(horizontal = Pad.s12, vertical = Pad.s6)
                        .testTag("kmap_missing"),
                )
            }
        }
        OutlinedTextField(query, { query = it; generation++ }, label = { Text("ابحث في كتب التطبيق") },
            textStyle = AppFont.fieldTextStyle(),
            singleLine = true, modifier = Modifier.zadFieldGlass().fillMaxWidth().testTag("kbank_q"))
        if (query.isNotBlank()) {
            LayoutRow(Modifier.fillMaxWidth().padding(horizontal = Pad.s12)) {
                Text(
                    when {
                        running -> "بيدوّر…"
                        CorpusSearchIndex.state !is CorpusSearchIndex.State.Ready -> "الفهرس لسه بيتجهّز — مش إن مفيش نتيجة"
                        CorpusSearchIndex.lastQueryFault != null -> "البحث مش شغال: " + CorpusSearchIndex.lastQueryFault
                        else -> hits.size.toString() + " نتيجة"
                    },
                    style = MaterialTheme.typography.bodySmall,
                    modifier = Modifier.padding(top = Pad.s12).testTag("kbank_count"),
                )
            }
        }
        val rows = ArrayList<Row>()
        if (query.isBlank()) {
            rows.add(Row(kbankIndexLine()))
        } else {
            for (h in hits) rows.add(Row(h.snippet, CorpusSearchIndex.hitBookName(h)))
        }
        ListTemplate(rows)
    }
}

/**
 * سطر الفهرس اللي الشاشة بتعرضه. **دالة عرض: ما ترميش أبدًا** — كل حالة ليها نص.
 *
 * 2026-12-14 (قرار main): النسخة الأولى كانت بترمي في `Idle`/`Building`/`Failed`. الشاشة بتناديها،
 * فالرمي معناه **كراش للمستخدم** وهو بيفتح «بنك المعرفة»، مش رسالة. الفشل مكانه التست (البروب
 * و`kbankIndexShowsRealCounts`)، مش هنا.
 */
fun kbankIndexLine(): String = when (val st = CorpusSearchIndex.state) {
    is CorpusSearchIndex.State.Ready -> "الفهرس: " + st.books + " كتاب · " + st.paragraphs + " فقرة"
    is CorpusSearchIndex.State.Building -> "الفهرس بيتجهّز (" + st.paragraphs + " من " + st.total + ")"
    is CorpusSearchIndex.State.Failed -> "فهرس البحث فشل: " + st.reason
    CorpusSearchIndex.State.Idle -> "الفهرس لسه ما اتبناش"
}

/**
 * البروب — **هو اللي بيفشل**، مش الشاشة. بيرمي لو الفهرس مش `Ready` أو الأرقام صفر،
 * ويرجّع نفس السطر اللي الشاشة بترسمه لما يكون فيه رقم حقيقي.
 */
fun kbankProbe(): String {
    val st = CorpusSearchIndex.state
    if (st !is CorpusSearchIndex.State.Ready) {
        throw IllegalStateException("فهرس البحث مش جاهز للقياس: " + kbankIndexLine())
    }
    if (st.books <= 0 || st.paragraphs <= 0) {
        throw IllegalStateException("عدّاد الفهرس صفر — مفيش بيانات تتقاس: " + kbankIndexLine())
    }
    return kbankIndexLine()
}
