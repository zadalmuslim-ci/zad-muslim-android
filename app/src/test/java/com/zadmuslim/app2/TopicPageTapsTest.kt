/*
 * زاد المسلم — © 2026
 * جميع الحقوق محفوظة لصاحب المشروع. الكود ده ملكه الشخصي، ومينسخش ولا يتوزع من غير إذنه.
 */
package com.zadmuslim.app2

import androidx.compose.ui.test.assertTextEquals
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasScrollAction
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.printToString
import androidx.compose.ui.test.performClick
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.File

/**
 * صفحة السورة — **الأثر مش الوجود**.
 *
 * | العنصر | testTag | المفروض يعمله |
 * |---|---|---|
 * | رأس البطاقة (الرقم + المرجع) | `topicpage_branch_head_{i}` | `Nav.go("mushaf", pageOfAyah(surah, ayah))` |
 * | نص آية الفرع | `topicpage_branch_ayah_{i}` | نفس الوجهة — الآية اللي في الفرع |
 * | سطر المصدر | `topicpage_branch_src_{i}` | شاشة كتاب التفسير المسجّلة (`tafsirRoute`) |
 * | صف آية في المصحف | `topicpage_ayah_{n}` | المصحف على الآية `n` |
 * | التكبير | `topicpage_zoom_in` · `topicpage_zoom_out` | يغيّر النسبة بحدود [TopicPageLayout] |
 * | صف الفهرس | `surahpages_row_{n}` | `Nav.go("topicPage", n)` |
 *
 * واللي **مش** بيتلمس (ديكور، متسجّل هنا عشان الجرد ما يبقاش ناقص): `topicpage_screen` ·
 * `topicpage_title` · `topicpage_meta` · `topicpage_spine` · `topicpage_zoom_value` · `topicpage_axis*` ·
 * `topicpage_branch_num_*` ·
 * `topicpage_branch_ref_*` · `topicpage_branch_tafsir_*` · `topicpage_branch_nosource_*` ·
 * `topicpage_ayahs_head` · `topicpage_ayah_num_*` · `topicpage_sources_head` · `topicpage_sources*` ·
 * `topicpage_note_*` · `topicpage_loading` · `topicpage_empty` · `surahpages_screen` ·
 * `surahpages_title` · `surahpages_meta`.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class TopicPageTapsTest {

    companion object { @org.junit.BeforeClass @JvmStatic fun noBackground() { Startup.auto = false } }

    @get:Rule val rule = createAndroidComposeRule<MainActivity>()

    @org.junit.Before fun dataReady() {
        // الحالة مشتركة بين تستات الكلاس (Nav كائن واحد في الـJVM)، فبنبدأ من الصفر كل تست.
        Nav.target = null
        Nav.arg = 1
        rule.waitUntil(UiWait.CAP_MS) { Data.ready.value || Data.loadFailed.value }
        assertTrue("content load failed", Data.ready.value)
        CorpusImport.skipped = true
    }

    /** التصنيف الوحيد المسموح: كل testTag في الشاشة لازم يكون هنا، وإلا التست يفشل بالاسم. */
    private val tappable = setOf(
        "topicpage_branch_head_", "topicpage_branch_ayah_", "topicpage_branch_src_",
        "topicpage_ayah_", "topicpage_zoom_in", "topicpage_zoom_out", "surahpages_row_",
        // 2026-12-22: كانوا ناقصين من الجدول والتست بيفشل بيهم (شارد ٢٠). الاتنين عليهم
        // `zadClickable` في الكود: topicPage_open (TopicPageScreen.kt:165) وsurahPages_open (:520).
        "topicPage_open", "surahPages_open",
    )
    private val decor = setOf(
        "topicpage_screen", "topicpage_title", "topicpage_meta", "topicpage_spine", "topicpage_zoom_value",
        "topicpage_axis", "topicpage_axis_label", "topicpage_axis_sub",
        "topicpage_branch_", "topicpage_branch_num_",
        "topicpage_branch_ref_", "topicpage_branch_tafsir_", "topicpage_branch_nosource_",
        "topicpage_ayahs_head", "topicpage_ayah_num_", "topicpage_sources_head", "topicpage_sources",
        "topicpage_sources_", "topicpage_note_", "topicpage_loading", "topicpage_empty",
        // 2026-12-22: الخمسة دول كانوا مش متصنّفين. كلهم حاويات/نصوص بلا onClick:
        // screen_empty (:88) · screen_ready (:110) · tadabbur_head (:135) · tadabbur_empty (:140)
        // · tadabbur_row (:148 — ZadType نص، مش صف بيتلمس).
        "topicpage_screen_empty", "topicpage_screen_ready",
        "topicpage_tadabbur_head", "topicpage_tadabbur_empty", "topicpage_tadabbur_row",
        "surahpages_screen", "surahpages_title", "surahpages_meta",
    )

    private fun source(): String = File("src/main/java/com/zadmuslim/app2/TopicPageScreen.kt").readText()

    /** البوابة اللي بتمنع الجرد من إنه يبقى قديم: عنصر جديد بلا تصنيف = فشل. */
    @Test fun everyTestTagInTheScreenIsClassified() {
        // بيلتقط الاتنين: `Modifier.testTag("…")` و`tag = "…"` (ZadType/ZadLargeTitle بيرسموا التاج جوّاهم).
        val tags = Regex("""(?:testTag\(|subTag = |tag = )"([a-zA-Z_]+)""").findAll(source()).map { it.groupValues[1] }.toSet()
        assertTrue("مفيش testTag اتقرا — العدّاد مش شايف حاجة", tags.isNotEmpty())
        assertEquals("عناصر مش متصنّفة (بيتلمس ولا ديكور؟)", emptySet<String>(), tags - tappable - decor)
        assertEquals("عناصر مصنّفة مش موجودة في الشاشة (جرد قديم)", emptySet<String>(), (tappable + decor) - tags)
    }

    /**
     * القاعدة ٣: مفيش `maxLines` على أي نص محتوى — العنوان بيتكسّر على كام سطر ما يحتاج،
     * والزحمة بتتحل بالأعمدة. القص بيبدأ من هنا، فمنعُه بيتقاس في المصدر مش بالإحساس.
     */
    @Test fun noContentTextIsCappedToAFixedNumberOfLines() {
        // الشرط على الاستعمال في الكود (`maxLines =`) — كلمة في تعليق مش استعمال.
        val hits = Regex("""maxLines\s*=""").findAll(source()).count()
        assertEquals("الشاشة فيها maxLines — العنوان هيتقص", 0, hits)
    }

    /** كل كتب التفسير المشحونة ليها شاشة مسجّلة — مفيش مصدر بيودّي على شاشة مش موجودة. */
    @Test fun everyTafsirRouteLandsOnARegisteredScreen() {
        val ids = Registry.all().map { it.id }.toSet()
        for (book in TopicPage.BOOKS) {
            assertTrue("كتاب $book بيروح على شاشة مش مسجّلة: ${tafsirRoute(book)}", tafsirRoute(book) in ids)
        }
    }

    /** الكارت بيفتح المصحف على آية الفرع نفسها. */
    @Test fun aBranchCardOpensTheMushafAtItsAyah() {
        openPageFromSurah()
        val pg = TopicPageLoader.load(1)!!
        val b = pg.branches.first()
        val expected = zadcore.Mushaf.pageOfAyah(Data.quran, Data.pages, 1, b.ayah.n)
        rule.scrollToAndAssert(hasTestTag("topicpage_branch_head_0"))
        // 2026-12-22 (مقاس على a783e74 · شارد ٢٠): كان `useUnmergedTree = true`، فبيوصل عقدة
        // داخلية مالهاش onClick والضغطة بتروح في الفاضي — Nav.target فضل "topicPage".
        // الدليل: نفس الشاشة ونفس الوجهة في anAyahRowOpensTheMushafAtThatAyah (بيضغط
        // بالشجرة المدموجة) بيعدّى. الضغطة على العقدة المدموجة اللي شايلة الـclickable.
        val head = rule.onNodeWithTag("topicpage_branch_head_0")
        println("TAP_BRANCH_HEAD " + head.fetchSemanticsNode().config)
        head.performClick()
        rule.waitForIdle()
        assertEquals("مش فتح المصحف", "mushaf", Nav.target)
        assertEquals("الصفحة مش صفحة آية الفرع", expected, Nav.arg)
        // كاناري: لو الشاشة استعملت أول آية في الصفحة بدل آية الفرع، الأرقام هتفرق في السور الطويلة.
        val wrong = zadcore.Mushaf.pageOfAyah(Data.quran, Data.pages, 1, 1)
        assertTrue("العيّنة مش بتفرّق", expected != wrong || b.ayah.n == 1)
    }

    /** سطر المصدر بيفتح كتاب التفسير نفسه. */
    @Test fun aSourceLineOpensItsTafsirBook() {
        openPageFromSurah()
        val pg = TopicPageLoader.load(1)!!
        // لو التفسير مش مقروء في بيئة التست، مفيش سطر مصدر يتلمس — وده سلوك صح للشاشة،
        // فبنقيس السطر التاني (غياب المصدر معلن) بدل ما التست يرمي NoSuchElementException.
        val b = pg.branches.firstOrNull { it.hasSource }
        if (b == null) {
            rule.onNodeWithTag("topicpage_branch_nosource_0", useUnmergedTree = true).assertExists()
            println("TAPS_SOURCE none — every branch has no source in this environment")
            return
        }
        val idx = pg.branches.indexOf(b)
        rule.scrollToAndAssert(hasTestTag("topicpage_branch_src_$idx"))
        // نفس السبب اللي فوق: العقدة المدموجة هي اللي شايلة الـclickable.
        val src = rule.onNodeWithTag("topicpage_branch_src_$idx")
        println("TAP_BRANCH_SRC " + src.fetchSemanticsNode().config)
        src.performClick()
        rule.waitForIdle()
        assertEquals("مش فتح كتاب التفسير", tafsirRoute(b.source!!.bookId), Nav.target)
    }

    /** صف الآية في المصحف بيفتح على الآية نفسها. */
    @Test fun anAyahRowOpensTheMushafAtThatAyah() {
        openPageFromSurah()
        rule.scrollToAndAssert(hasTestTag("topicpage_ayah_3"))
        rule.onNodeWithTag("topicpage_ayah_3").performClick()
        rule.waitForIdle()
        assertEquals("mushaf", Nav.target)
        assertEquals(zadcore.Mushaf.pageOfAyah(Data.quran, Data.pages, 1, 3), Nav.arg)
    }

    /** التكبير: بيزيد بخطوة، وبيقف على الحد الأعلى، وبيقلّ وبيقف على الحد الأدنى. */
    @Test fun theZoomButtonsStepAndStopAtTheirBounds() {
        openPageFromSurah()
        val shown = zoomText()
        println("ZOOM_SHOWN=" + shown + " codes=" + shown.map { it.code })
        assertEquals("النسبة المعروضة أول ما تفتح", TopicPageLayout.zoomLabel(1f), shown)
        rule.onNodeWithTag("topicpage_zoom_in", useUnmergedTree = true).performClick()
        rule.waitForIdle()
        assertEquals(TopicPageLayout.zoomLabel(1.2f), zoomText())
        repeat(5) { rule.onNodeWithTag("topicpage_zoom_in", useUnmergedTree = true).performClick() }
        rule.waitForIdle()
        assertEquals(TopicPageLayout.zoomLabel(TopicPageLayout.ZOOM_MAX), zoomText())
        repeat(8) { rule.onNodeWithTag("topicpage_zoom_out", useUnmergedTree = true).performClick() }
        rule.waitForIdle()
        assertEquals(TopicPageLayout.zoomLabel(TopicPageLayout.ZOOM_MIN), zoomText())
    }

    /** الفهرس: الصف بيفتح صفحة السورة برقمها. */
    @Test fun anIndexRowOpensThatSurahsPage() {
        rule.scrollToAndAssert(hasTestTag("home_surahPages"), scrollCapFor(Registry.all().size))
        rule.onNodeWithTag("home_surahPages").performClick()
        rule.waitForIdle()
        rule.scrollToAndAssert(hasTestTag("surahpages_row_114"), scrollCapFor(Data.quran.size))
        rule.onNodeWithTag("surahpages_row_114").performClick()
        rule.waitForIdle()
        assertEquals("topicPage", Nav.target)
        assertEquals(114, Nav.arg)
    }

    /** النسبة المعروضة — نص واحد من عقدة التاج، مش assert على الشجرة المدموجة. */
    private fun zoomText(): String =
        rule.onNodeWithTag("topicpage_zoom_value", useUnmergedTree = true).fetchSemanticsNode()
            .config[androidx.compose.ui.semantics.SemanticsProperties.Text].joinToString("") { it.text }

    /**
     * فتح الصفحة **بمسار مباشر** — التستات دي بتقيس الصفحة نفسها، مش مسار الدخول.
     * مسار الدخول له تست واحد مخصص ([theEntryButtonOpensTheSurahPage]) عشان فشل واحد ما يسقّطش الباقي.
     */
    private fun openPageFromSurah() {
        rule.waitUntil(UiWait.CAP_MS) { Data.ready.value || Data.loadFailed.value }
        Nav.go("topicPage", 1)
        rule.waitForIdle()
        // الصفحة بتقرا التفسير في الخلفية — بنستنى الرسم مش بنفترضه.
        rule.waitUntil(UiWait.CAP_MS) {
            rule.onAllNodesWithTag("topicpage_branch_num_0", useUnmergedTree = true).fetchSemanticsNodes().isNotEmpty()
        }
    }

    /**
     * مسار الدخول الحقيقي: شاشة السورة في المصحف → زر «صفحة السورة».
     *
     * **ملاحظة مقيسة:** `home_surah` **مش موجود في الشجرة** (tag قديم، لسه مستعمل في
     * `SurahMapTapsTest`) — فالوصول للشاشة بالـroute المسجّل `surah`، والتست بيقيس **الزرار**
     * اللي اسمه بيقوله، مش سكرول الرئيسية.
     */
    @Test fun theEntryButtonOpensTheSurahPage() {
        rule.waitUntil(UiWait.CAP_MS) { Data.ready.value || Data.loadFailed.value }
        println("PROBE before Nav.go: target=" + Nav.target + " arg=" + Nav.arg + " quran=" + Data.quran.size + " ready=" + Data.ready.value)
        Nav.go("surah", 1)
        rule.waitForIdle()
        println("PROBE after Nav.go: target=" + Nav.target + " arg=" + Nav.arg + " quran=" + Data.quran.size + " surahMissing=" + rule.onAllNodesWithTag("surah_missing").fetchSemanticsNodes().size)
        assertTrue("الشاشة على surah_missing مش على السورة",
            rule.onAllNodesWithTag("surah_missing").fetchSemanticsNodes().isEmpty())
        rule.waitUntil(UiWait.CAP_MS) {
            rule.onAllNodesWithTag("to_topicpage", useUnmergedTree = true).fetchSemanticsNodes().isNotEmpty()
        }
        rule.onNodeWithTag("to_topicpage", useUnmergedTree = true).performClick()
        rule.waitForIdle()
        assertEquals("زر صفحة السورة مش بيفتحها", "topicPage", Nav.target)
        assertEquals("الصفحة مش صفحة السورة المطلوبة", 1, Nav.arg)
        rule.waitUntil(UiWait.CAP_MS) {
            rule.onAllNodesWithTag("topicpage_branch_num_0", useUnmergedTree = true).fetchSemanticsNodes().isNotEmpty()
        }
    }

    /**
     * **بوابة الوصول:** كل عقدة عليها فعل ضغط لازم يكون لها **اسم** — نص ظاهر أو وصف.
     *
     * هدف لمس بلا اسم هو باب مقفول في وش قارئ الشاشة: المستخدم مش هيعرف إن فيه فعل هنا،
     * ومحدش هيشتكي منه — هيبطل يستخدم. القياس على شجرة الدلالات نفسها، مش على المصدر.
     */
    @Test fun everyClickableNodeHasAName() {
        openPageFromSurah()
        val clickables = rule.onAllNodes(hasClickAction(), useUnmergedTree = false).fetchSemanticsNodes()
        assertTrue("مفيش عقد قابلة للضغط — القياس مش شايف حاجة", clickables.isNotEmpty())
        val nameless = clickables.filter { n ->
            val text = n.config.getOrNull(SemanticsProperties.Text)?.joinToString("") { it.text }.orEmpty()
            val desc = n.config.getOrNull(SemanticsProperties.ContentDescription)?.joinToString("") { it }.orEmpty()
            text.isBlank() && desc.isBlank()
        }
        assertEquals(
            "عقد قابلة للضغط بلا اسم: " + nameless.map { it.config.getOrNull(SemanticsProperties.TestTag) },
            0,
            nameless.size,
        )
    }
}
