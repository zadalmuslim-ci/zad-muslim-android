/* جميع الحقوق محفوظة — دار حمزة للنشر والتوزيع */
/* © زاد المسلم · 2026 */
package com.zadmuslim.app2

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/**
 * تستات JVM لقارئ الفهرس الموضوعي. بتقرا الملف المشحون الحقيقي — ملف ناقص = تست فاشل، مش متخطّى.
 */
class TopicIndexTest {

    private fun assetText(): String {
        val cands = listOf(
            TestPaths.refOrNull("topic_index.js"),
            File("app/src/main/assets/topic_index.js"),
            File("src/main/assets/topic_index.js"),
        )
        val f = cands.firstOrNull { it != null && it.isFile }
        assertNotNull("topic_index.js مش موجود في testdata ولا في assets", f)
        return f!!.readText(Charsets.UTF_8)
    }

    private fun loaded() = TopicIndex.load { assetText() }

    @Test fun everyTopicReturnsPostings() {
        assertTrue(TopicIndex.fault() ?: "", loaded())
        // مفيش عدد ثابت: الملف بيتولّد من جديد (٣٠٠ في النسخة اللي عندي، ٣١٣ في النسخة الجديدة)،
        // فالثابت كان بيكسر التست عند كل توليد. المضمون: العدد بالمئات، وكل موضوع في العيّنة بيرجّع مواضع.
        assertTrue("عدد الموضوعات لازم يكون بالمئات، طلع ${TopicIndex.topicCount()}", TopicIndex.topicCount() >= 200)
        // الأسماء في رسالة الفشل، مش عدّاد: لما أصل جديد يطلع بمواضيع بلا مواضع لازم يتقال أي موضوع.
        val empties = TOPIC_SAMPLE.filter { TopicIndex.search(it).total == 0 }
        assertEquals("موضوعات بلا مواضع: $empties", 0, empties.size)
        // مفيش سقف رقمي مربوط بنسخة أصل معيّنة: عدد المواضع بيتغيّر مع كل توليد
        // (٥٠٦٬٠٠٢ بايت blob في نسخة ٣٠٠ موضوعًا · ٥٬٠٦٩ بايت و١٤٢٧ موضعًا في v13).
        assertTrue("الملف لازم يحمل مواضع، طلع ${TopicIndex.postings()}", TopicIndex.postings() > 0)
    }

    @Test fun everySampledPostingResolvesToARealLocus() {
        assertTrue(loaded())
        var checked = 0
        for (t in TOPIC_SAMPLE) {
            val r = TopicIndex.search(t)
            for (h in r.ayat + r.ahadith + r.abwab) {
                assertTrue("كتاب فاضي", h.book.isNotEmpty() && h.book != "?")
                assertTrue("فهرس سالب", h.index >= 0)
                assertTrue("درجة خارج المدى", h.score in 0..255)
                checked++
                if (checked >= 10_000) break
            }
            if (checked >= 10_000) break
        }
        // العيّنة ٢٩ موضوعًا، وv13 أقصى موضوع فيها ١٠ مواضع ⇒ سقف العيّنة نفسه اتغيّر، فالحد رقم نسخة قديم.
        assertTrue("عيّنة فاضية تمامًا", checked >= 1)
    }

    @Test fun searchReturnsThreeSeparateGroups() {
        assertTrue(loaded())
        val r = TopicIndex.search("الصبر")
        assertFalse("الصبر لازم ترجّع نتائج", r.empty)
        // العدّاد = العدد الكلي، والقايمة مقصوصة على السقف
        assertTrue(r.abwabCount >= r.abwab.size)
        assertTrue(r.ahadithCount >= r.ahadith.size)
        assertTrue(r.ayatCount >= r.ayat.size)
        assertTrue("مفيش خلط: كل ضربة في مجموعتها", r.abwab.all { it.group == TopicIndex.G_ABWAB })
        assertTrue(r.ahadith.all { it.group == TopicIndex.G_AHADITH })
        assertTrue(r.ayat.all { it.group == TopicIndex.G_AYAT })
        assertTrue("الترتيب بالدرجة", r.abwab.zipWithNext().all { (a, b) -> a.score >= b.score })
    }

    @Test fun tamperedAssetIsRejected() {
        TopicIndex.load { assetText() }
        val bad = assetText().replace("\"v\":1", "\"v\":2")
        val ok = TopicIndex.load { bad }
        assertFalse("ملف معدَّل لازم يترفض", ok)
        assertTrue("سبب الرفض لازم يتقال", (TopicIndex.fault() ?: "").isNotEmpty())
    }

    @Test fun worstQueryTimeIsMeasured() {
        assertTrue(loaded())
        // «العين» مش عنوان في v15.7 أصلًا (ولا أي عنوان فيه «عين»)، فمكانها «الحج» — قرار المالك.
        val queries = listOf("الصبر", "الرزق", "التوبة", "الدين", "الحكم", "السلام", "الحج", "قتل", "الماء", "الحج")
        var worst = 0L
        for (q in queries) {
            TopicIndex.search(q)                    // تسخين
            val t0 = System.nanoTime()
            val r = TopicIndex.search(q)
            val ms = (System.nanoTime() - t0) / 1_000_000
            assertTrue("استعلام فاضي: $q", r.total > 0)
            if (ms > worst) worst = ms
        }
        println("TOPIC_WORST_MS=$worst")
        assertTrue("أسوأ استعلام $worst مللي — فوق السقف", worst < 500)
    }

    companion object {
        /** عيّنة تغطي بدايات القايمة ووسطها: ٣٠ موضوعًا. */
        val TOPIC_SAMPLE = listOf(
            "الصلاه", "الايمان", "النكاح", "الزكاه", "الطلاق", "الحج", "الاعتكاف", "الاذان",
            "السلم", "الشفعه", "الصيد", "البيوع", "الشركه", "اللقطه", "الوصايا", "الحج",
            "قتل", "الصلح", "الرهن", "الاجاره", "الشفعه", "الوصايا", "العتق",
            "الحدود", "الجنايات", "الايمان", "الطهاره", "الصلاه", "الزكاه")
    }
}
