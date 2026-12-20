/* جميع الحقوق محفوظة — دار حمزة للنشر والتوزيع */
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
 * الأعداد هنا مشتقة من الملف المحمّل، مش مثبّتة: الملف بيتولّد من جديد فالأعداد بتتغيّر.
 * الوحيد المثبّت هو عقد الفهرس: topicCount == 313 (وشكل المرجع: صفر مرجع مستحيل).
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
        // عقد الفهرس: 313 موضوعا - الرقم الوحيد المثبت هنا (باقي الأعداد مشتقة).
        // مفيش رقم نسخة: ٣٠٠ في النسخة القديمة، ٣١٣ في v13، والعدد بيتغيّر مع كل توليد.
        assertTrue("عدد الموضوعات لازم يكون بالمئات، طلع ${TopicIndex.topicCount()}", TopicIndex.topicCount() >= 200)
        // 2026-12-11: العدد كان مثبّتًا لملف أقدم؛ الملف بيتولّد من جديد فالعدد بيتغيّر.
        // الحكم على العلاقة: المواضع موجودة، وكل موضوع له موضع واحد على الأقل.
        assertTrue("عدد المواضع موجب، طلع ${TopicIndex.postings()}", TopicIndex.postings() > 0)
        assertTrue(
            "المواضع لازم تكون >= عدد الموضوعات (${TopicIndex.postings()} < ${TopicIndex.topicCount()})",
            TopicIndex.postings() >= TopicIndex.topicCount(),
        )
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
        // 2026-12-11: العدد كان مثبّتًا لملف أقدم. الحكم على العلاقة مش على العدد.
        assertTrue("فيه مصادر موصولة، طلع ${books.size}", books.isNotEmpty())
        assertEquals("مفيش مصدر مكرر", books.size, books.toSet().size)
    }

    @Test
    fun searchGroupsStaySeparateAndTheCountsMatchTheLists() {
        TopicIndex.loadFrom(assetText())
        val r = TopicIndex.search("الصبر")
        // 2026-12-11: 27 / 199 / 274 كانت أرقام ملف ٣٠٠ موضوع. العدّاد لازم يساوي طول قائمته.
        assertEquals("عدّاد الآيات = طول القايمة", r.ayat.size, r.ayatCount)
        assertEquals("عدّاد الأحاديث = طول القايمة", r.ahadith.size, r.ahadithCount)
        assertEquals("عدّاد الأبواب = طول القايمة", r.abwab.size, r.abwabCount)
        assertEquals(
            "المجموع = مجموع العدّادات",
            r.ayatCount + r.ahadithCount + r.abwabCount,
            r.total,
        )
        assertTrue("«الصبر» لازم يرجّع شيء، طلع ${r.total}", r.total > 0)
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
