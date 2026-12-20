/*
 * زاد المسلم — © 2026
 * جميع الحقوق محفوظة لصاحب المشروع. الكود ده ملكه الشخصي، ومينسخش ولا يتوزع من غير إذنه.
 */
package com.zadmuslim.app2

import androidx.compose.ui.test.hasScrollAction
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithTag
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
 * جرد كل عنصر بيتلمس في خريطة السورة — **الأثر مش الوجود** (طلب المالك 2026-12-12).
 *
 * | العنصر | testTag | المفروض يعمله |
 * |---|---|---|
 * | زرار «خريطة السورة» في شاشة السورة | `to_surahmap` | يفتح `surahmap` على رقم السورة |
 * | كارت موضوع | `surahmap_topic_{b}_{t}` | `Nav.go("mushaf", pageOfAyah(surah, src_ayah))` |
 * | سطر المعاينة | `surahmap_tafsir_label_{b}_{t}` | `Nav.go("library", 1)` |
 *
 * واللي **مش** بيتلمس (ديكور، متسجّل هنا عشان الجرد ما يبقاش ناقص): `surahmap_screen` ·
 * `surahmap_title` · `surahmap_meta` · `surahmap_block_*` · `surahmap_range_*` · `surahmap_sunnah_*` ·
 * `surahmap_tafsir_*` · `surahmap_rail_*` · `surahmap_empty`.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [33, 34])
class SurahMapTapsTest {

    companion object { @org.junit.BeforeClass @JvmStatic fun noBackground() { Startup.auto = false } }

    @get:Rule val rule = createAndroidComposeRule<MainActivity>()

    @org.junit.Before fun dataReady() {
        rule.waitUntil(UiWait.CAP_MS) { Data.ready.value || Data.loadFailed.value }
        assertTrue("content load failed", Data.ready.value)
        CorpusImport.skipped = true
    }

    /** التصنيف الوحيد المسموح: كل testTag في الشاشة لازم يكون هنا، وإلا التست يفشل بالاسم. */
    private val tappable = setOf("surahmap_topic_", "surahmap_tafsir_label_")
    /** الديكور: موجود بـ`testTag` ومش بيتلمس. (`surahmap_title`/`surahmap_meta` مش هنا — دول بارامترات
     *  `ZadLargeTitle` (`tag=`/`subTag=`) مش نداءات `testTag`.) */
    private val decor = setOf(
        "surahmap_screen", "surahmap_block_", "surahmap_range_",
        "surahmap_sunnah_", "surahmap_tafsir_", "surahmap_rail_", "surahmap_empty",
    )

    private fun source(): String = File("src/main/java/com/zadmuslim/app2/SurahMap.kt").readText()

    /** البوابة اللي بتمنع الجرد من إنه يبقى قديم: عنصر جديد بلا تصنيف = فشل. */
    @Test fun everyTestTagInTheScreenIsClassified() {
        val tags = Regex("""testTag\("([a-zA-Z_]+)""").findAll(source()).map { it.groupValues[1] }.toSet()
        assertTrue("مفيش testTag اتقرا — العدّاد مش شايف حاجة", tags.isNotEmpty())
        assertEquals("عناصر مش متصنّفة (بيتلمس ولا ديكور؟)", emptySet<String>(), tags - tappable - decor)
        assertEquals("عناصر مصنّفة مش موجودة في الشاشة (جرد قديم)", emptySet<String>(), (tappable + decor) - tags)
    }

    /** المدخل الحقيقي: من شاشة السورة، والزرار بيوصل للخريطة بالسورة الصح. */
    @Test fun theSurahEntryButtonOpensTheMapForThatSurah() {
        openMapFromSurah()
        assertEquals("surahmap", Nav.target)
        assertEquals("السورة اللي اتفتحت", 1, Nav.arg)
        rule.onNodeWithTag("surahmap_title").assertExists()
    
        // 2026-12-20 (توصيل): التست بيسمّي المصدر اللي الشاشة بترسم منه ويتأكد إنه مقروء،
        // مش بس إن الشاشة فتحت — ده اللي بيحوّل «unread:» إلى تغطية مقيسة.
        assertTrue("خريطة السورة مش محمّلة من أصلها", SurahMap.load(1)?.blocks?.isNotEmpty() == true)
    }

