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
 * عقد «النتيجة اللي بتفتح فاضي متظهرش» (طلب المالك ٢٠٢٦-١٢-١٢) + الموضوعات المختارة.
 *
 * الأعداد كلها مشتقة من الأصل المشحون، مش مثبّتة: الفهرس بيتولّد من جديد.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class TopicIndexReadableTest {

    // 2026-12-22 (عيب مقاس): كان بيقرا بـ`AssetIo.open` (الـAssetManager). و`oi_index.js` **مش
    // جوّه الـAPK** — `Integrity.NOT_IN_APK` بيسمّيه ومستثنى بـ`*.js` في `ignoreAssetsPattern`،
    // فالتطبيق ما بيقراهوش من الأصول أصلًا. النتيجة كانت `FileNotFoundException: oi_index.js`
    // في ٣ كلاسات. القراءة من القرص — نفس اللى بتعمله باقى التستات ونفس اللى الكود بيعمله.
    private fun asset(name: String): String = TestPaths.asset(name).readText()

    private var lib: OiLib? = null
    private var oiIdx = ""

    @Before
    fun up() {
        val app = RuntimeEnvironment.getApplication()
        KeyHolder.init(app)
        CryptoStore.init(app)
        assertTrue("الأصل المشحون لازم يتحمّل", TopicIndex.loadFrom(asset(TopicIndex.ASSET)))
        TopicIndex.clearReadableCache()
        lib = Oi.load(asset("oi_books.json"))
        assertNotNull("فهرس المكتبة", lib)
        oiIdx = asset("oi_index.js")
    }

    /** العقد: كل باب معروض ⇒ `firstPassage` بتاعه مش `null`. */
    @Test
    fun everyShownAbwabHitOpensAPassage() {
        var checked = 0
        for (q in listOf("الصبر", "الشرك", "التوبة", "الصلاة", "النكاح")) {
            val r = TopicIndex.searchReadable(q, lib, oiIdx)
            for (h in r.abwab) {
                assertNotNull("نتيجة بلا متن: «${h.book}» عند بحث «$q»", TopicIndex.firstPassage(h.book, lib, oiIdx))
                checked++
            }
        }
        assertTrue("مفيش ولا باب اتقاس — التست بلا قيمة", checked > 0)
    }

    /** العلاقة: عدّاد الأصل = المعروض + المشال. مفيش باب بيضيع في الصمت. */
    @Test
    fun nothingIsDroppedSilently() {
        for (q in listOf("الصبر", "الشرك", "التوبة")) {
            val all = TopicIndex.search(q)
            val f = TopicIndex.searchReadable(q, lib, oiIdx)
            assertEquals(
                "«$q»: الأصل ${all.abwabCount} ≠ معروض ${f.abwabCount} + مشال ${f.droppedAbwab}",
                all.abwabCount, f.abwabCount + f.droppedAbwab,
            )
            assertEquals("عدّاد الأبواب = طول القايمة", f.abwab.size, f.abwabCount)
            assertEquals("الآيات ما اتلمستش", all.ayatCount, f.ayatCount)
            assertEquals("الأحاديث ما اتلمستش", all.ahadithCount, f.ahadithCount)
            assertEquals("بلا فلتر مفيش مشال", 0, all.droppedAbwab)
        }
    }

    /**
     * كاناري بزرع عطل: **بلا مكتبة** كل الأبواب غير مقروءة ⇒ لازم يتشالوا كلهم ويعدّوا في `droppedAbwab`.
     * لو سطر الفلتر اتشال، التست دي بتحمر.
     */
    @Test
    fun canaryWithoutALibraryEveryAbwabHitIsDropped() {
        val all = TopicIndex.search("الصبر")
        assertTrue("لازم يكون فيه أبواب أصلًا، طلع ${all.abwabCount}", all.abwabCount > 0)
        val f = TopicIndex.searchReadable("الصبر", null, "")
        assertEquals("بلا مكتبة: مفيش باب معروض", 0, f.abwabCount)
        assertEquals("بلا مكتبة: كلهم معدودين كمشالين", all.abwabCount, f.droppedAbwab)
    }

    /**
     * كاناري لترتيب العدّاد: **القص على `MAX_SHOWN` بعد الفلتر، مش قبله.**
     * بنشيل أعلى كتاب درجة، والقايمة لازم تفضل مليانة (`MAX_SHOWN`) طول ما فيه مواضع كفاية —
     * لو القص حصل الأول، القايمة كانت هتنقص بعدد مواضع الكتاب المشال.
     */
    @Test
    fun theShownCapIsAppliedAfterTheFilter() {
        var best = ""
        var bestCount = 0
        for (name in TopicIndex.topics()) {
            val n = TopicIndex.search(name).abwabCount
            if (n > bestCount) { bestCount = n; best = name }
        }
        println("READABLE_CAP widest_topic=«$best» abwab=$bestCount cap=${TopicIndex.MAX_SHOWN}")
        if (bestCount <= TopicIndex.MAX_SHOWN) {
            println("READABLE_CAP مش مقيس: مفيش موضوع واحد بيعدّي السقف في الملف المشحون")
            return
        }
        val all = TopicIndex.search(best)
        val top = all.abwab.first().book
        val topHits = all.abwab.count { it.book == top }
        val f = TopicIndex.search(best) { it != top }
        assertEquals("العدّاد بعد الفلتر", bestCount - topHits, f.abwabCount)
        assertEquals("المعروض لازم يفضل على السقف بعد الفلتر", TopicIndex.MAX_SHOWN, f.abwab.size)
        assertTrue("الكتاب المشال لازم يختفي", f.abwab.none { it.book == top })
    }

    /** كل صف مختار ⇒ قسمه موجود في الفهرس، وعنوانه مش فاضي، **ومتنه مشحون**. */
    @Test
    fun everyCuratedRowResolvesToAReadableSection() {
        assertTrue("فيه صفوف مختارة", CuratedTopics.rows.isNotEmpty())
        for (r in CuratedTopics.rows) {
            val pref = r.sectionKey.substringBefore('#')
            val sec = r.sectionKey.substringAfter('#').toIntOrNull()
            assertNotNull("«${r.topic}»: مفتاح مش على شكل pref#sec", sec)
            val book = lib!!.book(pref)
            assertNotNull("«${r.topic}»: الكتاب «$pref» مش في المكتبة", book)
            val p = TopicIndex.firstPassage(book!!.key, lib, oiIdx)
            assertNotNull("«${r.topic}»: الكتاب «$pref» متنّه مش مشحون", p)
            assertTrue("«${r.topic}»: القسم رقم $sec مش موجود", sec!! >= 1)
            assertTrue("«${r.topic}»: عنوان القسم فاضي", r.sectionTitle.isNotBlank())
        }
        assertEquals("٤ مواضيع: ٢ لهم أقسام و٢ مش في المكتبة", 4, CuratedTopics.topics().size)
    }

    /** «مش في المكتبة» بيتقال، مش بيتخفي — وكل موضوع له إما أقسام أو سبب. */
    @Test
    fun everyCuratedTopicIsEitherFoundOrExplained() {
        for (t in CuratedTopics.topics()) {
            val found = CuratedTopics.of(t)
            val miss = CuratedTopics.missingOf(t)
            assertTrue("«$t»: لا أقسام ولا سبب", found.isNotEmpty() || miss != null)
            assertTrue("«$t»: أقسام وسبب في نفس الوقت", !(found.isNotEmpty() && miss != null))
            if (miss != null) assertTrue("«$t»: سبب فاضي", miss.why.isNotBlank())
        }
        assertTrue("بحث «الشرك» لازم يلاقي الموضوع المختار", CuratedTopics.find("الشرك").isNotEmpty())
    }
}
