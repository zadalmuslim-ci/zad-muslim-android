/* © زاد المسلم · 2026 */
package com.zadmuslim.app2

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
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

/**
 * «فهرس موضوعي» — واجهة فوق [TopicIndex] الموجود (قارئ `data/topic_index.js`: ٣٠٠ موضوع مبني).
 *
 * **مفيش منطق بحث هنا.** كل حاجة من القارئ: `topics()` للقائمة، `search()` للنتائج،
 * `topicCount()`/`postings()` للأرقام، و`fault()` لو الملف مرفوض. الشاشة بتعرض وبتنقّل بس.
 *
 * ثلاث قواعد ظاهرة للمستخدم:
 *  ١. المجموعات التلاتة منفصلة بعدّاد لكل واحدة (آيات · أحاديث · أبواب) — ممنوع الخلط في قايمة واحدة.
 *  ٢. الآيات معروضة **بالترتيب المصحفي** (سورة ثم آية)، مش بدرجة الصلة: اللي بيدوّر على موضوع
 *     عايز يمشي عليه في المصحف. [inMushafOrder] هي اللي بتعمل الترتيب ده وهي دالة نقية مقيسة.
 *  ٣. أي رفض للملف بيتقال بنصه ([TopicIndex.fault]) بدل نتيجة فاضية غامضة.
 */
@Composable
fun TopicIndexScreen() {
    val d = ZadIdentity.current
    val p = v2Palette(d)
    var loaded by remember { mutableStateOf(TopicIndex.isLoaded()) }
    var fault by remember { mutableStateOf(TopicIndex.fault()) }
    var q by remember { mutableStateOf("") }
    var picked by remember { mutableStateOf<String?>(null) }

    LaunchedEffect(Unit) {
        if (!loaded) {
            val ok = withContext(Dispatchers.IO) { TopicIndex.load() }
            loaded = ok
            fault = TopicIndex.fault()
        }
    }

    val topic = picked ?: q.trim().ifEmpty { null }
    val res = remember(topic, loaded) { if (topic == null || !loaded) null else TopicIndex.search(topic) }
    val ayat = remember(res) { res?.let { inMushafOrder(it.ayat) } ?: emptyList() }

    LazyColumn(
        Modifier.fillMaxSize().testTag("topic_screen"),
        contentPadding = PaddingValues(bottom = dockReserve()),
    ) {
        item(key = "t") {
            ZadLargeTitle(
                "فهرس موضوعي", d, p, tag = "topic_title",
                sub = "٣٠٠ موضوع مبني من data/topic_index.js. اكتب موضوع أو اختار من القائمة: تطلع آياته بالترتيب المصحفي، والأحاديث والأبواب اللي اتكلمت عنه، كل مجموعة بعدّادها.",
            )
        }
        item(key = "s") {
            val line = when {
                !loaded -> fault ?: "بيقرا ملف الفهرس…"
                topic == null -> ar(TopicIndex.topicCount()) + " موضوع · " + ar(TopicIndex.postings()) + " موضع · اختار موضوع من القائمة"
                res == null || res.empty -> "مفيش مواضع للموضوع «" + topic + "» في الفهرس"
                else -> ar(res.total) + " موضع: " + ar(res.ayatCount) + " آية · " + ar(res.ahadithCount) + " حديث · " + ar(res.abwabCount) + " باب"
            }
            Text(
                line, color = p.inkMuted, fontSize = 13.sp,
                modifier = Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 6.dp).testTag("topic_status"),
            )
        }
        item(key = "f") {
            OutlinedTextField(
                value = q,
                onValueChange = { q = it; picked = null },
                singleLine = true,
                label = { Text("موضوع (الصبر · الزكاة · النكاح)") },
                modifier = Modifier.fillMaxWidth().padding(horizontal = 18.dp, vertical = 8.dp).testTag("topic_field"),
            )
        }
        if (topic == null) {
            val all = if (loaded) TopicIndex.topics() else emptyList()
            itemsIndexed(all) { i, name ->
                Text(
                    ar(i + 1) + ". " + name,
                    color = p.ink, fontSize = 15.sp,
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 18.dp, vertical = 7.dp)
                        .testTag("topic_topic_$i")
                        .zadClickable { picked = name; q = name },
                )
            }
        } else {
            if (ayat.isNotEmpty()) {
                item(key = "h_ayat") { GroupHeader("آيات — بالترتيب المصحفي", ar(res?.ayatCount ?: 0), p) }
                itemsIndexed(ayat) { i, h ->
                    val n = surahNumberOf(h.book)
                    Column(
                        Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 5.dp).testTag("topic_ayah_$i")
                            .zadClickable { if (n > 0) { Store.setResume(n, h.index); Nav.go("surah", n) } }
                            .padding(horizontal = 14.dp, vertical = 9.dp),
                    ) {
                        Text(
                            "سورة " + h.book,
                            color = p.primary, fontSize = 12.sp,
                            modifier = Modifier.testTag("topic_ayah_src_$i"),
                        )
                        Text(
                            ar("آية " + h.index),
                            color = p.ink, fontSize = 16.sp,
                            modifier = Modifier.testTag("topic_ayah_num_$i"),
                        )
                    }
                }
            }
            if (res != null && res.ahadith.isNotEmpty()) {
                item(key = "h_had") { GroupHeader("أحاديث", ar(res.ahadithCount), p) }
                itemsIndexed(res.ahadith) { i, h ->
                    Text(
                        h.book + " · " + ar(h.index),
                        color = p.ink, fontSize = 14.sp,
                        modifier = Modifier.fillMaxWidth().padding(horizontal = 18.dp, vertical = 6.dp).testTag("topic_hadith_$i"),
                    )
                }
            }
            if (res != null && res.abwab.isNotEmpty()) {
                item(key = "h_bab") { GroupHeader("أبواب", ar(res.abwabCount), p) }
                itemsIndexed(res.abwab) { i, h ->
                    Text(
                        h.book + " · " + ar(h.index),
                        color = p.ink, fontSize = 14.sp,
                        modifier = Modifier.fillMaxWidth().padding(horizontal = 18.dp, vertical = 6.dp).testTag("topic_bab_$i"),
                    )
                }
            }
            if (res != null && res.empty) {
                item(key = "none") {
                    Text(
                        "مفيش مواضع للموضوع ده في الفهرس",
                        color = p.inkMuted, fontSize = 13.sp,
                        modifier = Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 10.dp).testTag("topic_none"),
                    )
                }
            }
        }
    }
}

@Composable
private fun GroupHeader(title: String, count: String, p: ZadIdentity.Palette) {
    Text(
        title + " (" + count + ")",
        color = p.primary, fontSize = 13.sp,
        modifier = Modifier.fillMaxWidth().padding(horizontal = 18.dp, vertical = 8.dp),
    )
}

/** رقم السورة من اسمها في الفهرس، أو ٠ لو الاسم مش معروف. */
internal fun surahNumberOf(name: String): Int = Data.quran.indexOfFirst { it.name == name } + 1

/**
 * ترتيب الآيات المصحفي: السورة ثم الآية. دالة نقية — التست بيقيسها على قايمة مزروعة.
 * الاسم اللي مش في المصحف بيروح الآخر (بدل ما يرمي أو يتشال).
 */
internal fun inMushafOrder(hits: List<TopicIndex.Hit>): List<TopicIndex.Hit> =
    hits.sortedWith(compareBy({ surahNumberOf(it.book).let { n -> if (n > 0) n else Int.MAX_VALUE } }, { it.index }))
