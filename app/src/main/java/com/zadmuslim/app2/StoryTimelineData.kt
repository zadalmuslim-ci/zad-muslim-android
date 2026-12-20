/* © زاد المسلم · 2026 */
package com.zadmuslim.app2

/**
 * قصص القرآن: **قارئ `story_timeline_42.js` بلا مكتبة JSON** — زي [KPlacesData] و[KMapData].
 *
 * شكل الملف:
 * `{ opening_rule, passage_rule, subjects:42, episodes:111, reviewed, note,
 *    stories: [ { id, title, kind, note, refs, episodes: [ { seq, range, surah, from, to,
 *                 ayah_count, opening, story_kind, why } ] } ] }`
 *
 * **`story_kind` على كل مقطع، مش على الموضوع:** الموضوع الواحد فيه «سرد» و«خطاب» مع بعض (آدم مثلًا)،
 * فالشاشة بتعرض النوع على المقطع. **الذكر والجدال والخطاب مش قصص** — ومينفعش يظهروا كسرد.
 */
class StoryAyah(
    val seq: Int,
    val surah: Int,
    val from: Int,
    val to: Int,
    /** أول ٤ كلمات بالتشكيل من الآية الأولى — **مقتطف**، مش اسم الموضوع. */
    val opening: String,
    /** سرد · ذكر · جدال · خطاب · تكرار. */
    val kind: String,
    /** ليه المقطع ده اتصنّف كده — الجملة من البيانات، مش تخمين. */
    val why: String,
)

class StoryTopic(
    val id: String,
    val title: String,
    /** نوع الموضوع من البيانات (نبي · قوم …). */
    val kind: String,
    val episodes: List<StoryAyah>,
    /** لما مفيش مقاطع: السبب/الإحالة من البيانات — **بيتعرض، مش قسم فاضي**. */
    val note: String,
    val refs: String,
) {
    /** الموضوع ده فيه سرد فعلًا؟ الذكر/الجدال/الخطاب لوحدهم مش قصة. */
    val hasStory: Boolean get() = episodes.any { it.kind == STORY_KIND_NARRATION }
}

const val STORY_KIND_NARRATION = "سرد"

object StoryData {

    /** كل المقاطع بكل الأنواع — للعدّاد. */
    fun episodes(topics: List<StoryTopic>): List<StoryAyah> = topics.flatMap { it.episodes }

    /** عدّاد الشاشة: **مقاطع** السرد مقابل الباقي (مش عدد المواضيع). */
    fun counters(topics: List<StoryTopic>): Pair<Int, Int> {
        val eps = episodes(topics)
        val story = eps.count { it.kind == STORY_KIND_NARRATION }
        return story to (eps.size - story)
    }

    /** قصص = فيها سرد · وغيرها = ذكر/جدال/خطاب/تكرار بس. */
    fun storyTopics(topics: List<StoryTopic>): List<StoryTopic> = topics.filter { it.hasStory }

    fun otherTopics(topics: List<StoryTopic>): List<StoryTopic> = topics.filter { !it.hasStory }

    @Volatile private var cache: List<StoryTopic>? = null

    /** المواضيع من الأصل المشحون؛ فاضية لو الملف مش موجود (والشاشة بتقول السبب). */
    fun topics(): List<StoryTopic> {
        cache?.let { return it }
        val out = parse(Assets.stories)
        cache = out
        return out
    }

    fun resetForTest() { cache = null }

    fun parse(text: String): List<StoryTopic> {
        if (text.isBlank()) return emptyList()
        val at = text.indexOf("\"stories\"")
        if (at < 0) return emptyList()
        val arr = text.indexOf('[', at)
        if (arr < 0) return emptyList()
        val out = ArrayList<StoryTopic>(48)
        for (obj in objectsInArray(text, arr)) {
            val id = str(obj, "id") ?: continue
            val eps = ArrayList<StoryAyah>(6)
            val eAt = obj.indexOf("\"episodes\"")
            if (eAt >= 0) {
                val eArr = obj.indexOf('[', eAt)
                if (eArr >= 0) {
                    for (eo in objectsInArray(obj, eArr)) {
                        val surah = int(eo, "surah") ?: continue
                        val from = int(eo, "from") ?: continue
                        val to = int(eo, "to") ?: from
                        // **تحقق قبل ما القيم توصل لـ`Nav.go`/`QuranOpen`:** سورة برّه ١..١١٤ أو
                        // `from > to` بتودّي القارئ لمكان غلط. السطر الغلط بيتشال بصمت، والباقي بيفضل.
                        if (surah !in 1..114 || from < 1 || to < from) continue
                        eps.add(
                            StoryAyah(
                                seq = int(eo, "seq") ?: (eps.size + 1),
                                surah = surah,
                                from = from,
                                to = to,
                                opening = str(eo, "opening") ?: "",
                                kind = str(eo, "story_kind") ?: "",
                                why = str(eo, "why") ?: "",
                            )
                        )
                    }
                }
            }
            out.add(
                StoryTopic(
                    id = id,
                    title = str(obj, "title") ?: id,
                    kind = str(obj, "kind") ?: "",
                    episodes = eps,
                    note = str(obj, "note") ?: "",
                    refs = str(obj, "refs") ?: "",
                )
            )
        }
        return out
    }

    /** أجسام `{…}` المباشرة جوّه المصفوفة اللي بتبدأ عند [arr] (بلا تعشيش). */
    private fun objectsInArray(text: String, arr: Int): List<String> {
        val out = ArrayList<String>(64)
        var depth = 0
        var i = arr
        var start = -1
        while (i < text.length) {
            when (text[i]) {
                '{' -> { if (depth == 0) start = i; depth++ }
                '}' -> { depth--; if (depth == 0 && start >= 0) { out.add(text.substring(start, i + 1)); start = -1 } }
                ']' -> if (depth == 0) return out
            }
            i++
        }
        return out
    }

    private fun int(obj: String, key: String): Int? =
        Regex("\"" + key + "\"\\s*:\\s*(-?[0-9]+)").find(obj)?.groupValues?.get(1)?.toIntOrNull()

    private fun str(obj: String, key: String): String? {
        val m = Regex("\"" + key + "\"\\s*:\\s*\"((?:[^\"\\\\]|\\\\.)*)\"").find(obj) ?: return null
        return m.groupValues[1].replace("\\\"", "\"").replace("\\\\", "\\")
    }
}
