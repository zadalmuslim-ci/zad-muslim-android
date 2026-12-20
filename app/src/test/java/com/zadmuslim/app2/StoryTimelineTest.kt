/* © زاد المسلم · 2026 */
package com.zadmuslim.app2

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/**
 * قصص القرآن: الأصل المشحون + القارئ.
 *
 * **العدّ من الملف، والتست بيقارن بالمانيفست** — نفس قاعدة `places_all.js`: الثوابت في التست،
 * والتوزيع في ملف بيتحدّث مع البيانات.
 */
class StoryTimelineTest {

    private fun shipped(): String {
        val f = File("src/main/assets/story_timeline_42.js")
        assertTrue("الأصل موجود: " + f.absolutePath, f.exists())
        return f.readText()
    }

    private fun manifest(): Map<String, Int> {
        val f = File("tools/stories_manifest.tsv")
        assertTrue("مانيفست القصص موجود: " + f.absolutePath, f.exists())
        val out = LinkedHashMap<String, Int>()
        for (line in f.readLines()) {
            if (line.isBlank() || line.startsWith("#")) continue
            val p = line.split('\t')
            if (p.size >= 2) p[1].trim().toIntOrNull()?.let { out[p[0].trim()] = it }
        }
        return out
    }

    @Test fun theShippedStoriesAssetKeepsTheDataContract() {
        val topics = StoryData.parse(shipped())
        assertTrue("فيه مواضيع", topics.isNotEmpty())
        assertEquals("مفيش موضوع مكرر", topics.size, topics.map { it.id }.distinct().size)
        assertEquals("كل موضوع ليه عنوان", 0, topics.count { it.title.isBlank() })
        // كل مقطع لازم يقول **ليه** اتصنّف، ومداه سليم.
        for (t in topics) {
            for (e in t.episodes) {
                assertTrue("${t.id}#${e.seq}: سورة سليمة", e.surah in 1..114)
                assertTrue("${t.id}#${e.seq}: مدى سليم", e.from >= 1 && e.to >= e.from)
                assertTrue("${t.id}#${e.seq}: فيه سبب للتصنيف", e.why.isNotBlank())
                assertTrue("${t.id}#${e.seq}: فيه نوع", e.kind.isNotBlank())
            }
            // موضوع بلا مقاطع لازم يقول السبب أو الإحالة — **مش قسم فاضي**.
            if (t.episodes.isEmpty()) {
                assertTrue("${t.id}: بلا مقاطع لازم note أو refs", t.note.isNotBlank() || t.refs.isNotBlank())
            }
        }
    }

    @Test fun theShippedStoriesAssetMatchesItsManifest() {
        val topics = StoryData.parse(shipped())
        val eps = StoryData.episodes(topics)
        val m = manifest()
        assertEquals("مواضيع", m["topics"], topics.size)
        assertEquals("مقاطع", m["episodes"], eps.size)
        assertEquals("سرد", m["narration"], eps.count { it.kind == STORY_KIND_NARRATION })
        assertEquals("ذكر", m["dhikr"], eps.count { it.kind == "ذكر" })
        assertEquals("جدال", m["jidal"], eps.count { it.kind == "جدال" })
        assertEquals("خطاب", m["khitab"], eps.count { it.kind == "خطاب" })
        assertEquals("تكرار", m["tikrar"], eps.count { it.kind == "تكرار" })
        assertEquals("مواضيع بلا مقاطع", m["empty_topics"], topics.count { it.episodes.isEmpty() })
    }

    @Test fun narrationAndTheRestAreCountedOnEpisodesNotTopics() {
        // العدّاد «٨٦ قصة · ٢٥ مش سرد» بيعدّ **مقاطع**، مش مواضيع.
        val topics = listOf(
            StoryTopic("أ", "أ", "نبي", listOf(
                StoryAyah(1, 2, 31, 37, "", STORY_KIND_NARRATION, "سرد"),
                StoryAyah(2, 7, 26, 35, "", "خطاب", "خطاب مش سرد"),
            ), "", ""),
            StoryTopic("ب", "ب", "نبي", listOf(
                StoryAyah(1, 11, 25, 49, "", STORY_KIND_NARRATION, "سرد"),
            ), "", ""),
        )
        assertEquals("٢ سرد · ١ مش سرد", 2 to 1, StoryData.counters(topics))
        assertEquals("موضوعين فيهم سرد", 2, StoryData.storyTopics(topics).size)
        assertEquals("مفيش موضوع بلا سرد", 0, StoryData.otherTopics(topics).size)
    }

    @Test fun aTopicWithOnlyNonNarrationGoesToTheOtherSection() {
        val topics = listOf(
            StoryTopic("أ", "أ", "نبي", listOf(StoryAyah(1, 2, 31, 37, "", STORY_KIND_NARRATION, "سرد")), "", ""),
            StoryTopic("ذو الكفل", "ذو الكفل", "نبي", emptyList(), "إحالة بلا مقاطع", "١٢:٣"),
            StoryTopic("ذكر", "ذكر", "قوم", listOf(StoryAyah(1, 3, 1, 5, "", "ذكر", "ذكر مش سرد")), "", ""),
        )
        val stories = StoryData.storyTopics(topics).map { it.id }
        val others = StoryData.otherTopics(topics).map { it.id }
        assertEquals("القصص", listOf("أ"), stories)
        assertEquals("والباقي", listOf("ذو الكفل", "ذكر"), others)
    }

    @Test fun theParserSurvivesAMissingEpisodesArray() {
        val sample = """{"stories":[{"id":"يعقوب","title":"يعقوب","kind":"نبي","note":"إحالة","refs":"2:132"}]}"""
        val topics = StoryData.parse(sample)
        assertEquals(1, topics.size)
        assertTrue("مفيش مقاطع", topics[0].episodes.isEmpty())
        assertEquals("إحالة", topics[0].note)
        assertEquals("2:132", topics[0].refs)
    }
}
