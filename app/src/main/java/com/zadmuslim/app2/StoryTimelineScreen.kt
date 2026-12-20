/* © زاد المسلم · 2026 */
package com.zadmuslim.app2

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag

/**
 * قصص القرآن: ٤٢ موضوعًا و١١١ مقطعًا من `story_timeline_42.js`.
 *
 * **قاعدتان من البيانات نفسها:**
 * ١) **`story_kind` على المقطع مش على الموضوع** — الموضوع فيه سرد وخطاب مع بعض. **الذكر والجدال
 *    والخطاب مش قصص**، فبيتعرضوا في قسم تاني وبعلامة نوعهم، **مش كحكاية**.
 * ٢) **مقطع اسمه مش حرفي** (صاحب الحوت · ذا النون · ابن مريم) ⇒ **اسم الموضوع عنوان**،
 *    والآية بتتعرض بنصها من `Data.quran` — مفيش اسم بيتقدّم كأنه لفظ قرآني.
 *
 * والموضوع اللي `episodes: []` بيتعرض بالـ`note` والإحالات — **قسم فاضي مش بيظهر**.
 */
@Composable
fun StoryTimelineScreen(modifier: Modifier = Modifier) {
    val d = ZadIdentity.current
    val p = zadPalette(d)
    val all = remember { StoryData.topics() }
    val stories = remember(all) { StoryData.storyTopics(all) }
    val others = remember(all) { StoryData.otherTopics(all) }
    val counts = remember(all) { StoryData.counters(all) }

    if (all.isEmpty()) {
        // أصل مش موجود ⇒ نقول السبب، مش شاشة فاضية.
        Text(
            "قصص القرآن محتاجة ملف الأصول الناقص — مش موجود في النسخة دي",
            color = p.inkMuted, style = ZadStyle(ZadIdentity.Role.BODY, d),
            modifier = modifier.fillMaxWidth().padding(dpx(ZadIdentity.space(3))).testTag("stories_missing"),
        )
        return
    }

    Column(modifier.fillMaxSize().testTag("stories_root")) {
        Text(
            "قصص القرآن — " + ar(all.size) + " موضوعًا · " + ar(counts.first) + " قصة · " + ar(counts.second) + " مش سرد",
            color = p.ink, style = ZadStyle(ZadIdentity.Role.TITLE, d),
            modifier = Modifier.fillMaxWidth().padding(dpx(ZadIdentity.space(3))).testTag("stories_count"),
        )
        LazyColumn(Modifier.fillMaxSize().padding(horizontal = dpx(ZadIdentity.space(3)))) {
            if (stories.isNotEmpty()) {
                item(key = "sec_stories") {
                    Text(
                        "قصص — " + ar(stories.size) + " موضوعًا",
                        color = p.ink, style = ZadStyle(ZadIdentity.Role.LABEL, d),
                        modifier = Modifier.padding(vertical = dpx(ZadIdentity.space(2))).testTag("stories_sec_story"),
                    )
                }
                for (t in stories) item(key = "st_" + t.id) { StoryTopicBlock(t, d, p) }
            }
            if (others.isNotEmpty()) {
                item(key = "sec_other") {
                    // **مش قصص**: ذكر وجدال وخطاب — العنوان بيقولها صريح.
                    Text(
                        "ذكر وجدال وخطاب — " + ar(others.size) + " موضوعًا (مش سرد)",
                        color = p.ink, style = ZadStyle(ZadIdentity.Role.LABEL, d),
                        modifier = Modifier.padding(vertical = dpx(ZadIdentity.space(2))).testTag("stories_sec_other"),
                    )
                }
                for (t in others) item(key = "ot_" + t.id) { StoryTopicBlock(t, d, p) }
            }
        }
    }
}

/** موضوع: العنوان · نوعه · مقاطعه · وإحالاته لو مفيش مقاطع. */
@Composable
private fun StoryTopicBlock(t: StoryTopic, d: ZadIdentity.Direction, p: ZadIdentity.Palette) {
    Column(
        Modifier.fillMaxWidth().padding(vertical = dpx(ZadIdentity.space(2)))
            .testTag("story_" + t.id)
    ) {
        Text(
            t.title + (if (t.kind.isNotBlank()) " · " + t.kind else ""),
            color = p.ink, style = ZadStyle(ZadIdentity.Role.BODY, d),
        )
        if (t.episodes.isEmpty()) {
            // **مفيش قسم فاضي:** السبب والإحالة من البيانات.
            if (t.note.isNotBlank()) {
                Text(t.note, color = p.inkMuted, style = ZadStyle(ZadIdentity.Role.CAPTION, d))
            }
            if (t.refs.isNotBlank()) {
                Text("إحالة: " + t.refs, color = p.inkMuted, style = ZadStyle(ZadIdentity.Role.CAPTION, d))
            }
            return@Column
        }
        for (e in t.episodes) {
            Column(Modifier.fillMaxWidth().padding(top = dpx(ZadIdentity.space(1))).testTag("ep_" + t.id + "_" + e.seq)) {
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    // **النوع على المقطع:** «خطاب» جوه قصة آدم مش سرد، والقارئ لازم يشوفها.
                    Text(
                        e.kind + " · " + ar(e.surah) + ":" + ar(e.from) + "-" + ar(e.to),
                        color = p.inkMuted, style = ZadStyle(ZadIdentity.Role.CAPTION, d),
                        modifier = Modifier.weight(1f),
                    )
                    ZadTextButton({
                        // **الطلب الصريح:** `QuranOpen` مش `Store.resume` (اللي محدش بيقراه).
                        QuranOpen.request(e.from, e.surah)
                        Nav.go("surah", e.surah)
                    }, Modifier.testTag("ep_go_" + t.id + "_" + e.seq)) { Text("اقرأ") }
                }
                // **المقتطف من البيانات، والنص الكامل من المصحف** — مفيش اسم بيتقدّم كأنه آية.
                val full = ayahRangeText(e.surah, e.from, e.to)
                Text(
                    if (full.isNotBlank()) full else e.opening,
                    color = p.ink, style = ZadStyle(ZadIdentity.Role.CAPTION, d),
                )
                if (e.why.isNotBlank()) {
                    Text(e.why, color = p.inkMuted, style = ZadStyle(ZadIdentity.Role.CAPTION, d))
                }
            }
        }
    }
}

/** نص الآيات من [from] لـ[to] في السورة [surah] — من `Data.quran` المشحون. */
fun ayahRangeText(surah: Int, from: Int, to: Int): String {
    val s = Data.quran.getOrNull(surah - 1) ?: return ""
    if (from < 1 || to < from || from > s.verses.size) return ""
    val end = to.coerceAtMost(s.verses.size)
    val sb = StringBuilder()
    for (i in from..end) {
        if (sb.isNotEmpty()) sb.append(' ')
        sb.append(s.verses[i - 1])
    }
    return sb.toString()
}
