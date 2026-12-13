/* © زاد المسلم · 2026 */
package com.zadmuslim.app2

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import com.zadmuslim.app2.ui.Pad
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import zadcore.LibSearch

/** سقف نتائج البحث النصّي داخل كل المكتبة: قائمة واحدة، والبحث بيتوقف عند السقف ويعلن إنه بلغه. */
private const val LIB_SEARCH_LIMIT = 60

/**
 * حالة البحث محفوظة **بره** الشاشة: التبديل بين تبويبات المكتبة بيفصل الـcomposable، فلولا إن الاستعلام
 * والنتايج وموضع التمرير محفوظين هنا كان كل رجوع للتبويب بيبدأ من الأول.
 */
class LibSearchState(val list: LazyListState) {
    var q by mutableStateOf("")
    var hits by mutableStateOf(listOf<LibSearch.Hit>())
    var running by mutableStateOf(false)
    var capped by mutableStateOf(false)
    var generation by mutableIntStateOf(0)
}

/**
 * بحث نصّي في كل كتب المكتبة (مش الأسماء بس): بيمر على الأجزاء والفصول، يطبّع بالـ[zadcore.SearchNorm]
 * فيتجاهل التشكيل وأشكال الحروف، ويرجّع المقتطف من النص الأصلي بمصدره: الكتاب والفصل والفقرة.
 *
 * المرور تدريجي على خيط خلفي: كل كتاب ينتهي تتسلّم نتائجه في دفعة، والبحث القديم بيتوقف لما
 * الاستعلام يتغيّر ([LibSearchState.generation]) بدل ما يكمّل لآخر المكتبة.
 */
@Composable
fun LibTextSearchPane(lib: OiLib, oiIndexJs: String, tag: String, state: LibSearchState) {
    val bar = zadPalette().ink
    LaunchedEffect(state.generation) {
        val query = state.q
        val my = state.generation
        if (query.isBlank()) {
            state.hits = emptyList()
            state.running = false
            state.capped = false
            return@LaunchedEffect
        }
        // 2026-12-12: البحث جوّه المكتبة كان بيعمل مسح على الجهاز بمحرك تاني، فكان ممكن نفس السؤال
        // يرجّع نتيجتين مختلفتين في «بحث شامل» وفي المكتبة. دلوقتي بيقرا من نفس الفهرس المشحون،
        // والمسح القديم بيفضل بديل لما الفهرس مش جاهز (search بترجّع null).
        // 2026-12-13: الاستعلام ده كان على الـmain. الرقم المسجّل في الكود (MainActivity.kt:331-335
        // عند 1a16918): ١٩٠ مللي أول استعلام و٣٧-٣٨ مللي بعد التسخين — يعني إطارين ضايعين مع كل
        // حرف. المسار البديل تحته كان بياخد Dispatchers.Default أصلاً؛ ده نفس الشيء للمسار السريع.
        val fast = withContext(Dispatchers.Default) { CorpusSearchIndex.search(query, limit = 40) }
        if (fast != null) {
            state.hits = fast.hits.map {
                // 2026-12-13: مقتطف الفهرس ممكن يكون فيه وسوم لو المسار اللي رجّعه ما فكّوش؛ التفكيك هنا
                // كخط دفاع تاني (نفس اللي في CorpusSearchIndex.fromRows).
                LibSearch.Hit(CorpusSearchIndex.hitBookName(it), CorpusSearchIndex.hitTitle(it), it.section, false, Markers.resolve(it.snippet))
            }
            state.running = false
            state.capped = false
            return@LaunchedEffect
        }
        state.hits = emptyList()
        state.capped = false
        state.running = true
        withContext(Dispatchers.Default) {
            // التعداد اتنقل لدالة نقية (LibDocs.kt) عشان يتقاس على الـJVM بلا Compose — نفس السلوك بالحرف.
            val docs = libSearchDocs(lib, oiIndexJs, cancelled = { my != state.generation })
            // الدفعة بتتكتب في حالة Compose من الخيط الخلفي: الكتابة في snapshot آمنة من أي خيط،
            // وإعادة الرسم بتتحوّل للـmain لوحدها.
            val n = LibSearch.scan(docs, query, LIB_SEARCH_LIMIT,
                isCancelled = { my != state.generation },
                onBatch = { batch ->
                    if (my == state.generation) {
                        // 2026-12-13: المسح البديل بيرجّع مقتطفات من النص الأصلي؛ الوسوم بتتفكّ قبل العرض.
                        state.hits = state.hits + batch.map { it.copy(snippet = Markers.resolve(it.snippet)) }
                    }
                })
            withContext(Dispatchers.Main) {
                if (my == state.generation) {
                    state.running = false
                    state.capped = n >= LIB_SEARCH_LIMIT
                }
            }
        }
    }
    Column(Modifier.fillMaxSize().padding(Pad.s12).testTag(tag + "_libsearch")) {
        OutlinedTextField(
            textStyle = AppFont.fieldTextStyle(),
            value = state.q,
            onValueChange = { v -> state.q = v; state.generation++ },
            label = { Text("بحث داخل كل الكتب") },
            singleLine = true,
            modifier = Modifier.zadFieldGlass().fillMaxWidth().testTag(tag + "_libsearch_field")
        )
        Text(
            (if (state.running) "جاري البحث… " else "") + ar(state.hits.size) + " نتيجة" +
                (if (state.capped) " (السقف)" else "") +
                // 2026-12-12: النتيجة اللي جوّه حاشية بتتشال **وبتتعدّ** — «٤٣ نتيجة» بعد شيل ٧ لازم تقول ٧.
                (if (Footnotes.dropped > 0) " · اتشال " + ar("${Footnotes.dropped}") + " نتيجة جوّه حواشي المحقق" else ""),
            color = bar, fontSize = Type.caption,
            modifier = Modifier.padding(vertical = Pad.s4).testTag(tag + "_libsearch_state")
        )
        ZadListState(
            count = state.hits.size,
            modifier = Modifier.fillMaxSize(),
            // البحث هنا فعليًا async (withContext(Default) على كل المكتبة)، فالتحميل حقيقي مش سبينر وهمي.
            loading = state.running && state.hits.isEmpty(),
            emptyTitle = if (state.q.isBlank()) "اكتب كلمة تدوّر بيها" else "مفيش نتايج للكلمة دي",
            emptyBody = if (state.q.isBlank()) null else "جرّب كلمة أقصر أو بدون تشكيل",
            emptyAction = { state.q = ""; state.generation++ },
            emptyActionLabel = "ابحث من جديد",
        ) {
        LazyColumn(Modifier.fillMaxSize().testTag(tag + "_libsearch_hits"), state = state.list) {
            items(state.hits.size, key = { it }) { i ->
                val h = state.hits[i]
                Column(Modifier.fillMaxWidth().padding(vertical = Pad.s6).testTag(tag + "_hit_" + i)) {
                    Text(h.book + " · " + h.section + " · " + ar(h.para + 1), color = bar, fontSize = Type.caption,
                        modifier = Modifier.testTag(tag + "_hit_src_" + i))
                    Text(h.snippet, color = bar, fontSize = Type.body,
                        modifier = Modifier.testTag(tag + "_hit_text_" + i))
                }
            }
        }
        }
    }
}
