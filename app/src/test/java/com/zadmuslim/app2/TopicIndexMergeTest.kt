/* © زاد المسلم · 2026 */
package com.zadmuslim.app2

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

/**
 * الدوال الأربعة اللي اتضافت على [TopicIndex] الأصلي (بند الفهرس الموضوعي) — على نفس الأصل المشحون،
 * من غير ما تتلمس الـ٥ تستات الأصلية في `TopicIndexTest`.
 *
 * الأرقام مقيسة من الأصل اللي في الشجرة (٣٠٠ موضوع · ٥٠٦٬٠٠٢ بايت blob · ٣٣٥ مصدرًا موصولًا)،
 * ومكتوبة هنا كوصف مش كتأكيد: الملف بيتولّد من جديد فالأعداد بتتغيّر (النسخة الجديدة عند المالك ٣١٣ موضوعًا).
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [33, 34])
class TopicIndexMergeTest {

    private fun assetText(): String =
        RuntimeEnvironment.getApplication().assets.open(TopicIndex.ASSET).bufferedReader().use { it.readText() }

    @Before
    fun up() {
        val app = RuntimeEnvironment.getApplication()
        KeyHolder.init(app)
        CryptoStore.init(app)
    }

    @Test
    fun loadFromTheShippedTextIsTheSamePathAsLoad() {
        assertTrue("الأصل المشحون لازم يتحمّل", TopicIndex.loadFrom(assetText()))
        assertTrue("عدد الموضوعات لازم يكون بالمئات، طلع ${TopicIndex.topicCount()}", TopicIndex.topicCount() >= 200)
        assertEquals("عدد المواضع", 506002, TopicIndex.postings())
    }

    @Test
    fun topicCountByQueryCountsOnlyMatchingTopics() {
        TopicIndex.loadFrom(assetText())
        assertTrue("«الصبر» لازم يلاقي موضوع", TopicIndex.topicCount("الصبر") >= 1)
        assertEquals("كلمة مش موجودة", 0, TopicIndex.topicCount("ززززززززز"))
    }

    @Test
    fun reachableBooksIsMeasuredFromThePostings() {
        TopicIndex.loadFrom(assetText())
        val books = TopicIndex.reachableBooks()
        assertEquals("مصادر موصولة (كتب + كتب حديث + سور)", 335, books.size)
        assertTrue("فيه كتب", books.isNotEmpty())
    }

    @Test
    fun searchGroupsStaySeparateAndTheCountsMatchTheLists() {
        TopicIndex.loadFrom(assetText())
        val r = TopicIndex.search("الصبر")
        assertEquals("آيات", 27, r.ayatCount)
        assertEquals("أحاديث", 199, r.ahadithCount)
        assertEquals("أبواب", 274, r.abwabCount)
        assertEquals("مجموعة الآيات لوحدها", 0, r.ayat.count { it.group != TopicIndex.G_AYAT })
        assertEquals("مجموعة الأحاديث لوحدها", 0, r.ahadith.count { it.group != TopicIndex.G_AHADITH })
        assertEquals("مجموعة الأبواب لوحدها", 0, r.abwab.count { it.group != TopicIndex.G_ABWAB })
    }

    @Test
    fun firstPassageOpensTheFirstSectionOfARealBook() {
        val books = RuntimeEnvironment.getApplication().assets.open("oi_books.json").bufferedReader().use { it.readText() }
        val lib = Oi.load(books)
        assertNotNull("فهرس المكتبة", lib)
        val direct = lib!!.books.firstOrNull { it.src == "direct" }
        assertNotNull("فيه كتاب direct", direct)
        val p = TopicIndex.firstPassage(direct!!.key, lib, "")
        assertNotNull("أول مقطع", p)
        assertTrue("المقطع فيه نص", p!!.s.text.isNotBlank())
    }
}
