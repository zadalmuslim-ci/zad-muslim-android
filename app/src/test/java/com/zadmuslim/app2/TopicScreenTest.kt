/* جميع الحقوق محفوظة — دار حمزة للنشر والتوزيع */
/* © زاد المسلم · 2026 */
package com.zadmuslim.app2

import java.io.File
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 2026-12-11: نصف الموديل من تست شاشة الفهرس الموضوعي (`topics`).
 *
 * الشاشة بتقرا من `TopicIndex` — والملف `topic_index.js` بيتغيّر (٣٠٠ → ٣١٩ موضوع)، فمفيش رقم ثابت هنا:
 * عدد الموضوعات من `topicCount()`، والاستعلام من **أول موضوع في الملف نفسه**، مش اسم مكتوب في التست.
 *
 * النصف التاني (الواجهة والتاجّات) في `UiTest.topicsShowsThreeGroupsAndCountFromTheModel` — وده مكانه
 * لأن `G79` بتقرا أسماء التستات من `UiTest.kt` بالاسم.
 */
class TopicScreenTest {

    private fun assetFile() = TestPaths.asset(TopicIndex.ASSET)

    private fun loadModel(): Boolean = TopicIndex.load { p ->
        runCatching { File(TestPaths.asset(p).path).readText() }.getOrNull()
    }

    /** أول موضوع مكتوب في الملف نفسه — مش اسم ثابت هنا. */
    private fun firstTopicFromFile(): String? {
        val js = runCatching { assetFile().readText() }.getOrNull() ?: return null
        return Regex("\"t\":\\s*\\[\\s*\"([^\"]+)\"").find(js)?.groupValues?.get(1)
    }

    @Test fun modelSplitsIntoThreeGroupsWithTheirOwnCounters() {
        if (!Unmeasured.gate("TopicScreenTest.model", assetFile(), "topic_index.js مش في الشجرة")) return
        assertTrue("الفهرس لازم يتحمّل من الملف المشحون", loadModel())
        val count = TopicIndex.topicCount()
        assertTrue("عدد الموضوعات لازم يكون موجب، وطلع $count", count > 0)
        val first = firstTopicFromFile()
        assertTrue("مش لاقي أول موضوع في topic_index.js", first != null)
        val r = TopicIndex.search(first!!)
        assertFalse("الموضوع الأول في الملف لازم يرجّع نتائج", r.empty)
        assertTrue("المجموع = مجموع العدادات", r.total == r.ayatCount + r.ahadithCount + r.abwabCount)
        assertTrue("كل آية في مجموعة الآيات", r.ayat.all { it.group == TopicIndex.G_AYAT })
        assertTrue("كل حديث في مجموعة الأحاديث", r.ahadith.all { it.group == TopicIndex.G_AHADITH })
        assertTrue("كل باب في مجموعة الأبواب", r.abwab.all { it.group == TopicIndex.G_ABWAB })
        assertTrue("بحث مفيش له موضوع = فاضي", TopicIndex.search("زززززززززززز").empty)
    }
}