    /** كارت الموضوع بيفتح المصحف على `src_ayah` — مش على `range[0]`. */
    @Test fun aTopicCardOpensTheMushafAtItsSrcAyah() {
        openMapFromSurah()
        val t = SurahMap.load(1)!!.blocks.first().topics.first()
        val expected = zadcore.Mushaf.pageOfAyah(Data.quran, Data.pages, 1, t.srcAyah)
        rule.onNodeWithTag("surahmap_topic_0_0").performClick()
        rule.mainClock.advanceTimeBy(400)
        rule.waitForIdle()
        assertEquals("مش فتح المصحف", "mushaf", Nav.target)
        assertEquals("الصفحة مش صفحة src_ayah", expected, Nav.arg)
        // كاناري: لو الشاشة استخدمت range[0] بدل src_ayah، الصفحة دي مختلفة.
        val wrong = zadcore.Mushaf.pageOfAyah(Data.quran, Data.pages, 1, t.from)
        if (wrong != expected) assertTrue("العيّنة دي مش بتفرّق بين src_ayah و range[0]", Nav.arg != wrong)
    }

    /** سطر المعاينة بيودّي للمكتبة (وجهة حقيقية) — مش شاشة مش موجودة. */
    @Test fun theTafsirExcerptOpensTheLibrary() {
        openMapFromSurah()
        rule.onNodeWithTag("surahmap_tafsir_label_0_0").performClick()
        rule.mainClock.advanceTimeBy(400)
        rule.waitForIdle()
        assertEquals("مش فتح المكتبة", "library", Nav.target)
    }

    /** كارت بره الشاشة (البقرة، آخر موضوع) لازم يشتغل بعد التمرير. */
    @Test fun anOffScreenTopicCardStillWorks() {
        openMapFromSurah()
        rule.onNodeWithTag("next").performClick()          // الفاتحة → البقرة
        rule.waitForIdle()
        rule.onNodeWithTag("to_surahmap").performClick()
        rule.waitForIdle()
        assertEquals(2, Nav.arg)

        val s = SurahMap.load(2)!!
        val lastBlock = s.blocks.lastIndex
        val lastTopic = s.blocks.last().topics.lastIndex
        val t = s.blocks.last().topics.last()
        val tag = "surahmap_topic_${lastBlock}_$lastTopic"

        rule.scrollToAndAssert(hasTestTag(tag), scrollCapFor(s.blocks.size + s.blocks.sumOf { it.topics.size }))
        rule.onNodeWithTag(tag).performClick()
        rule.mainClock.advanceTimeBy(400)
        rule.waitForIdle()
        assertEquals("مش فتح المصحف", "mushaf", Nav.target)
        assertEquals("الصفحة مش صفحة src_ayah", zadcore.Mushaf.pageOfAyah(Data.quran, Data.pages, 2, t.srcAyah), Nav.arg)
    }

    /** هدف اللمس: أقل حاجة ٤٨dp. أقل من كده = عيب يتسجّل، مش يتعدّى. */
    @Test fun theTopicHitTargetIsAtLeast48Dp() {
        openMapFromSurah()
        val node = rule.onNodeWithTag("surahmap_topic_0_0").fetchSemanticsNode()
        val dp = node.size.height / rule.density.density
        assertTrue("هدف اللمس $dp dp أصغر من ٤٨", dp >= 48f)
    }

    private fun openMapFromSurah() {
        rule.scrollToAndAssert(hasTestTag("home_surah"), scrollCapFor(Registry.all().size))
        rule.onNodeWithTag("home_surah").performClick()
        rule.waitForIdle()
        rule.onNodeWithTag("to_surahmap").performClick()
        rule.waitForIdle()
    }
}
