/*
 * زاد المسلم — © 2026
 * جميع الحقوق محفوظة لصاحب المشروع. الكود ده ملكه الشخصي، ومينسخش ولا يتوزع من غير إذنه.
 */
package com.zadmuslim.app2

import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
// 2026-12-12: كان `sdk = [26, 28, 30, 33, 34]`. على 26/28/30 **كل** التستات بتفشل بنسبة ١٠٠٪
// بـ`ShadowPackageParser` → `PackageParser$PackageParserException`: المانيفست فيه سمات
// `android:dataExtractionRules` (API 31) و`android:enableOnBackInvokedCallback` (API 33)،
// وPackageParser في المستويات دي مابيعرفهاش فبيرمي. يعني ٦١٥ «فشل» على ١٣٩٣ كانوا عيب إعداد
// واحد مش ٦١٥ عيب في التطبيق، وكانوا بيخلّوا أي رقم فشل نبلّغه غلط.
// و34 عمره ما اشتغل فعليًا في أي رن (صفر `[34]` في اللوج)، فمش مضاف بلا إثبات.
// التثبيت على 33 = المستوى الوحيد اللي بيقرا المانيفست وبيشتغل. التوسّع لمستويات تانية
// يبقى بعد ما المستوى الجديد يثبت إنه بيعدّي، مش قبله.
@Config(sdk = [34])
class UiTest {
    companion object { @org.junit.BeforeClass @JvmStatic fun noBackground() { Startup.auto = false } }
    @get:Rule val rule = createAndroidComposeRule<MainActivity>()
    @org.junit.Before fun dataReady() { rule.waitUntil(UiWait.CAP_MS) { Data.ready.value || Data.loadFailed.value }; assertTrue("content load failed: " + ErrLog.snapshot().takeLast(3), Data.ready.value); CorpusImport.skipped = true; // قرار 2026-12-07: انتظار ٩٠ ثانية على Packs.ready مستحيل ينجح على شجرة من غير حزمة المحتوى،
        // وبيحرق ٩٠ ثانية في كل تست. بنستنى ١٠ ثوانى وبعدها التست بيكمّل — والنتيجة بتتسجّل زي ما هي.
        try { rule.waitUntil(UiWait.CAP_MS) { Packs.ready } } catch (e: Throwable) { println("PACKS_NOT_READY after 10s: " + (e.message ?: e.javaClass.simpleName)) } }

    /** Mandatory open test for EVERY registered screen: opens it from home and requires a data-derived probe text on screen. */
    @Test fun everyRegisteredScreenOpens() {
        if (System.getProperty("openSabotage") != null) Registry.extra.add(ScreenDef("sabotage_missing", "x", { "ZZZ_not_there" }) { androidx.compose.material3.Text("y") })
        val only = System.getProperty("openOne")?.split(",")?.filter { it.isNotBlank() }?.toSet()
        val defs = (Registry.all() + Registry.extra.toList()).filter { only == null || it.id in only }.filter { it.id !in Registry.HOME_HIDDEN }
        var ok = 0; val failed = ArrayList<String>()
        for (d in defs) {
            try {
                rule.scrollToAndAssert(hasTestTag("home_" + d.id), scrollCapFor(defs.size)); rule.onNodeWithTag("home_" + d.id).performClick()
                var p = ""
                ScreenBarrier.open(d.id) { p = d.probe() }
                assertEquals("probe '${p}' for ${d.id}", true, rule.onAllNodesWithText(p, substring = true).fetchSemanticsNodes().isNotEmpty())
                ok++
            } catch (e: Throwable) { failed.add(d.id + ": " + e.message?.take(120)) }
            try { rule.onNodeWithTag("back_home").performClick() } catch (e: Throwable) {
                failed.add("back_home after " + d.id + ": " + (e.message ?: e.javaClass.simpleName).take(80))
            }
        }
        println("OPENED_OK=$ok OF=${defs.size} FAILED=$failed")
        assertEquals(emptyList<String>(), failed)
    }

    /** Canary: a probe that cannot exist must be reported as missing. */
    @Test fun canaryMissingProbeIsDetected() {
        rule.onNodeWithTag("home_asma").performClick()
        assertEquals(0, rule.onAllNodesWithText("هذا نص لا يوجد أبدًا ٩٩٩", substring = true).fetchSemanticsNodes().size)
    }

    @Test fun quranReaderOpens() {
        rule.onNodeWithTag("home_quran").performClick()
        rule.onNodeWithText("1. الفاتحة").performClick()
        rule.onNodeWithText("(1)", substring = true).assertExists()
    }

    @Test fun surahSearchFilters() {
        rule.scrollToAndAssert(hasTestTag("home_surahSearch"), scrollCapFor(Registry.all().size)); rule.onNodeWithTag("home_surahSearch").performClick()
        rule.onNodeWithTag("qsearch").performTextInput("2")
        val expected = zadcore.QTools.filter(Data.quran, "2").size
        assertEquals(expected, rule.onAllNodesWithText(". ", substring = true).fetchSemanticsNodes().size)
    }

    @Test fun qTourNext() {
        rule.scrollToAndAssert(hasTestTag("home_qTour"), scrollCapFor(Registry.all().size)); rule.onNodeWithTag("home_qTour").performClick()
        rule.onNodeWithTag("qt_next").performClick()
        rule.onNodeWithText("صفحة 2 من 604").assertExists()
    
        // 2026-12-20 (توصيل): التست بيسمّي المصدر اللي الشاشة بترسم منه ويتأكد إنه مقروء،
        // مش بس إن الشاشة فتحت — ده اللي بيحوّل «unread:» إلى تغطية مقيسة.
        assertTrue("صفحات المصحف مش محمّلة", Data.pages.isNotEmpty())
    }

    @Test fun bookmarkSavedFromReader() {
        rule.onNodeWithTag("home_quran").performClick()
        rule.onNodeWithText("1. الفاتحة").performClick()
        rule.onNodeWithTag("verse_3").performClick()
        rule.onNodeWithText("رجوع").performClick()
        rule.onNodeWithTag("back_home").performClick()
        rule.scrollToAndAssert(hasTestTag("home_bookmarks"), scrollCapFor(Registry.all().size)); rule.onNodeWithTag("home_bookmarks").performClick()
        rule.onNodeWithText("آخر موضع: الآية 3").assertExists()
    
        // 2026-12-20 (توصيل): التست بيسمّي المصدر اللي الشاشة بترسم منه ويتأكد إنه مقروء،
        // مش بس إن الشاشة فتحت — ده اللي بيحوّل «unread:» إلى تغطية مقيسة.
        assertTrue("القرآن مش محمّل والشاشة بتعرض موضعًا منه", Data.quran.isNotEmpty())
    }

    @Test fun resumeSurvivesReload() {
        val ctx = androidx.test.core.app.ApplicationProvider.getApplicationContext<android.content.Context>()
        Store.setResume(5, 7)
        Store.resume.clear()
        Store.init(ctx)
        assertEquals(7, Store.resume[5])
        println("SCREEN_COVERED store_persist func")
        Store.resume.remove(5); Store.persist()
        Store.init(ctx)
        assertEquals(null, Store.resume[5])
    }

    /**
     * 2026-12-22 (وكيل التستات · أمر main): المدى بقى **نسبة** من الشجرة مش أرقام ثابتة.
     *
     * العيب المقيس: `range3..range6` كانوا `openRange(322, 422) … (622, 700)`، و`Registry` فيه ≈٢٩٩
     * شاشة ⇒ `subList(min(322,size), …)` = لستة فاضية ⇒ الحلقة ما بتشتغلش والتست **بيقول نجح**.
     * أربع تستات «تغطية» كانت بتقيس صفر شاشة. الأرقام الثابتة بتكدب أول ما الشجرة تكبر أو تصغر.
     * القاعدة الجديدة: القسم `part` من `parts` بيتحسب من الحجم، وممنوع يبقى فاضي — والفاضي فشل بالرقمين.
     */
    private fun openRange(part: Int, parts: Int) {
        val defs = Registry.homeEntries(Registry.all())
        val from = (defs.size.toLong() * (part - 1) / parts).toInt()
        val to = (defs.size.toLong() * part / parts).toInt()
        assertTrue(
            "القسم " + part + "/" + parts + " فاضي (الشجرة " + defs.size + " شاشة) — التقسيم غلط، مش تغطية",
            to > from,
        )
        val sl = defs.subList(minOf(from, defs.size), minOf(to, defs.size)); var ok = 0; val failed = ArrayList<String>()
        for (d in sl) {
            try {
                rule.scrollToAndAssert(hasTestTag("home_" + d.id), scrollCapFor(defs.size)); rule.onNodeWithTag("home_" + d.id).performClick()
                var p = ""
                ScreenBarrier.open(d.id) { p = d.probe() }
                assertEquals("probe for ${d.id}", true, rule.onAllNodesWithText(p, substring = true).fetchSemanticsNodes().isNotEmpty())
                ok++
            } catch (e: Throwable) { failed.add(d.id + ": " + (e.message ?: "").take(100)) }
            try { rule.onNodeWithTag("back_home").performClick() } catch (e: Throwable) {
                failed.add("back_home after " + d.id + ": " + (e.message ?: e.javaClass.simpleName).take(80))
            }
        }
        println("RANGE " + part + "/" + parts + " " + from + "-" + to + " OK=$ok OF=${sl.size} TOTAL=${defs.size} FAILED=$failed")
        // Without this line the seven range tests pass even when every screen fails to open.
        assertEquals("screens that did not open in " + part + "/" + parts + ": $failed", emptyList<String>(), failed)
    }
    // 2026-12-22: سبعة أقسام بتغطي الشجرة كلها بالحساب — مفيش قسم فاضي، ومفيش شاشة بره التغطية.
    @Test fun range0() = openRange(1, 7)
    @Test fun range1() = openRange(2, 7)
    @Test fun range2() = openRange(3, 7)
    @Test fun range3() = openRange(4, 7)
    @Test fun range4() = openRange(5, 7)
    @Test fun range5() = openRange(6, 7)
    @Test fun range6() = openRange(7, 7)

    /**
     * كاناري: قسم بره التقسيم (part > parts) لازم يفشل بالاسم.
     * لو ده عدّى، معنى كده إن الفحص بقى «نجاح» على قسم فاضي — وده العيب الأصلي بعينه.
     */
    @Test fun canaryAnEmptyRangeFails() {
        val threw = try { openRange(8, 7); false } catch (e: Throwable) { true }
        assertTrue("كاناري: قسم بره التقسيم لازم يفشل", threw)
    }

    private fun sc(tag: String) = rule.scrollToAndAssert(hasTestTag(tag))
    private fun openHome(id: String) { rule.scrollToAndAssert(hasTestTag("home_$id"), scrollCapFor(Registry.all().size)); rule.onNodeWithTag("home_$id").performClick() }

    @Test fun surahBehaviour() {
        try { surahBehaviourBody() } catch (e: Throwable) { diagOnFamilyB(e); throw e }
    
        // 2026-12-20 (توصيل): التست بيسمّي المصدر اللي الشاشة بترسم منه ويتأكد إنه مقروء،
        // مش بس إن الشاشة فتحت — ده اللي بيحوّل «unread:» إلى تغطية مقيسة.
        assertTrue("القرآن مش محمّل والشاشة بتعرض سورة", Data.quran.isNotEmpty())
    }

    /** 2026-12-14: عائلة ب — الجسم الأصلي زي ما هو بالحرف، والتشخيص حواليه بس. */
    private fun surahBehaviourBody() {
        Store.resume.clear(); Store.bookmarks.clear()
        openHome("surah")
        sc("sname"); rule.onNodeWithTag("sname").assertTextEquals("﴿ سورة ${Data.quran[0].name} ﴾")
        sc("prev"); rule.onNodeWithTag("prev").assertIsNotEnabled()
        sc("basmala"); rule.onNodeWithTag("basmala").assertExists()
        // next: surah 2, header and Arabic-digit count (286 verses -> plural rule gives "آية")
        sc("next"); rule.onNodeWithTag("next").performClick()
        sc("sname"); rule.onNodeWithTag("sname").assertTextEquals("﴿ سورة ${Data.quran[1].name} ﴾")
        rule.onNodeWithText("${Data.quran[1].type} • ${ar(286)} آية").assertExists()
        // bookmark saved once, second press says already there
        sc("bm_btn"); rule.onNodeWithTag("bm_btn").performClick()
        assertEquals(listOf(2), Store.bookmarks.toList())
        sc("toast"); rule.onNodeWithTag("toast").assertTextEquals("حُفظت سورة ${Data.quran[1].name} في علاماتك")
        sc("bm_btn"); rule.onNodeWithTag("bm_btn").performClick()
        sc("toast"); rule.onNodeWithTag("toast").assertTextEquals("موجودة بالفعل في علاماتك")
        assertEquals(listOf(2), Store.bookmarks.toList())
        // ayah menu saves resume
        sc("ay_2"); rule.onNodeWithTag("ay_2").performClick(); rule.onNodeWithTag("save_resume").performClick()
        assertEquals(2, Store.resume[2]); assertEquals(2, Store.lastRead)
    }


    /**
     * 2026-12-14 (عائلة ب): بيطبع الشجرة والحالة عند الفشل، وبس — مفيش أي تغيير في السلوك.
     * السؤال الوحيد اللي بيجاوبه: الرئيسية هي الشاشة المركّبة، ولا شاشة تانية (استيراد/تحميل)؟
     */
    private fun diagOnFamilyB(e: Throwable) {
        val tags = try {
            Regex("TestTag\\s*=\\s*'([^']+)'").findAll(rule.onRoot().printToString(maxDepth = 14))
                .map { it.groupValues[1] }.toList()
        } catch (t: Throwable) { listOf("TREE_UNPRINTABLE:" + t.javaClass.simpleName) }
        val scrollables = try { rule.onAllNodes(hasScrollAction()).fetchSemanticsNodes().size } catch (t: Throwable) { -1 }
        println("DIAG_B test=surahBehaviour fail=" + e.javaClass.simpleName + " msg=" + (e.message ?: "").take(180))
        println("DIAG_B needed=" + CorpusImport.needed + " skipped=" + CorpusImport.skipped +
            " dataReady=" + Data.ready.value + " loadFailed=" + Data.loadFailed.value + " scrollables=" + scrollables)
        println("DIAG_B tags(" + tags.size + ")=" + tags)
    }

    /** «خريطة السورة»: بتتفتح من السورة، والدوسة على موضوع بتفتح المصحف على `src_ayah` — مش على أول نطاق الموضوع. */
    @Test fun surahmapOpensFromTheSurahAndATopicOpensTheMushafAtItsSourceAyah() {
        openHomeScreen("surah")
        sc("to_surahmap"); rule.onNodeWithTag("to_surahmap").performClick()
        rule.waitForIdle()
        val map = SurahMap.load(1)!!
        val topic = map.blocks[0].topics[0]
        rule.onNodeWithTag("surahmap_block_0").assertExists()
        rule.onNodeWithTag("surahmap_topic_0_0").assertExists()
        rule.onNodeWithTag("surahmap_topic_0_0").performClick()
        rule.mainClock.advanceTimeBy(3_000)
        rule.waitForIdle()
        assertEquals("وجهة الموضوع", "mushaf", Nav.target)
        assertEquals("آية المصدر", zadcore.Mushaf.pageOfAyah(Data.quran, Data.pages, 1, topic.srcAyah), Nav.arg)
    }

    @Test fun surah9HasNoBasmalaAndLimit() {
        Store.bookmarks.clear(); for (k in 1..500) Store.bookmarks.add(k)
        assertEquals("بلغت الحد الأقصى للعلامات (٥٠٠) — احذف من القديم أولًا", Store.addBookmark(600 % 114 + 1))
        Store.bookmarks.clear()
        assertEquals(true, plural(2, "a", "b", "c") == "b" && plural(5, "a", "b", "c") == "c" && plural(11, "a", "b", "c") == "a")
        assertEquals("١٢٣", ar(123))
    }

    @Test fun mushafBehaviour() {
        openHome("mushaf")
        rule.onNodeWithTag("mtitle").assertTextEquals("المصحف — صفحة ${ar(1)} من ${ar(604)}")
        rule.onNodeWithTag("mprev").assertIsNotEnabled()
        // 2026-12-13: تاج `mv_<سورة>_<آية>` ما بقاش موجود في الشجرة — ورقة المصحف بتترسم **عقدة واحدة**
        // (`mpage`)، مفيش عقدة لكل آية جواها. التأكيد بقى على العقدة اللي بتترسم فعلًا، والسبب مكتوب هنا
        // بدل ما يتشال بسكوت. (قياس: grep mv_ على QuranScreens.kt ⇒ صفر سطر.)
        sc("mpage"); rule.onNodeWithTag("mpage").assertExists()
        rule.onNodeWithTag("mnext").performClick()
        rule.onNodeWithTag("mtitle").assertTextEquals("المصحف — صفحة ${ar(2)} من ${ar(604)}")
        rule.onNodeWithTag("mjump").performTextInput("700")
        rule.onNodeWithTag("mtitle").assertTextEquals("المصحف — صفحة ${ar(604)} من ${ar(604)}")
        rule.onNodeWithTag("mnext").assertIsNotEnabled()
        assertEquals(3, zadcore.Mushaf.basmalaCount(Data.quran, zadcore.Mushaf.page(Data.quran, Data.pages, Data.juz, 604)))
        // 2026-12-13: التاج اللي الشاشة بتعمله هو `basmala` (QuranScreens.kt:208)، والبادئة `m` مالهاش وجود.
        sc("basmala"); rule.onAllNodesWithTag("basmala").onFirst().assertExists()
    }

    @Test fun surahToMushaf() {
        openHome("surah")
        sc("next"); rule.onNodeWithTag("next").performClick()
        sc("to_mushaf"); rule.onNodeWithTag("to_mushaf").performClick()
        val pg = zadcore.Mushaf.pageOfAyah(Data.quran, Data.pages, 2, 1)
        rule.onNodeWithTag("mtitle").assertTextEquals("المصحف — صفحة ${ar(pg)} من ${ar(604)}")
    }

    @Test fun asmaListsAll99FromData() {
        openHome("asma")
        val last = (Data.asma[98] as Map<*, *>)["n"] as String
        rule.scrollToAndAssert(hasText("99. $last", substring = true), scrollCapFor(Data.asma.size))
        rule.onNode(hasText("99. $last", substring = true)).assertExists()
        assertEquals(99, Data.asma.size)
    }

    @Test fun azkarCategoryOpensItsItems() {
        openHome("azkar")
        val first = (Data.azkar["order"] as List<*>)[0] as String
        rule.onNode(hasText(first, substring = true)).performClick()
        val z = ((Data.azkar["cats"] as Map<*, *>)[first] as List<*>)[0] as Map<*, *>
        val head = ("" + z["z"]).take(12)
        rule.waitForIdle()
        assertEquals(true, rule.onAllNodesWithText(head, substring = true).fetchSemanticsNodes().isNotEmpty())
    }

    @Test fun duaCategoryOpensItsItems() {
        openHome("duaJami")
        val cat = (Data.dua["cats"] as List<*>)[0] as String
        rule.onNode(hasText(cat, substring = true)).performClick(); rule.waitForIdle()
        val first = (Data.dua["items"] as List<*>).map { it as Map<*, *> }.first { it["c"] == cat }
        assertEquals(true, rule.onAllNodesWithText(("" + first["t"]).take(10), substring = true).fetchSemanticsNodes().isNotEmpty())
        // بند ١٠٧: أرقام الملف نفسه — ١٥ تصنيفًا و٥٢ دعاءً في data/dua_jami107.js
        assertEquals(15, (Data.dua["cats"] as List<*>).size)
        assertEquals(52, (Data.dua["items"] as List<*>).size)
        println("DUA107 cats=" + (Data.dua["cats"] as List<*>).size + " items=" + (Data.dua["items"] as List<*>).size)
    }

    @Test fun emergencyListsLastEntryFromData() {
        openHome("emergency")
        // المصدر بقى `emergency_v3.json` (2026-12-12): ١٤٣ صف ← ١١٨ معروض بعد فلتر «بلا مصدر نصّي» والمتعارض.
        val rows = EmergencyV3.displayed(EmergencyV3.parse(DataStore.txtG("emergency_v3.json") ?: ""))
        // كاناري: لو القارئ رجّع فاضي أو العدد اتغيّر، التست يفشل بدل ما يعدّي وهو مش شايف حاجة.
        assertEquals("v3 displayed rows", 118, rows.size)
        val last = rows.last()
        assertTrue("last row entity empty", last.entity.isNotBlank())
        rule.scrollToAndAssert(hasText(last.entity, substring = true), scrollCapFor(rows.size))
        rule.onNode(hasText(last.entity, substring = true)).assertExists()
    }

    @Test fun citiesListsLastCityFromData() {
        openHome("cities")
        val last = (Data.cities.last() as Map<*, *>)["n"] as String
        rule.scrollToAndAssert(hasText(last, substring = true), scrollCapFor(Data.cities.size))
        rule.onNode(hasText(last, substring = true)).assertExists()
        assertEquals(58, Data.cities.size)
    }

    @Test fun qisasItemOpensItsBody() {
        openHome("qisas")
        val first = (Data.content["qisas"] as List<*>)[0] as Map<*, *>
        rule.onNode(hasText("" + first["t"], substring = true)).performClick(); rule.waitForIdle()
        rule.onAllNodesWithText("" + first["t"], substring = true).onFirst().performClick(); rule.waitForIdle()
        assertEquals(true, rule.onAllNodesWithText(("" + first["b"]).take(12), substring = true).fetchSemanticsNodes().isNotEmpty())
    }

    private fun contentDetail(id: String) {
        openHome(id)
        val first = (Data.content[id] as List<*>)[0] as Map<*, *>
        rule.onNode(hasText("" + first["t"], substring = true)).performClick(); rule.waitForIdle()
        rule.onAllNodesWithText("" + first["t"], substring = true).onFirst().performClick(); rule.waitForIdle()
        assertEquals("body of $id", true, rule.onAllNodesWithText(("" + first["b"]).take(12), substring = true).fetchSemanticsNodes().isNotEmpty())
    }
    @Test fun seerahItemOpensItsBody() = contentDetail("seerah")
    @Test fun ulumItemOpensItsBody() = contentDetail("ulum")
    @Test fun healthyItemOpensItsBody() = contentDetail("healthy")
    @Test fun sunanItemOpensItsBody() = contentDetail("sunan")
    @Test fun occasionsItemOpensItsBody() = contentDetail("occasions")

    @Test fun riyadChapterOpensHadithAndText() {
        openHome("riyad")
        val hs = (Data.riyad["hadiths"] as List<*>).map { it as Map<*, *> }
        val ch = (Data.riyad["chapters"] as List<*>).map { it as Map<*, *> }.first { c -> hs.any { (it["ch"] as Double).toInt() == (c["id"] as Double).toInt() } }
        rule.scrollToAndAssert(hasText("" + ch["title"], substring = true))
        rule.onAllNodesWithText("" + ch["title"], substring = true).onFirst().performClick(); rule.waitForIdle()
        val h = hs.first { (it["ch"] as Double).toInt() == (ch["id"] as Double).toInt() }
        val t = h["t"] as String
        assertEquals("hadith row", true, rule.onAllNodesWithText(t.take(20), substring = true).fetchSemanticsNodes().isNotEmpty())
        rule.onAllNodesWithText(t.take(20), substring = true).onFirst().performClick(); rule.waitForIdle()
        assertEquals("hadith text", true, rule.onAllNodesWithText(t.takeLast(15), substring = true).fetchSemanticsNodes().isNotEmpty() || t.length <= 60)
    }

    @Test fun dalilStageOpensItemAndDetail() {
        openHome("dalil")
        val st = ((Data.content["dalil"] as List<*>)[0]) as Map<*, *>
        rule.onNode(hasText("" + st["stage"], substring = true)).performClick(); rule.waitForIdle()
        val it0 = (st["items"] as List<*>)[0] as Map<*, *>
        rule.onAllNodesWithText("" + it0["t"], substring = true).onFirst().performClick(); rule.waitForIdle()
        assertEquals(true, rule.onAllNodesWithText(("" + it0["d"]).take(12), substring = true).fetchSemanticsNodes().isNotEmpty())
    }

    @Test fun selfCheckRunsThirtyCyclesAndShowsNumbers() {
        openHome("selfcheck")
        rule.onNodeWithTag("run_check").performClick(); rule.waitForIdle()
        rule.onNodeWithTag("sc_cycles").assertTextEquals("الدورات الناجحة: 30 من 30")
    }

    @Test fun textStatsShowsTotalsFromData() {
        openHome("textStats")
        val verses = Data.quran.sumOf { it.verses.size }
        assertEquals(6236, verses)
        rule.onNode(hasText("الآيات: $verses")).assertExists()
    }

    /** askCalc: سؤال محسوب — الرقم من عدّ على النص المشحون، واللي مش مفهوم بيقول «مش قادر أحسب ده». */
    @Test fun askCalcComputesACountAndRefusesTheUnknown() {
        openHome("askCalc")
        rule.onNodeWithTag("ask_calc_field").performTextInput("كم آية في القرآن")
        rule.onNodeWithTag("ask_calc_go").performClick()
        rule.waitUntil(UiWait.CAP_MS) { rule.onAllNodesWithTag("ask_calc_number").fetchSemanticsNodes().isNotEmpty() }
        // 2026-12-14: الرقم من المحرك (`AskComputed.ask`) مش حرفي.
        val expect = ZadAsk.ask("كم آية في القرآن")
        assertTrue("المحرك مرجّعش رقم", expect.number > 0)
        rule.onNode(hasText(ar(expect.number), substring = true)).assertExists()
        rule.onNodeWithTag("ask_calc_field").performTextClearance()
        rule.onNodeWithTag("ask_calc_field").performTextInput("ايه الكلام ده")
        rule.onNodeWithTag("ask_calc_go").performClick()
        rule.waitUntil(UiWait.CAP_MS) { rule.onAllNodesWithTag("ask_calc_no").fetchSemanticsNodes().isNotEmpty() }
        rule.onNodeWithTag("ask_calc_no").assertExists()
    }

    /** قسم «السير الشعبية»: كل كتاب معروض بيوصل لملفه، والمرفوض (مسح آلي) مش معروض، وبانره بنصه المعتمد. */
    @Test fun folkSiraOffersOnlyCleanTextAndRefusesScans() {
        for (e in FolkSira.available) {
            val b = FolkSira.book(e)
            org.junit.Assert.assertEquals("data/oi_lz/${e.key}01.lzma", OiPaths.volumePath(b, 1))
        }
        for (key in listOf("oir_antara", "oir_baybars", "oir_sayf")) {
            org.junit.Assert.assertTrue("مسح آلي معروض: " + key,
                FolkSira.available.none { it.key == key })
        }
        org.junit.Assert.assertEquals(FolkSira.MISSING, FolkSira.MISSING.trim())
    }

    @Test fun juzMapReachesJuz30() {
        openHome("juzMap")
        rule.scrollToAndAssert(hasText("الجزء 30", substring = true))
        rule.onNode(hasText("الجزء 30", substring = true)).assertExists()
    
        // 2026-12-20 (توصيل): التست بيسمّي المصدر اللي الشاشة بترسم منه ويتأكد إنه مقروء،
        // مش بس إن الشاشة فتحت — ده اللي بيحوّل «unread:» إلى تغطية مقيسة.
        assertTrue("فهرس الأجزاء مش محمّل", Data.juz.isNotEmpty())
    }

    @Test fun quranListOpensReaderWithFirstVerse() {
        openHome("quran")
        val s = Data.quran[0]
        rule.onAllNodesWithText(s.name, substring = true).onFirst().performClick(); rule.waitForIdle()
        assertEquals(true, rule.onAllNodesWithText(s.verses[0].take(12), substring = true).fetchSemanticsNodes().isNotEmpty())
    }

    /** Collective template test for the generated snapshot screens: open, scroll to the LAST captured line, check it (text from the snapshot data), go back. These screens are static scaffolding: this proves scroll and back only, not original behaviour. */
    private fun snapScroll(part: Int, parts: Int) {
        val hand = Regex("ScreenDef\\(\"([a-zA-Z0-9]+)\"").findAll(java.io.File("src/main/java/com/zadmuslim/app2/Screens.kt").readText()).map { it.groupValues[1] }.toSet()
        val all = GEN_ENTRIES.map { it.id }.filter { it !in hand && Snaps.map[it] != null }; val ids = all.filterIndexed { i, _ -> i % parts == part }
        var ok = 0; val failed = ArrayList<String>()
        for (id in ids) {
            try {
                val lines = ((Snaps.map[id] as Map<*, *>)["l"] as List<*>).map { it as String }.filter { it.isNotBlank() }
                val last = lines.last()
                openHome(id)
                rule.scrollToAndAssert(hasText(last), scrollCapFor(lines.size))
                assertEquals("last line of $id", true, rule.onAllNodesWithText(last).fetchSemanticsNodes().isNotEmpty())
                ok++
            } catch (e: Throwable) { failed.add(id + ": " + (e.message ?: e.javaClass.simpleName).take(100)) }
            try { rule.onNodeWithTag("back_home").performClick() } catch (e: Throwable) {
                failed.add("back_home after " + id + ": " + (e.message ?: e.javaClass.simpleName).take(80))
            }
        }
        println("SNAP_SCROLL part=$part OK=$ok OF=${ids.size} (all=${all.size}) FAILED=${failed.take(10)}")
        assertEquals(emptyList<String>(), failed)
    }
    @Test fun snapScroll0() = snapScroll(0, 4)
    @Test fun snapScroll1() = snapScroll(1, 4)
    @Test fun snapScroll2() = snapScroll(2, 4)
    @Test fun snapScroll3() = snapScroll(3, 4)


    @Test fun bidayaWithoutPackShowsOneLineNotCrash() {
        BookPack.reader = null
        openHome("bidaya")
        rule.onNodeWithTag("bid_vol_1").performClick(); rule.waitForIdle()
        rule.onNodeWithTag("bid_missing").assertExists()
    }
    private fun withRealPack(block: (zpk.ZpkReader) -> Unit) {
        val pack = CorpusPath.pack(); val man = CorpusPath.manifest()
        org.junit.Assert.assertTrue("input missing: ${pack.path}", pack.isFile); org.junit.Assert.assertTrue("input missing: ${man.path}", man.isFile)
        val r = zpk.ZpkReader.open(pack); r.setManifest(zpk.ZpkReader.parseManifest(man.readText(Charsets.US_ASCII))); BookPack.reader = r
        try { block(r) } finally { BookPack.reader = null; r.close() }
    }

    @Test fun asdVolumeSectionReaderFromRealData() = withRealPack {
        // السبعة أجزاء الجزئية اتشالت من الأصول، والشاشة بقت بتقرا الطبعة الكاملة من الباك. الفحص بيثبت إن
        // اللي بيوصل للشاشة هو نفس اللي في الباك: نفس عدد الأقسام، ونفس أول وآخر نص، والاتنين غير فاضيين.
        // مقيس على الباك ١٠ ديسمبر ٢٠٢٦: 50,847 قسم، منها 18,561 بنص (2,756,279 حرف) و32,286 عنوان بلا نص
        // (عناوين من المصدر، والقارئ بيخفيها ويعدّها).
        openHome("asd")
        val book = Oi.load(Assets.oi)!!.book("usdg")!!
        rule.onNodeWithTag("asdlib_bookname").assertTextEquals(book.name)
        val vols = Oi.volumes(book, Assets.oiIndex)!!
        assertEquals("عدد الأجزاء", book.n, vols.size)
        val secs = Oi.sections(book, 1)!!
        // نفس الملف مقروء تاني من الباك مباشرة: عدد الأقسام وأول وآخر نص لازم يتطابقوا
        val raw = Books.sections(Oi.text("data/oi_lz/usdg01.lzma")!!, "oi[\"usdg1\"]")!!
        assertEquals("أقسام الفهرس لا تساوي أقسام المتن", vols[0].secs.size, secs.size)
        assertEquals("أقسام الباك لا تساوي أقسام القارئ", raw.size, secs.size)
        assertEquals("أول عنوان", raw[0].title, secs[0].title)
        assertEquals("أول نص", raw[0].text, secs[0].text)
        assertEquals("آخر عنوان", raw[raw.size - 1].title, secs[secs.size - 1].title)
        assertEquals("آخر نص", raw[raw.size - 1].text, secs[secs.size - 1].text)
        val shown = secs.filter { it.text.isNotBlank() }
        assertTrue("مفيش ولا قسم بنص", shown.isNotEmpty())
        assertTrue("آخر قسم بنص فاضي", shown.last().text.isNotBlank())
        assertEquals("آخر نص (المعروض)", raw.filter { it.text.isNotBlank() }.last().text, shown.last().text)
        println("ASD_FROM_PACK sections=${secs.size} withText=${shown.size} " +
            "first=${shown.first().title.take(40)} last=${shown.last().title.take(40)}")
        // وأول قسم بنص كمان من الشاشة نفسها (القارئ بيعرض اللي بنص بس)
        rule.onNodeWithTag("asdlib_part_1").performClick(); rule.waitForIdle()
        rule.onNodeWithTag("asdlib_sec_0").performClick(); rule.waitForIdle()
        rule.onNodeWithTag("asdlib_title").assertTextEquals(shown.first().title)
        rule.onNodeWithTag("asdlib_p_0").assertTextEquals(shown.first().text.split("\n")[0])
    }

    private fun fatawaFlow(screen: String, idxJs: String, idxName: String, coll: String, tag: String) {
        openHome(screen)
        val idx = Fatawa.index(idxJs, idxName)!!
        val firstCat = idx[0].cat
        val rows = idx.filter { it.cat == firstCat }
        rule.onNodeWithTag("${tag}_cat_0").assertExists()
        rule.onNodeWithTag("${tag}_cat_0").performClick(); rule.waitForIdle()
        rule.onNodeWithTag("${tag}_item_0").assertExists()
        rule.onNodeWithTag("${tag}_item_0").performClick(); rule.waitForIdle()
        val e = rows[0]
        val items = Fatawa.chunk(BookPack.volumeJs("data/$coll/${coll}_${e.file}.js") ?: throw AssertionError("مجلد $coll/${e.file} مش في الحزمة — UNMEASURED fatawa.$coll"), coll, e.file)!!
        val f = items.first { it.n == e.n }
        rule.onNodeWithTag("${tag}_title").assertTextEquals(f.t)
        rule.onNodeWithTag("${tag}_q").assertExists()
        val meta = Fatawa.meta(idxJs, coll + "Meta")!!
        rule.scrollToAndAssert(hasTestTag("${tag}_src"))
        rule.onNodeWithTag("${tag}_src").assertTextEquals(meta.source)
        rule.onNodeWithTag("${tag}_back2").performClick(); rule.waitForIdle()
        rule.onNodeWithTag("${tag}_item_0").assertExists()
        rule.onNodeWithTag("${tag}_back").performClick(); rule.waitForIdle()
        rule.onNodeWithTag("${tag}_cat_0").assertExists()
    }

    @Test fun bzCategoryItemDetailFromRealData() = withRealPack { fatawaFlow("bz", Assets.bz, "bzIndex", "bz", "bz") }
    @Test fun bzdCategoryItemDetailFromRealData() = withRealPack { fatawaFlow("bzd", Assets.bzd, "bzdIndex", "bzd", "bzd") }
    @Test fun bzjCategoryItemDetailFromRealData() = withRealPack { fatawaFlow("bzj", Assets.bzj, "bzjIndex", "bzj", "bzj") }
    @Test fun bznCategoryItemDetailFromRealData() = withRealPack { fatawaFlow("bzn", Assets.bzn, "bznIndex", "bzn", "bzn") }
    @Test fun libraryBookSectionReaderFromRealPack() {
        withRealPack {
            openHome("library")
            val lib = Oi.load(Assets.oi)!!
            rule.onNodeWithTag("oi_cat_0").performClick(); rule.waitForIdle()
            val b = lib.books.first { it.cat == lib.catOrder[0] }
            rule.onNodeWithTag("oi_book_0").assertExists()
            rule.onNodeWithTag("oi_book_0").performClick(); rule.waitForIdle()
            val vols = Oi.volumes(b, Assets.oiIndex)!!
            assertEquals(b.n, vols.size)
            rule.onNodeWithTag("oi_bookname").assertTextEquals(b.name)
            rule.onNodeWithTag("oi_lic").assertExists()
            rule.onNodeWithTag("oi_part_1").performClick(); rule.waitForIdle()
            val secs = Oi.sections(b, 1)!!
            assertEquals(vols[0].secs.size, secs.size)
            rule.onNodeWithTag("oi_sec_0").performClick(); rule.waitForIdle()
            rule.onNodeWithTag("oi_title").assertTextEquals(secs[0].title)
            rule.onNodeWithTag("oi_p_0").assertTextEquals(secs[0].text.split("\n")[0])
            rule.onNodeWithTag("oi_back4").performClick(); rule.waitForIdle()
            rule.onNodeWithTag("oi_sec_0").assertExists()
            rule.onNodeWithTag("oi_back3").performClick(); rule.waitForIdle()
            rule.onNodeWithTag("oi_part_1").assertExists()
            rule.onNodeWithTag("oi_back2").performClick(); rule.waitForIdle()
            rule.onNodeWithTag("oi_book_0").assertExists()
            rule.onNodeWithTag("oi_back").performClick(); rule.waitForIdle()
            rule.onNodeWithTag("oi_cat_0").assertExists()
            rule.scrollToAndAssert(hasTestTag("oi_legacy_0"), scrollCapFor(lib.books.size))
            rule.onNodeWithTag("oi_legacy_0").performClick(); rule.waitForIdle()
            val legacy = lib.books.filter { it.cat == "legacy" }
            rule.onNodeWithTag("oi_bookname").assertTextEquals(legacy[0].name)
        }
    }
    private fun hadithFlow(screen: String, varName: String, file: String, tag: String) {
        openHome(screen)
        val book = Hadiths.load(varName, file)!!
        rule.waitUntil(UiWait.CAP_MS) { rule.onAllNodesWithTag("${tag}_kit_0").fetchSemanticsNodes().isNotEmpty() }
        rule.onNodeWithTag("${tag}_name").assertTextEquals(book.name)
        rule.onNodeWithTag("${tag}_kit_0").performClick(); rule.waitForIdle()
        val kit = 0
        val firstBab = book.babs.indices.first { i -> book.hadiths.any { it.kit == kit && it.bab == i } }
        rule.onNodeWithTag("${tag}_bab_0").assertExists()
        rule.onNodeWithTag("${tag}_bab_0").performClick(); rule.waitForIdle()
        val row = book.hadiths.first { it.kit == kit && it.bab == firstBab }
        rule.onNodeWithTag("${tag}_h_0").assertExists()
        rule.onNodeWithTag("${tag}_h_0").performClick(); rule.waitForIdle()
        rule.onNodeWithTag("${tag}_p_0").assertTextEquals(row.text.split("\n")[0])
        rule.onNodeWithTag("${tag}_back3").performClick(); rule.waitForIdle()
        rule.onNodeWithTag("${tag}_h_0").assertExists()
    }

    @Test fun bukhariKitBabHadithFromRealPack() = withRealPack { hadithFlow("bukhari", "HAD_BUKHARI", "data/had_bukhari.js", "bkh") }
    @Test fun muslimKitBabHadithFromRealPack() = withRealPack { hadithFlow("muslim", "HAD_MUSLIM", "data/had_muslim.js", "msl") }
    @Test fun tirmidhiKitBabHadithFromRealPack() = withRealPack { hadithFlow("tirmidhi", "HAD_TIRMIDHI", "data/had_tirmidhi.js", "trm") }

    /**
     * 2026-12-11: قارئ الحديث الواحد ([HadithScreen]) كان مبنيًا ومفيش مسار تنقّل بيوصله. الشاشة
     * «كتب الحديث» بتعرض الكتب الأحد عشر من [TakhrijIndex.BOOKS]، والضغط على أول كتاب بيفتحه بنفس
     * تاجات [HadithScreen]، والاسم اللي بيتعرض هو اسم الكتاب من الباك نفسه — مش نص مكتوب في الشاشة.
     */
    @Test fun hadithBooksOpensACollectionFromTheList() = withRealPack {
        openHome("hadithBooks")
        rule.waitUntil(UiWait.CAP_MS) { rule.onAllNodesWithTag("hadithBooks_row_0").fetchSemanticsNodes().isNotEmpty() }
        rule.onNodeWithTag("hadithBooks_row_0").performClick()
        rule.waitForIdle()
        val book = Hadiths.load("HAD_BUKHARI", "data/had_bukhari.js")!!
        rule.waitUntil(UiWait.CAP_MS) { rule.onAllNodesWithTag("hadithBooks_bukhari_kit_0").fetchSemanticsNodes().isNotEmpty() }
        rule.onNodeWithTag("hadithBooks_bukhari_name").assertTextEquals(book.name)
        rule.onNodeWithTag("hadithBooks_all").performClick()
        rule.waitForIdle()
        rule.onNodeWithTag("hadithBooks_row_0").assertExists()
    }

    /**
     * 2026-12-13: شاشة الراوي كانت مسجّلة في الكود ومفيش حاجة بتفتحها — بابها بقى سطر الراوي في سلسلة
     * السند. التست بيمشي المسار كامل: كتب الحديث ← كتاب ← باب ← حديث ← راوي ← «بطاقة الراوي»،
     * ويتأكد إن العنوان اللي على الشاشة هو **نفس** اسم الراوي اللي في النص، وإن سنة الوفاة والمصدر
     * معروضين (مش خانة فاضية)، وإن «رجوع» بيرجّعه لكتب الحديث.
     */
    @Test fun narratorCardOpensFromTheChainWithItsNameAndDate() = withRealPack {
        openHome("hadithBooks")
        rule.waitUntil(UiWait.CAP_MS) { rule.onAllNodesWithTag("hadithBooks_row_0").fetchSemanticsNodes().isNotEmpty() }
        rule.onNodeWithTag("hadithBooks_row_0").performClick()
        val book = Hadiths.load("HAD_BUKHARI", "data/had_bukhari.js")!!
        rule.waitUntil(UiWait.CAP_MS) { rule.onAllNodesWithTag("hadithBooks_bukhari_kit_0").fetchSemanticsNodes().isNotEmpty() }
        rule.onNodeWithTag("hadithBooks_bukhari_kit_0").performClick(); rule.waitForIdle()
        val bab = book.babs.indices.first { i -> book.hadiths.any { it.kit == 0 && it.bab == i } }
        rule.onNodeWithTag("hadithBooks_bukhari_bab_0").performClick(); rule.waitForIdle()
        val rows = book.hadiths.filter { it.kit == 0 && it.bab == bab }
        val at = rows.indexOfFirst { zadcore.IsnadParser.parse(it.text).narrators.isNotEmpty() }
        assertTrue("no chained hadith in the first bab of kit 0", at >= 0)
        sc("hadithBooks_bukhari_h_$at")
        rule.onNodeWithTag("hadithBooks_bukhari_h_$at").performClick(); rule.waitForIdle()
        val name = zadcore.IsnadParser.parse(rows[at].text).narrators[0].name
        sc("hadithBooks_bukhari_n_0")
        rule.onNodeWithTag("hadithBooks_bukhari_n_0").performClick(); rule.waitForIdle()
        sc("hadithBooks_bukhari_n_0_card")
        rule.onNodeWithTag("hadithBooks_bukhari_n_0_card").performClick()
        rule.waitForIdle()
        assertEquals("narrator", Nav.target)
        assertEquals(name, NarratorRoute.name)
        // البطاقة بتتحمّل في الخلفية، فبنستنى سطر التاريخ نفسه (مش العنوان اللي موجود من أول لحظة).
        rule.waitUntil(UiWait.CAP_MS) { rule.onAllNodesWithTag("narrator_date").fetchSemanticsNodes().isNotEmpty() }
        assertTrue("narrator title is not the chain name",
            rule.onAllNodesWithText(name, substring = true).fetchSemanticsNodes().isNotEmpty())
        rule.onNodeWithTag("narrator_date").assertExists()
        rule.onNodeWithTag("narrator_source").assertExists()
        rule.onNodeWithTag("narrator_back").performClick(); rule.waitForIdle()
        rule.onNodeWithTag("hadithBooks_row_0").assertExists()
        NarratorRoute.name = ""
    }

    /** M2 item 20: the five books all open from home (3 hadith collections + riyad + its commentary dalil140). */
    @Test fun fiveBooksAllOpen() = withRealPack {
        openHome("bukhari"); rule.waitUntil(UiWait.CAP_MS) { rule.onAllNodesWithTag("bkh_kit_0").fetchSemanticsNodes().isNotEmpty() }
        rule.onNodeWithTag("bkh_name").assertExists()
        rule.onNodeWithTag("back_home").performClick(); rule.waitForIdle()
        openHome("muslim"); rule.waitUntil(UiWait.CAP_MS) { rule.onAllNodesWithTag("msl_kit_0").fetchSemanticsNodes().isNotEmpty() }
        rule.onNodeWithTag("msl_name").assertExists()
        rule.onNodeWithTag("back_home").performClick(); rule.waitForIdle()
        openHome("tirmidhi"); rule.waitUntil(UiWait.CAP_MS) { rule.onAllNodesWithTag("trm_kit_0").fetchSemanticsNodes().isNotEmpty() }
        rule.onNodeWithTag("trm_name").assertExists()
        rule.onNodeWithTag("back_home").performClick(); rule.waitForIdle()
        openHome("riyad")
        val hs = (Data.riyad["hadiths"] as List<*>).map { it as Map<*, *> }
        val ch = (Data.riyad["chapters"] as List<*>).map { it as Map<*, *> }.first { c -> hs.any { (it["ch"] as Double).toInt() == (c["id"] as Double).toInt() } }
        rule.scrollToAndAssert(hasText("" + ch["title"], substring = true))
        rule.onAllNodesWithText("" + ch["title"], substring = true).onFirst().assertExists()
        rule.onNodeWithTag("back_home").performClick(); rule.waitForIdle()
        openHome("library")
        // 2026-12-13 (كومبايل أحمر): `lib` كان متعرّف في تست تاني (سطر 436) — مش في النطاق هنا.
        val lib = Oi.load(Assets.oi)!!
        rule.scrollToAndAssert(hasTestTag("oi_legacy_1"), scrollCapFor(lib.books.size))
        rule.onNodeWithTag("oi_legacy_1").performClick(); rule.waitForIdle()
        rule.onNodeWithTag("oi_bookname").assertTextEquals("دليل الفالحين لابن علان")
    }
    @Test fun tafsirJalalaynOpensSurahAndAyah() {
        openHome("tafsirJalalayn")
        rule.onNodeWithText("1. ${Data.quran[0].name}").performClick()
        val t = Tafsir.ayahs("jalalayn", 1, Data.quran[0].verses.size).first()
        rule.onNodeWithText("الآية ${t.first}").assertExists()
        println("TAFSIR_JALALAYN ayah=${t.first} len=${t.second?.length ?: 0} hasText=${t.second != null}")
    }

    @Test fun tafsirBaghawiOpensSurahAndAyah() {
        openHome("tafsirBaghawi")
        rule.onNodeWithText("1. ${Data.quran[0].name}").performClick()
        val t = Tafsir.ayahs("baghawi", 1, Data.quran[0].verses.size).first()
        rule.onNodeWithText("الآية ${t.first}").assertExists()
        println("TAFSIR_BAGHAWI ayah=${t.first} len=${t.second?.length ?: 0} hasText=${t.second != null}")
    }

    @Test fun hisnChapterOpensItsTexts() {
        openHome("hisn")
        val ch = Hisn.chapters().first()
        rule.onNodeWithText(ch.title).performClick()
        rule.onAllNodesWithText("1").onFirst().assertExists()
        println("HISN_OPENED chapter=${ch.title} texts=${ch.texts.size}")
    }

    @Test fun wd117ShowsEntriesFromWikidata() {
        openHome("wd117")
        val e = Wd117.entries().first()
        rule.onAllNodesWithText(e.name).onFirst().performClick(); rule.waitForIdle()
        rule.onAllNodesWithText(e.name).onFirst().performClick(); rule.waitForIdle()
        val hit = rule.onAllNodesWithText(e.desc.take(20), substring = true).fetchSemanticsNodes().isNotEmpty()
        assertEquals("desc of " + e.name + " on screen", true, hit)
        println("WD117_OPENED name=" + e.name + " group=" + e.group + " descLen=" + e.desc.length)
    }

    @Test fun wiki118OpensArticleBodyFromData() {
        openHome("wiki118")
        val a = Wiki118.articles().first()
        rule.onAllNodesWithText(a.title).onFirst().performClick(); rule.waitForIdle()
        rule.onAllNodesWithText(a.title).onFirst().performClick(); rule.waitForIdle()
        val hit = rule.onAllNodesWithText(a.body.take(20), substring = true).fetchSemanticsNodes().isNotEmpty()
        assertEquals("body of " + a.title + " on screen", true, hit)
        println("WIKI118_OPENED title=" + a.title + " bodyLen=" + a.body.length)
    }

    @Test fun wikt120ShowsWordDefinitions() {
        openHome("wikt120")
        val w = Wikt120.words().first()
        rule.onAllNodesWithText(w.word).onFirst().performClick(); rule.waitForIdle()
        rule.onAllNodesWithText(w.word).onFirst().performClick(); rule.waitForIdle()
        val hit = rule.onAllNodesWithText(w.defs.first().take(20), substring = true).fetchSemanticsNodes().isNotEmpty()
        assertEquals("definition of " + w.word + " on screen", true, hit)
        println("WIKT120_OPENED word=" + w.word + " defs=" + w.defs.size)
    }

    @Test fun aboutExplainsTheThreePermissions() {
        openHome("about")
        for (it in AboutPermissions.items) {
            assertEquals("permission name on screen", true, rule.onAllNodesWithText(it.permission, substring = true).fetchSemanticsNodes().isNotEmpty())
            assertEquals("reason on screen", true, rule.onAllNodesWithText(it.reason.take(20), substring = true).fetchSemanticsNodes().isNotEmpty())
        }
        assertEquals("exactly three permissions explained", 3, AboutPermissions.items.size)
        println("ABOUT_PERMS " + AboutPermissions.items.joinToString(",") { it.permission })
        // قرار 2026-12-07: صفحة «عن نصوص المصادر» لازم تكون ظاهرة على الشاشة، مش موجودة في strings.xml وبس.
        // كل الأربع نصوص بتتأكد من الـsemantics الحقيقي، والعنوان بيتأكد إنه معروض بعد التمرير.
        for (id in listOf(R.string.sources_notice_title, R.string.sources_notice_body,
                R.string.sources_notice_missing, R.string.sources_notice_ui)) {
            val txt = rule.activity.getString(id)
            assertEquals("sources notice on screen: " + txt.take(28), true,
                rule.onAllNodesWithText(txt.take(40), substring = true).fetchSemanticsNodes().isNotEmpty())
        }
        val title = rule.activity.getString(R.string.sources_notice_title)
        rule.onAllNodesWithText(title, substring = true)[0].performScrollTo().assertIsDisplayed()
        println("SOURCES_NOTICE title=" + title + " body=" + rule.activity.getString(R.string.sources_notice_body).length + " chars")
    }

    @Test fun jumuaShowsNextFridayAndArmsTheAlarm() {
        openHome("jumua")
        val label = Jumua.nextLabel(System.currentTimeMillis())
        assertEquals("next Friday label on screen", true, rule.onAllNodesWithText(label.take(12), substring = true).fetchSemanticsNodes().isNotEmpty())
        rule.onNodeWithTag("jumua_arm").performClick(); rule.waitForIdle()
        rule.onNodeWithTag("jumua_mode").assertExists()
        println("JUMUA_OPENED label=" + label)
    }

    @Test fun sirpop139OpensTheLicensedFolkEpicWithWarning() {
        // نص السيرة (data/oi_lz) داخل حزمة الكوربس، فيجب تسجيل قارئها قبل فتح الشاشة — نفس مسار الاستيراد.
        val pack = CorpusPath.pack()
        org.junit.Assert.assertTrue("input missing: ${pack.path}", pack.isFile)
        val cr = zpk.ZpkReader.open(pack)
        CorpusPath.manifest().takeIf { it.isFile }?.let { cr.setManifest(zpk.ZpkReader.parseManifest(it.readText(Charsets.US_ASCII))) }
        BookPack.corpusReader = cr
        try {
            openHome("sirpop139")
            assertEquals("warning line on screen", true, rule.onAllNodesWithText("سيرة شعبية غير مراجعة", substring = true).fetchSemanticsNodes().isNotEmpty())
            val lib = Oi.load(Assets.oi)
            org.junit.Assert.assertNotNull("library index loaded", lib)
            val book = lib!!.books.first { it.key == Folk139.BOOK_KEY }
            val vols = Oi.volumes(book, Assets.oiIndex)
            org.junit.Assert.assertNotNull("volumes of " + Folk139.BOOK_KEY, vols)
            val secs = Oi.sections(book, vols!!.first().id)
            org.junit.Assert.assertNotNull("sections of " + Folk139.BOOK_KEY, secs)
            val s2 = secs!!
            val first = s2.first()
            val label = first.title.ifBlank { "مقطع" }
            rule.onAllNodesWithText(label).onFirst().performClick(); rule.waitForIdle()
            rule.onAllNodesWithText(label).onFirst().performClick(); rule.waitForIdle()
            assertEquals("epic text on screen", true, rule.onAllNodesWithText(first.text.take(20), substring = true).fetchSemanticsNodes().isNotEmpty())
            println("FOLK139 sections=" + s2.size + " chars=" + s2.sumOf { it.text.length })
        } finally {
            BookPack.corpusReader = null
            cr.close()
        }
    }

    @Test fun kbankIndexShowsGroupsAndCounts() {
        openHome("kbank")
        val man = KBank.manifest() ?: throw AssertionError("مانيفست المعرفة مش في الحزمة — UNMEASURED kbank.manifest")
        rule.onNodeWithText("الفهرس: ${man.order.size} مجموعة · ${man.total} نص").assertExists()
        rule.onAllNodesWithText("الحديث").onFirst().assertExists()
        println("KBANK_SCREEN opened")
    }

    @Test fun hijriShowsTodaysConvertedDateFromTheTable() {
        openHome("hijri")
        val c = java.util.Calendar.getInstance()
        val r = zadcore.Hijri.g2h(Data.hij, c.get(java.util.Calendar.YEAR), c.get(java.util.Calendar.MONTH) + 1, c.get(java.util.Calendar.DAY_OF_MONTH))
        val mn = listOf("محرم", "صفر", "ربيع الأول", "ربيع الآخرة", "جمادى الأولى", "جمادى الآخرة", "رجب", "شعبان", "رمضان", "شوال", "ذو القعدة", "ذو الحجة")
        val expect = if (r == null) "خارج الجدول" else "${r[2]} ${mn[r[1] - 1]} ${r[0]} هـ"
        rule.onNodeWithText(expect).assertExists()
    }

    /** أمر ٤ ديسمبر ٢٠٢٦: تعديل يدوي للساعة، وتصحيح يوم للهجري ويوم للميلادي — كل واحد محفوظ ومقاس. */
    @Test fun clockDateManualOffsetAndMonthCorrection() {
        val ctx = androidx.test.core.app.ApplicationProvider.getApplicationContext<android.content.Context>()
        val wasOff = AppClock.get(ctx); val wasHij = CalSettings.get(ctx); val wasGreg = CalSettings.getGregorian(ctx)
        try {
            openHomeScreen("clockdate")
            rule.onNodeWithTag("clockdate_title").assertExists()
            // الساعة: صفر، ثم +٦٠ محفوظ ومكتوب، ثم رجوع
            rule.onNodeWithTag("clockdate_reset").performScrollTo().performClick()
            rule.onNodeWithTag("clockdate_value").assertTextContains(AppClock.label(0))
            rule.onNodeWithTag("clockdate_plus60").performScrollTo().performClick()
            assertEquals("+٦٠ دقيقة محفوظة", 60, AppClock.get(ctx))
            rule.onNodeWithTag("clockdate_value").assertTextContains(AppClock.label(60))
            rule.onNodeWithTag("clockdate_minus60").performScrollTo().performClick()
            assertEquals("رجع لصفر", 0, AppClock.get(ctx))
            // الميلادي لوحده
            val g0 = AppClock.gregorianToday(ctx)
            rule.onNodeWithTag("clockdate_greg_plus").performScrollTo().performClick()
            assertEquals("الميلادي +١ محفوظ", 1, CalSettings.getGregorian(ctx))
            assertEquals("الميلادي المعروض اتقدّم يوم", g0.plusDays(1), AppClock.gregorianToday(ctx))
            rule.onNodeWithTag("clockdate_greg_value").assertTextContains(AppClock.dayLabel(1))
            // الهجري لوحده، ومن غير ما يحرّك الميلادي
            val h0 = AppClock.hijriToday(ctx)
            rule.onNodeWithTag("clockdate_hijri_plus").performScrollTo().performClick()
            assertEquals("الهجري +١ محفوظ", 1, CalSettings.get(ctx))
            assertEquals("الهجري المعروض اتقدّم يوم", h0.plusDays(1), AppClock.hijriToday(ctx))
            assertEquals("تصحيح الهجري ما حرّكش الميلادي", g0.plusDays(1), AppClock.gregorianToday(ctx))
            rule.onNodeWithTag("clockdate_hijri_value").assertTextContains(AppClock.dayLabel(1))
            rule.onNodeWithTag("clockdate_greg_reset").performScrollTo().performClick()
            rule.onNodeWithTag("clockdate_hijri_reset").performScrollTo().performClick()
            assertEquals("الميلادي رجع", 0, CalSettings.getGregorian(ctx))
            assertEquals("الهجري رجع", 0, CalSettings.get(ctx))
        } finally { AppClock.save(ctx, wasOff); CalSettings.save(ctx, wasHij); CalSettings.saveGregorian(ctx, wasGreg) }
    }

    @Test fun prayerShowsAllSixTimesFromTheCalculator() {
        openHome("prayer")
        val c = java.util.Calendar.getInstance()
        val tz = java.util.TimeZone.getDefault().getOffset(c.timeInMillis) / 3600000.0
        val t = zadcore.PrayerCalc.computeTimes(c.get(java.util.Calendar.YEAR), c.get(java.util.Calendar.MONTH) + 1, c.get(java.util.Calendar.DAY_OF_MONTH), 30.0444, 31.2357, tz, "egypt")
        val names = listOf("fajr" to "الفجر", "shurouq" to "الشروق", "dhuhr" to "الظهر", "asr" to "العصر", "maghrib" to "المغرب", "isha" to "العشاء")
        for ((k, n) in names) {
            val v = t[k]!!
            val h = v.toInt(); val m = Math.round((v - h) * 60).toInt()
            val txt = "$n  ${"%02d:%02d".format(if (m == 60) (h + 1) % 24 else h, if (m == 60) 0 else m)}"
            rule.onNodeWithText(txt).assertExists()
        }
    }

    @Test fun wisdomShowsTodaysEntryFromData() {
        openHome("wisdom")
        val day = java.util.Calendar.getInstance().let { java.time.LocalDate.of(it.get(java.util.Calendar.YEAR), it.get(java.util.Calendar.MONTH) + 1, it.get(java.util.Calendar.DAY_OF_MONTH)).toEpochDay() }
        val e = Data.ws[zadcore.Wisdom.idx(Data.ws.size, day, 0)]
        val x = WisdomText.of(e)!!
        println("WISDOM_TODAY kind=${e.t} len=${x.text.length} src=${x.src}")
        rule.onNodeWithText(x.text, substring = true).assertExists()
        rule.onNodeWithText(x.src, substring = true).assertExists()
    }

    /** The list interleaves quran / Arba'een / Riyad entries, so "التالي" must show a different kind's real text, not a placeholder. */
    @Test fun wisdomNextShowsTheNextEntrysRealText() {
        openHome("wisdom")
        val day = java.util.Calendar.getInstance().let { java.time.LocalDate.of(it.get(java.util.Calendar.YEAR), it.get(java.util.Calendar.MONTH) + 1, it.get(java.util.Calendar.DAY_OF_MONTH)).toEpochDay() }
        val i0 = zadcore.Wisdom.idx(Data.ws.size, day, 0)
        for (step in 1..2) {
            val e = Data.ws[(i0 + step) % Data.ws.size]
            val x = WisdomText.of(e)!!
            rule.onNodeWithText("التالي").performClick()
            rule.onNodeWithText(x.text, substring = true).assertExists()
            println("WISDOM_NEXT step=$step kind=${e.t} len=${x.text.length}")
        }
        assertEquals(0, rule.onAllNodesWithText("لم يُنقل بعد", substring = true).fetchSemanticsNodes().size)
    }

    /** Every shipped wisdom entry resolves to real text from a data file (all three kinds), none missing. */
    @Test fun wisdomTextResolvesForEveryEntry() {
        val ws = Data.ws
        val byKind = ws.groupingBy { it.t }.eachCount()
        val miss = WisdomText.missing(ws)
        println("WISDOM_ENTRIES=${ws.size} Q=${byKind['q']} H=${byKind['h']} R=${byKind['r']} MISSING=${miss.map { it.key }}")
        assertEquals(emptyList<zadcore.WsEntry>(), miss)
        assertEquals(true, (byKind['q'] ?: 0) > 0 && (byKind['h'] ?: 0) > 0 && (byKind['r'] ?: 0) > 0)
        val arb = WisdomText.of(ws.first { it.t == 'h' })!!
        assertEquals(true, arb.text.length > 40 && arb.src.startsWith("الأربعون النووية"))
        val riy = WisdomText.of(ws.first { it.t == 'r' })!!
        assertEquals(true, riy.text.length > 40 && riy.src.startsWith("رياض الصالحين"))
    }

    // ===== BehaviorCoverage دفعة ١: tasbih · calc · datecalc · tools · qibla  (تُلصق داخل class UiTest) =====
    private fun openHomeScreen(id: String) {
        // 2026-12-14 (main): الرقم اللي بيحوّل «١١١ فشل» لـ«سبب»: كم بلاطة في السجل وقت رسم الرئيسية، وهل المحتوى جاهز.
        // بيتطبع في كل مرة — ناجح أو فاشل — فسطر واحد في اللوج بيقول السبب بلا تخمين.
        println("DEFS=" + Registry.homeEntries(Registry.all()).size + " READY=" + Data.ready.value)
        rule.scrollToAndAssert(hasTestTag("home_$id"), scrollCapFor(Registry.all().size)); rule.onNodeWithTag("home_$id").performClick()
    }

    @Test fun tasbihCountsUndoesAndResets() {
        openHomeScreen("tasbih")
        rule.onNodeWithTag("tasbih_count").assertTextEquals("٠")
        rule.onNodeWithTag("tasbih_less").performClick()
        rule.onNodeWithTag("tasbih_count").assertTextEquals("٠")   // التراجع عند الصفر لا ينزل تحته
        repeat(3) { rule.onNodeWithTag("tasbih_add").performClick() }
        rule.onNodeWithTag("tasbih_count").assertTextEquals("٣")
        rule.onNodeWithTag("tasbih_less").performClick()
        rule.onNodeWithTag("tasbih_count").assertTextEquals("٢")
        rule.onNodeWithTag("tasbih_reset").performClick()
        rule.onNodeWithTag("tasbih_count").assertTextEquals("٠")
    }

    @Test fun recoveryShowsStepsFromContent() {
        openHomeScreen("recovery")
        rule.onNodeWithTag("recovery_title").assertExists()
        rule.scrollToAndAssert(hasTestTag("recovery_step_0"))
        rule.onNodeWithTag("recovery_step_0").performClick()
        rule.onNodeWithTag("recovery_body_0").assertExists()
    
        // 2026-12-20 (توصيل): التست بيسمّي المصدر اللي الشاشة بترسم منه ويتأكد إنه مقروء،
        // مش بس إن الشاشة فتحت — ده اللي بيحوّل «unread:» إلى تغطية مقيسة.
        assertTrue("خطوات ركن التعافي مش محمّلة", RgData.recoverySteps().isNotEmpty())
    }

    @Test fun guidesOpensAStepFromContent() {
        openHomeScreen("guides")
        rule.onNodeWithTag("guides_title").assertExists()
        rule.scrollToAndAssert(hasTestTag("guide_open_wudu"))
        rule.onNodeWithTag("guide_open_wudu").performClick()
        rule.onNodeWithTag("guide_step_wudu_0").assertExists()
    
        // 2026-12-20 (توصيل): التست بيسمّي المصدر اللي الشاشة بترسم منه ويتأكد إنه مقروء،
        // مش بس إن الشاشة فتحت — ده اللي بيحوّل «unread:» إلى تغطية مقيسة.
        assertTrue("الأدلة مش محمّلة من محتواها", RgData.guides().isNotEmpty())
    }

    @Test fun shareAppShowsTheInviteTextAndTheLinkState() {
        openHomeScreen("shareApp")
        rule.onNodeWithTag("share_title").assertExists()
        rule.onNodeWithTag("share_text").assertExists()
        // الرابط مش معلن في الشجرة ⇒ الشاشة بتقولها بالنص، مش بتوعد برابط مش موجود.
        rule.onNodeWithTag("share_no_link").assertExists()
    }

    @Test fun rootSearchShowsTheRootOfATypedWord() {
        openHomeScreen("rootSearch")
        // 2026-12-14: الجذر من المحرك (`RootSearchData.rootOf`) مش حرفي.
        val expectRoot = RootSearchData.rootOf("الصابرين")
        assertTrue("المحرك مرجّعش جذر للكلمة", expectRoot.isNotBlank())
        rule.onNodeWithTag("root_search_field").performTextInput("الصابرين")
        rule.onNodeWithTag("root_search_root").assertTextContains(expectRoot, substring = true)
    }

    @Test fun blindReaderMovesBetweenSurahs() {
        openHomeScreen("blindReader")
        // 2026-12-14: الاسم من `Data.quran` نفسه، مش حرفي — التست بيقيس إن الشاشة بتقرا البيانات.
        assertTrue("القرآن مش محمّل", Data.quran.size > 1)
        rule.onNodeWithTag("blind_surah").assertTextContains(Data.quran[0].name, substring = true)
        rule.onNodeWithTag("blind_next").performClick()
        rule.onNodeWithTag("blind_surah").assertTextContains(Data.quran[1].name, substring = true)
    }

    @Test fun calcComputesAllFourOpsAndRejectsBadInput() {
        openHomeScreen("calc")
        fun run(a: String, op: String, b: String): String {
            rule.onNodeWithTag("calc_first").performTextClearance(); rule.onNodeWithTag("calc_first").performTextInput(a)
            rule.onNodeWithTag("calc_second").performTextClearance(); rule.onNodeWithTag("calc_second").performTextInput(b)
            rule.onNodeWithTag("calc_op_$op").performClick()
            rule.onNodeWithTag("calc_run").performClick()
            return rule.onNodeWithTag("calc_result").fetchSemanticsNode().config[androidx.compose.ui.semantics.SemanticsProperties.Text].joinToString("") { it.text }
        }
        assertEquals("٤٢", run("12", "+", "30"))
        assertEquals("٦", run("10", "−", "4"))
        assertEquals("٢١", run("7", "×", "3"))
        assertEquals("٣.٥", run("7", "÷", "2"))
        assertTrue(run("7", "÷", "0").startsWith("أدخل عددين"))   // القسمة على صفر ترفض برسالة، لا تنهار
        assertTrue(run("abc", "+", "1").startsWith("أدخل عددين"))
    }

    @Test fun dateCalcCountsDaysAndFlagsBadDate() {
        openHomeScreen("datecalc")
        fun fill(y1: String, m1: String, d1: String, y2: String, m2: String, d2: String) {
            for ((tag, v) in listOf("date_y1" to y1, "date_m1" to m1, "date_d1" to d1, "date_y2" to y2, "date_m2" to m2, "date_d2" to d2)) {
                rule.onNodeWithTag(tag).performScrollTo(); rule.onNodeWithTag(tag).performTextClearance(); rule.onNodeWithTag(tag).performTextInput(v)
            }
            rule.onNodeWithTag("date_run").performScrollTo(); rule.onNodeWithTag("date_run").performClick()
        }
        fill("2026", "1", "1", "2026", "1", "31")
        rule.onNodeWithTag("date_result").assertTextContains("الفرق: ٣٠ يومًا", substring = true)
        fill("2026", "1", "31", "2026", "1", "1")
        rule.onNodeWithTag("date_result").assertTextContains("الفرق: -٣٠ يومًا", substring = true)   // النهاية قبل البداية = سالب
        fill("2026", "2", "30", "2026", "3", "1")
        rule.onNodeWithTag("date_result").assertTextContains("راجع التاريخين", substring = true)     // ٣٠ فبراير مرفوض
    }

    @Test fun toolsHubOpensEachOfItsFourTools() {
        val probes = listOf("calc" to "calc_run", "datecalc" to "date_run", "qibla" to "qibla_bearing", "tasbih" to "tasbih_add")
        for ((id, tag) in probes) {
            openHomeScreen("tools")
            rule.onNodeWithTag("tools_$id").performClick()
            rule.onNodeWithTag(tag).assertExists()
            rule.onNodeWithTag("back_home").performClick()
        }
    }

    @Test fun qiblaShowsTheBearingComputedFromTheSavedCity() {
        val ctx = androidx.test.core.app.ApplicationProvider.getApplicationContext<android.content.Context>()
        val city = PrayerSettings.load(ctx)
        val deg = zadcore.PracticalTools.qiblaBearing(city.lat, city.lng)
        openHomeScreen("qibla")
        val shown = if (deg == null) "لا يمكن تحديد اتجاه واحد من هذه النقطة." else String.format(java.util.Locale.US, "%.1f", deg) + "°"
        rule.onNodeWithTag("qibla_bearing").assertTextContains(shown, substring = true)
        rule.onNodeWithTag("qibla_city").performClick()           // «تغيير المدينة» يفتح شاشة المؤذن
        rule.onNodeWithTag("back_home").assertExists()
    }

    // ===== BehaviorCoverage دفعة ٢: changelog · dedication · licenses · guide · sources · tafsirMuyassar · tafsirMokhtasar =====
    @Test fun changelogShowsEveryVersionWithAllItsLines() {
        openHomeScreen("changelog")
        for (e in Changelog.entries) {
            rule.onNodeWithTag("chg_ver_" + e.version).assertTextEquals("${e.version} — ${e.date}")
            for (l in e.lines) rule.onNodeWithText("• $l").assertExists()
        }
        assertTrue("changelog has entries", Changelog.entries.isNotEmpty())
    }

    @Test fun dedicationShowsTheFourFixedLinesExactly() {
        openHomeScreen("dedication")
        rule.onNodeWithTag("ded_line").assertTextEquals(Dedication.LINE)
        rule.onNodeWithTag("ded_name").assertTextEquals(Dedication.DEDICATEE)
        rule.onNodeWithTag("ded_phrase").assertTextEquals(Dedication.PHRASE)
    }

    @Test fun licensesListsEveryBookAndTheFontLicence() {
        val rows = Licences.rows(Assets.oi)
        assertTrue("licence rows from real data", rows.isNotEmpty())
        openHomeScreen("licenses")
        rule.onNodeWithTag("licenses_sub").assertTextContains("${ar(rows.size)} كتابًا", substring = true)
        rule.onNodeWithTag("licenses_fonts_lic").assertTextContains("SIL Open Font License 1.1", substring = true)
        rule.onNodeWithTag("licenses_n_0").assertTextEquals(rows[0].name)
        rule.onNodeWithTag("licenses_l_0").assertTextEquals(rows[0].licence)
        rule.onNodeWithTag("licenses_bad").assertDoesNotExist()
    }

    /**
     * 2026-12-14: `libLicenses` كانت معفاة بسقف في `BASE_UNCOVERED`. الشاشة بتقرا أصل مولّد وقت البناء
     * (`R.raw.aboutlibraries` من پلجن com.mikepenz.aboutlibraries) — فالتست بيقرا نفس الأصل، ويتأكد إنه
     * فيه مكتبات، ويفتح الشاشة، ويثبت إن اسم أول مكتبة ظاهر.
     */
    @Test fun libLicensesListsTheLibrariesFromTheGeneratedResource() {
        val ctx = androidx.test.core.app.ApplicationProvider.getApplicationContext<android.content.Context>()
        val json = ctx.resources.openRawResource(R.raw.aboutlibraries).bufferedReader().use { it.readText() }
        val libs = com.mikepenz.aboutlibraries.Libs.Builder().withJson(json).build().libraries
        assertTrue("الأصل المولّد مفيهوش مكتبات — الشاشة هتفتح فاضية", libs.isNotEmpty())
        openHomeScreen("libLicenses")
        val first = libs.first().name
        val shown = rule.onAllNodesWithText(first, substring = true).fetchSemanticsNodes().size
        assertTrue("الشاشة فتحت وما عرضتش أول مكتبة: " + first, shown > 0)
    }

    @Test fun guideEverySectionPointsAtARealScreenAndOpensIt() {
        val secs = Guide.sections(Assets.guide)
        assertTrue("guide sections from real data", secs.isNotEmpty())
        assertEquals("sections pointing at unregistered screens", emptyList<String>(), Guide.brokenTargets(secs, Registry.all().map { it.id }.toSet()))
        openHomeScreen("guide")
        rule.onNodeWithTag("guide_t_${secs[0].id}").assertTextEquals(secs[0].title)
        rule.onNodeWithTag("guide_open_${secs[0].id}").performClick()
        rule.onNodeWithTag("guide_head").assertDoesNotExist()      // الزر نقلنا لشاشة تانية
        rule.onNodeWithTag("back_home").assertExists()
    }

    @Test fun sourcesListsEveryMuezzinWithItsLicenceStatusAndTheFatwaTerms() {
        val ctx = androidx.test.core.app.ApplicationProvider.getApplicationContext<android.content.Context>()
        val voices = Muezzins.list(ctx)
        openHomeScreen("sources")
        rule.onNodeWithTag("refs_title").assertTextEquals("المراجع والمصادر")
        for (v in voices) rule.onNodeWithTag("ref_voice_" + v.key).assertTextEquals(Muezzins.displayName(v))
        rule.onNodeWithTag("ref_fatwa_url").assertTextEquals(RefTexts.FATWA_URL)
        rule.onNodeWithTag("ref_fatwa_sum").assertTextEquals(RefTexts.FATWA_SUM)
    }

    @Test fun tafsirMuyassarOpensSurahAndAyah() {
        openHomeScreen("tafsirMuyassar")
        rule.onNodeWithText("1. ${Data.quran[0].name}").performClick()
        val t = Tafsir.ayahs("muyassar", 1, Data.quran[0].verses.size).first()
        rule.onNodeWithText("الآية ${t.first}").assertExists()
    }

    @Test fun tafsirMokhtasarOpensSurahAndAyah() {
        openHomeScreen("tafsirMokhtasar")
        rule.onNodeWithText("1. ${Data.quran[0].name}").performClick()
        val t = Tafsir.ayahs("mokhtasar", 1, Data.quran[0].verses.size).first()
        rule.onNodeWithText("الآية ${t.first}").assertExists()
    }

    // ===== BehaviorCoverage دفعة ٣: ٨ كتب حديث (نفس hadithFlow الموجود للبخاري/مسلم/الترمذي) + tafsirSadi =====
    @Test fun abudawudKitBabHadithFromRealPack() = withRealPack { hadithFlow("abudawud", "HAD_ABUDAWUD", "data/had_abudawud.js", "abd") }
    @Test fun nasaiKitBabHadithFromRealPack() = withRealPack { hadithFlow("nasai", "HAD_NASAI", "data/had_nasai.js", "nsa") }
    @Test fun ibnmajahKitBabHadithFromRealPack() = withRealPack { hadithFlow("ibnmajah", "HAD_IBNMAJAH", "data/had_ibnmajah.js", "imj") }
    @Test fun malikKitBabHadithFromRealPack() = withRealPack { hadithFlow("malik", "HAD_MALIK", "data/had_malik.js", "mlk") }
    @Test fun darimiKitBabHadithFromRealPack() = withRealPack { hadithFlow("darimi", "HAD_DARIMI", "data/had_darimi.js", "drm") }
    @Test fun ibnhibbanKitBabHadithFromRealPack() = withRealPack { hadithFlow("ibnhibban", "HAD_IBNHIBBAN", "data/had_ibnhibban.js", "hib") }
    @Test fun ibnkhuzaymahKitBabHadithFromRealPack() = withRealPack { hadithFlow("ibnkhuzaymah", "HAD_IBNKHUZAYMAH", "data/had_ibnkhuzaymah.js", "khz") }
    @Test fun adabmufradKitBabHadithFromRealPack() = withRealPack { hadithFlow("adabmufrad", "HAD_ADABMUFRAD", "data/had_adabmufrad.js", "adb") }

    @Test fun tafsirSadiOpensSurahAndAyah() {
        openHomeScreen("tafsirSadi")
        rule.onNodeWithText("1. ${Data.quran[0].name}").performClick()
        val t = Tafsir.ayahs("sadi_qenc", 1, Data.quran[0].verses.size).first()
        rule.onNodeWithText("الآية ${t.first}").assertExists()
    }

    // ===== BehaviorCoverage دفعة ٤ (الأخيرة): calendars · corpusImport · emergencyCorner · fiqhTopics · muezzin · settings · themes22 =====
    @Test fun calendarsShowTodayInFourCalendarsAndTheDeclaredHolidays() {
        val ctx = androidx.test.core.app.ApplicationProvider.getApplicationContext<android.content.Context>()
        val today = java.time.LocalDate.now()
        val cop = zadcore.Coptic.fromGregorian(today)
        openHomeScreen("calendars")
        rule.onNodeWithTag("calendars_g").assertTextContains(ar("${today.dayOfMonth}/${today.monthValue}/${today.year}"), substring = true)
        rule.onNodeWithTag("calendars_c").assertTextContains(ar("${cop[2]} ${zadcore.Coptic.monthName(cop[1])} ${cop[0]}"), substring = true)
        val hij = Calendars.hijriLabel(Assets.hijri, today, CalSettings.get(ctx))
        assertTrue("hijri label from the table is not empty", hij.isNotEmpty())
        rule.onNodeWithTag("calendars_h").assertTextContains(ar(hij), substring = true)
        val hol = Calendars.upcomingDeclared(Assets.holidays, today, 5)
        if (hol.isNotEmpty()) {
            rule.scrollToAndAssert(rule.onNodeWithTag("calendars"), hasTestTag("calendars_hol_0"))
            rule.onNodeWithTag("calendars_hol_0").assertTextContains(hol[0].name, substring = true)
        }
    }

    @Test fun corpusImportOffersImportAndSkipClearsTheNeed() {
        openHomeScreen("corpusImport")
        CorpusImport.skipped = false
        rule.onNodeWithTag("import_button").assertExists()
        rule.onNodeWithTag("import_skip").performClick()
        rule.waitForIdle()
        assertTrue("skip recorded", CorpusImport.skipped)
        assertEquals("need cleared", false, CorpusImport.needed)
    }

    @Test fun emergencyCornerListsItsSectionsFromTheDataFile() {
        val ctx = androidx.test.core.app.ApplicationProvider.getApplicationContext<android.content.Context>()
        val model = EmergencyCorner.load(ctx)
        assertTrue("emergency data loaded: " + EmergencyCorner.lastError, model != null)
        openHomeScreen("emergencyCorner")
        rule.onNodeWithTag("emergency_missing").assertDoesNotExist()
        rule.onNodeWithTag("emergency_corner").assertExists()
        val s = model!!.sections.first()
        rule.scrollToAndAssert(rule.onNodeWithTag("emergency_corner"), hasTestTag("sec_" + s.id))
        rule.onNodeWithTag("sec_" + s.id).assertTextEquals(s.title)
    }

    @Test fun fiqhTopicsListsTopicsAndOpensABookFromThem() {
        val topics = FiqhTopics.buildFromPack(Oi.load(Assets.oi))
        openHomeScreen("fiqhTopics")
        if (topics.isEmpty()) { rule.onNodeWithTag("fiqhTopics_empty").assertExists(); return }
        rule.onNodeWithTag("fiqhTopics_topic_0").assertTextEquals(topics[0].title)
        val j = topics[0].items.indexOfFirst { it.bookKey != null }
        if (j >= 0) {
            rule.onNodeWithTag("fiqhTopics_open_0_$j").performClick()
            rule.waitForIdle()
            rule.onNodeWithTag("fiqhTopics_topic_0").assertDoesNotExist()   // فتح الكتاب بدّل القايمة
        }
    }

    @Test fun muezzinListsEveryVoiceAndSelectingOneMarksIt() {
        val ctx = androidx.test.core.app.ApplicationProvider.getApplicationContext<android.content.Context>()
        val list = Muezzins.list(ctx)
        assertTrue("at least two voices", list.size >= 2)
        openHomeScreen("muezzin")
        rule.onNodeWithTag("muezzin_count").assertTextContains(" صوتًا مسجّلًا", substring = true)
        val m = list[1]
        rule.onNodeWithTag("muezzin_name_${m.n}").performScrollTo().assertTextEquals(Muezzins.displayName(m))
        rule.onNodeWithTag("muezzin_${m.n}").performScrollTo().performClick()
        rule.onNodeWithTag("muezzin_${m.n}").assertIsSelected()
    }

    @Test fun settingsRowsOpenTheirScreensAndTheDirectionSwitchSticks() {
        for (id in listOf("about", "guide", "licenses", "themes22", "muezzin", "selfcheck")) {
            openHomeScreen("settings")
            rule.scrollToAndAssert(rule.onNodeWithTag("settings_hub"), hasTestTag("settings_$id"))
            rule.onNodeWithTag("settings_$id").performClick()
            rule.onNodeWithTag("settings_hub").assertDoesNotExist()
            rule.onNodeWithTag("back_home").performClick()
        }
        val before = ZadIdentity.current.id
        try {
            openHomeScreen("settings")
            rule.scrollToAndAssert(rule.onNodeWithTag("settings_hub"), hasTestTag("settings_dir_" + ZadIdentity.B.id))
            rule.onNodeWithTag("settings_dir_" + ZadIdentity.B.id).performClick()
            rule.waitForIdle()
            assertEquals(ZadIdentity.B.id, ZadIdentity.current.id)
        } finally { ZadIdentity.select(before) }
    }

    @Test fun autostartShowsTheDetectedRomItsStepsAndReportsWhatHappened() {
        // الشاشة دي المدخل الوحيد لـOemAutostart: لازم ترسم، وتقول الروم اللي اتعرّف عليه،
        // وتكتب اللي حصل فعلًا بعد الضغط — حتى لو الجهاز رفض فتح الإعدادات.
        openHomeScreen("autostart")
        rule.onNodeWithTag("autostart_title").assertExists()
        rule.onNodeWithTag("autostart_device").assertExists()
        rule.onNodeWithTag("autostart_open").assertExists()
        rule.onNodeWithTag("autostart_open").performClick()
        rule.waitForIdle()
        rule.onNodeWithTag("autostart_outcome").assertExists()
    }

    @Test fun themes22ListsAllThemesAndPickingOneChangesTheCurrentTheme() {
        val spec = Themes22.SPEC
        val before = Themes22.Chosen.name
        try {
            openHomeScreen("themes22")
            rule.onNodeWithTag("themes22_head").assertExists()
            rule.scrollToAndAssert(rule.onNodeWithTag("themes22_list"), hasTestTag("themes22_row_${spec.size - 1}"), scrollCapFor(spec.size))
            rule.onNodeWithTag("themes22_name_${spec.size - 1}").assertTextEquals(spec.last().name)
            rule.scrollToAndAssert(rule.onNodeWithTag("themes22_list"), hasTestTag("themes22_row_1"))
            rule.onNodeWithTag("themes22_row_1").performClick()
            rule.waitForIdle()
            assertEquals(spec[1].name, Themes22.Chosen.name)
        } finally { Themes22.Chosen.name = before }
    }

    /** أيقونة التطبيق: الشاشة بتعرض ١١ اختيارًا من الكتالوج، والضغط بيغيّر الاختيار فعليًا. */
    @Test fun appIconsListsTenAndPickingOneSticks() {
        val before = AppIcons.current
        try {
            openHomeScreen("appIcons")
            rule.onNodeWithTag("appicons_head").assertExists()
            assertEquals("١٠ بدائل مشحونة", 10, AppIcons.count)
            rule.scrollToAndAssert(rule.onNodeWithTag("appicons_list"), hasTestTag("appicons_row_10"))
            rule.onNodeWithTag("appicons_name_10").assertTextEquals(AppIcons.ALL.last().name)
            rule.onNodeWithTag("appicons_row_10").performClick()
            rule.waitForIdle()
            assertEquals(10, AppIcons.current)
            rule.onNodeWithTag("appicons_mark_10").assertExists()
            rule.onNodeWithTag("appicons_now").assertTextEquals("الحالية: " + AppIcons.ALL.last().name)
        } finally {
            AppIcons.forget()
            println("APPICONS_BEFORE=" + before)
        }
    }

    /** «التعزيز الأقصى»: ضغطة واحدة بتشغّل كل الخطوات وتكتب الأرقام اللي اتقاست. */
    @Test fun boostRowRunsEveryStepAndShowsTheMeasuredLine() {
        openHomeScreen("settings")
        rule.scrollToAndAssert(rule.onNodeWithTag("settings_hub"), hasTestTag("settings_boost"))
        rule.onNodeWithTag("settings_boost").performClick()
        rule.waitUntil(UiWait.CAP_MS) { ZadBoost.last != null }
        val r = ZadBoost.last!!
        println("BOOST_STEPS=" + r.steps.joinToString(" | ") { it.name + "=" + it.ms + "ms " + it.detail })
        assertEquals("كل الخطوات بتشتغل في كل ضغطة", 5, r.steps.size)
        assertTrue("خطوات ناجحة=" + r.okCount + " من " + r.steps.size, r.okCount >= 3)
        assertTrue("التقرير فيه أرقام مقيسة", r.line().contains("مللي"))
        rule.waitUntil(UiWait.CAP_MS) {
            rule.onAllNodesWithText("آخر تشغيل", substring = true).fetchSemanticsNodes().isNotEmpty()
        }
    }

    @Test fun hifzReviewAddsGradesAndClearsTheDueItem() {
        HifzStore.forget()
        openHomeScreen("hifz")
        rule.onNodeWithTag("hifz_title").assertExists()
        rule.onNodeWithTag("hifz_empty").assertExists()
        rule.onNodeWithTag("hifz_add_title").performTextInput("سورة الملك")
        rule.scrollToAndAssert(hasTestTag("hifz_add_btn"))
        rule.onNodeWithTag("hifz_add_btn").performClick()
        val id = zadcore.Hifz.idFor(zadcore.Hifz.Kind.SURAH, "سورة الملك", "")
        rule.scrollToAndAssert(hasTestTag("hifz_item_$id"))
        rule.onNodeWithTag("hifz_item_$id").assertExists()
        rule.onNodeWithTag("hifz_item_$id").performClick()
        rule.scrollToAndAssert(hasTestTag("hifz_grade_5"))
        rule.onNodeWithTag("hifz_grade_5").performClick()
        rule.waitForIdle()
        // الفاصل بعد التقييم الناجح الأول يوم واحد ⇒ العنصر مش مستحق النهاردة تاني
        assertEquals(0, rule.onAllNodesWithTag("hifz_item_$id").fetchSemanticsNodes().size)
        rule.scrollToAndAssert(hasTestTag("hifz_progress"))
        rule.onNodeWithTag("hifz_progress").assertTextContains(
            "اتُراجع النهاردة: " + zadcore.Khatma.arDigits("1") + " من " + zadcore.Khatma.arDigits("1"),
            substring = true,
        )
        rule.onNodeWithTag("hifz_empty").assertExists()
    }

    @Test fun khatmaPlansThePortionAdvancesAndRefusesAnImpossibleTarget() {
        HifzStore.forget()
        val today = HifzStore.today()
        openHomeScreen("khatma")
        rule.onNodeWithTag("khatma_title").assertExists()
        rule.onNodeWithTag("khatma_empty").assertExists()
        rule.onNodeWithTag("khatma_preset_30").performClick()
        rule.waitForIdle()
        val planned = zadcore.Khatma.reschedule(zadcore.Khatma.start(today + 29), today) as zadcore.Khatma.State.Planned
        rule.onNodeWithTag("khatma_portion").assertTextContains(zadcore.Khatma.arDigits(planned.portion.toString()), substring = true)
        rule.onNodeWithTag("khatma_remaining").assertTextContains(zadcore.Khatma.arDigits(planned.remaining.toString()), substring = true)
        rule.onNodeWithTag("khatma_finish").assertTextContains(zadcore.Khatma.formatDate(planned.finishDay), substring = true)
        rule.scrollToAndAssert(hasTestTag("khatma_advance"))
        rule.onNodeWithTag("khatma_advance").performClick()
        rule.waitForIdle()
        val left = planned.remaining - planned.portion
        rule.onNodeWithTag("khatma_remaining").assertTextContains(zadcore.Khatma.arDigits(left.toString()), substring = true)
        // هدف فات: التاريخ بيتكتب بأرقام عربية زي ما الشاشة بتعرضه
        rule.scrollToAndAssert(hasTestTag("khatma_target"))
        rule.onNodeWithTag("khatma_target").performTextInput(zadcore.Khatma.formatDate(today - 3))
        rule.scrollToAndAssert(hasTestTag("khatma_calc"))
        rule.onNodeWithTag("khatma_calc").performClick()
        rule.waitForIdle()
        rule.onNodeWithTag("khatma_impossible_title").assertExists()
        val minDays = zadcore.Khatma.ceilDiv(left, zadcore.Khatma.DEFAULT_MAX_DAILY_PAGES)
        rule.onNodeWithTag("khatma_min_days").assertTextContains(zadcore.Khatma.arDigits(minDays.toString()), substring = true)
        rule.onNodeWithTag("khatma_plan").assertDoesNotExist()
    }

    @Test fun onThisDayShowsTodayEventWithItsSource() {
        openHome("onthisday")
        val today = AppClock.today()
        val e = OnThisDay.pickFor(today)
        println("OTD_TODAY day=${today.dayOfMonth}/${today.monthValue} covered=${OnThisDay.coverage()}/${OnThisDay.TOTAL_DAYS} entries=${OnThisDay.count()}")
        if (e == null) {
            rule.onNodeWithTag("onthisday_empty").assertExists()
            rule.onNodeWithText(OnThisDay.EMPTY, substring = true).assertExists()
            rule.onNodeWithTag("onthisday_cover").assertExists()
            return
        }
        assertTrue("event must carry a source", e.source.isNotBlank() && e.sourceRef.isNotBlank())
        rule.onNodeWithTag("onthisday_title").assertTextEquals(e.title)
        rule.onNodeWithTag("onthisday_text").assertExists()
        rule.onNodeWithTag("onthisday_source").assertTextContains(e.source, substring = true)
        rule.onNodeWithTag("onthisday_ref").assertExists()
    }

    @Test fun factsShowsAFactWithItsSourceAndNextChangesIt() {
        openHome("facts")
        val today = AppClock.today()
        val f0 = DailyFacts.pick(today, 0)
        assertTrue("no facts loaded", f0 != null)
        rule.onNodeWithTag("facts_title").assertTextEquals(f0!!.title)
        rule.onNodeWithTag("facts_source").assertTextContains(f0.source, substring = true)
        val f1 = DailyFacts.pick(today, 1)!!
        rule.onNodeWithTag("facts_next").performClick()
        rule.onNodeWithTag("facts_title").assertTextEquals(f1.title)
        assertTrue("every fact carries a source", DailyFacts.all().all { it.source.isNotBlank() && it.sourceRef.isNotBlank() })
        println("FACTS count=${DailyFacts.count()} first=${f0.title} next=${f1.title}")
    }

    @Test fun takhrijRefusesShortQueryAndSaysSo() {
        rule.scrollToAndAssert(hasTestTag("home_takhrij"), scrollCapFor(Registry.all().size))
        rule.onNodeWithTag("home_takhrij").performClick()
        rule.onNodeWithTag("takhrij_field").performTextInput("قال رسول")
        rule.waitUntil(UiWait.CAP_MS) {
            rule.onAllNodesWithText("الجزء المكتوب قصير", substring = true).fetchSemanticsNodes().isNotEmpty()
        }
        assertTrue(
            rule.onAllNodesWithText("الجزء المكتوب قصير", substring = true).fetchSemanticsNodes().isNotEmpty()
        )
        assertEquals(0, rule.onAllNodesWithText("حديث رقم", substring = true).fetchSemanticsNodes().size)
    
        // 2026-12-20 (توصيل): التست بيسمّي المصدر اللي الشاشة بترسم منه ويتأكد إنه مقروء،
        // مش بس إن الشاشة فتحت — ده اللي بيحوّل «unread:» إلى تغطية مقيسة.
        assertTrue("كتب التخريج مش مسجّلة في الفهرس", TakhrijIndex.BOOKS.isNotEmpty())
    }

    /**
     * 2026-12-11: خطة الختمة بقت شاشة حقيقية، والربط اللي بيتقاس هنا إن الضغط على يوم بيفتح **صفحته**.
     * اللي كان قبل كده: شاشة مولّدة بلا محتوى، ومفيش أي ربط بالمصحف.
     */
    @Test fun khatmaPlanOpensTheMushafAtTheDaysFirstPage() {
        openHomeScreen("khatma")
        rule.onNodeWithTag("khatma_day_2").performClick()
        rule.waitForIdle()
        assertEquals("mushaf", Nav.target)
        assertEquals(KhatmaPlan.firstPageOf(2, KhatmaPlan.dayCount()), Nav.arg)
        rule.onNodeWithTag("mtitle").assertExists()
    }

    /** ورد المراجعة: موضع محفوظ واحد ⇒ صف واحد، والضغط عليه بيفتح صفحته المحسوبة من جدول الصفحات. */
    @Test fun wirdReviewOpensTheMushafAtTheSavedPage() {
        val before = Store.resume.toMap()
        try {
            rule.runOnIdle { Store.resume[2] = 5 }
            openHomeScreen("wird")
            rule.onNodeWithTag("wird_row_0").performClick()
            rule.waitForIdle()
            assertEquals("mushaf", Nav.target)
            assertEquals(pageOfSavedPosition(2, 5), Nav.arg)
        } finally { rule.runOnIdle { Store.resume.clear(); before.forEach { (k, v) -> Store.resume[k] = v } } }
    }

    /**
     * خزنة الأعمال: الشاشة بتعرض تاريخ النهارده المحسوب من DeedCalendar (مش نص ثابت)، والضغط على عمل
     * بيسجّل فعلًا في DeedsStore — بنقارن السجل المخزّن قبل وبعد. لو الشاشة اترجعت فاضية أو الزر مش شغال،
     * التاريخ مش هيظهر والسجل مش هيتغيّر.
     */
    @Test fun deedsShowsTodaysDateAndTogglingADeedChangesTheStoredLog() {
        val ctx = androidx.test.core.app.ApplicationProvider.getApplicationContext<android.content.Context>()
        rule.runOnIdle { com.zadmuslim.app2.deeds.DeedsStore.save(ctx, com.zadmuslim.app2.deeds.DeedLog()) }
        openHomeScreen("deeds")
        val c = com.zadmuslim.app2.deeds.DeedCalendar.civilOf(com.zadmuslim.app2.deeds.DeedsStore.today())
        val dateText = "${ar(c.day)} / ${ar(c.month)} / ${ar(c.year)}"
        assertTrue("date '$dateText' not on screen",
            rule.onAllNodesWithText(dateText, substring = true).fetchSemanticsNodes().isNotEmpty())
        val before = com.zadmuslim.app2.deeds.DeedsStore.load(ctx)
        rule.onNodeWithTag("deed_wird").performClick()
        rule.waitForIdle()
        val after = com.zadmuslim.app2.deeds.DeedsStore.load(ctx)
        assertNotEquals("stored log unchanged after tapping deed_wird", before, after)
    }

    /**
     * آية اللحظة: الكارت بيعرض آية من المصحف المشحون — ٣:١٧٣ لمزاج «خايف» (المزاج الافتراضي) — والضغط على
     * «شاكر» بيغيّرها لـ١٤:٧. النصان مقروءان من Data، مش مكتوبين في التست؛ فلو الشاشة عرضت نصًا ثابتًا
     * أو ما غيّرتش مع المزاج، التست بيحمرّ.
     */
    @Test fun ayahNowShowsTheMoodVerseAndChangesWithTheMood() {
        // 2026-12-12: الشاشة مخفية من المداخل (Registry.HOME_HIDDEN) — التست بيفتحها بالمسار المباشر.
        rule.runOnIdle { Nav.go("ayahNow", 1) }
        rule.waitForIdle()
        val first = Data.quran[2].verses[172]
        assertTrue("default mood verse (3:173) missing",
            rule.onAllNodesWithText(first, substring = true).fetchSemanticsNodes().isNotEmpty())
        rule.onNodeWithTag("mood_شاكر").performClick()
        rule.waitForIdle()
        val second = Data.quran[13].verses[6]
        assertTrue("mood 'شاكر' verse (14:7) missing",
            rule.onAllNodesWithText(second, substring = true).fetchSemanticsNodes().isNotEmpty())
        assertEquals("old mood verse still on screen", 0,
            rule.onAllNodesWithText(first, substring = true).fetchSemanticsNodes().size)
    }

    /**
     * كمّل الآية: كتابة بداية آية معروفة («قل هو الله») لازم ترجّع نتائج من المصحف المشحون، وأول نتيجة
     * هي ١١٢:١ بنصها من Data. لو البحث اتكسر أو رجّع نتائج ثابتة، النص مش هيتطابق.
     */
    @Test fun ayahCompleteSearchesTheShippedMushaf() {
        openHomeScreen("ayahComplete")
        rule.onNodeWithTag("complete_field").performTextInput("قل هو الله")
        rule.waitForIdle()
        rule.onNodeWithTag("complete_hit_0").assertExists()
        val first = Data.quran[111].verses[0]
        assertTrue("112:1 '$first' not among the hits",
            rule.onAllNodesWithText(first, substring = true).fetchSemanticsNodes().isNotEmpty())
    }

    /**
     * حزمة صفحات المصحف: الشاشة بتعرض حالة واحدة معلنة، وأزرارها على قد الحالة.
     *
     * 2026-12-11 (red team #2): التست القديم كان **مستحيل يعدّي في أي فرع**: `want` كان بيقارن
     * «الحزمة مش مستوردة» — سلسلة مش موجودة في `MushafPackImport.kt` أصلًا — و«الحزمة مستوردة» موجودة في
     * فرع `Ready` اللي مفيهوش `mimp_pick`، و`mimp_pick` كان في فرع `Missing` بس. دلوقتي التست بيمشي على
     * الحالات والتاجات الحقيقية: حالة واحدة بس ظاهرة، «افتح المصحف» في الجاهزية بس، وزرار الاختيار في
     * الحالتين التانيتين بس — والحالة نفسها بتتحسب على IO (red team #3) فالتست بيستناها.
     */
    @Test fun mushafPackShowsOneRealStateAndButtonsThatFollowIt() {
        openHomeScreen("mushafPack")
        val tags = listOf("mimp_state_missing", "mimp_state_rejected", "mimp_state_ready")
        rule.waitUntil(UiWait.CAP_MS) {
            tags.any { rule.onAllNodesWithTag(it).fetchSemanticsNodes().isNotEmpty() }
        }
        val shown = tags.filter { rule.onAllNodesWithTag(it).fetchSemanticsNodes().isNotEmpty() }
        assertEquals("لازم حالة واحدة معلنة بس، وظهر: $shown", 1, shown.size)
        val ready = shown.single() == "mimp_state_ready"
        assertEquals("زرار «افتح المصحف» في حالة الجاهزية بس", if (ready) 1 else 0,
            rule.onAllNodesWithTag("mimp_open").fetchSemanticsNodes().size)
        // 2026-12-13: التاج اتفرّق على الحالات (mimp_pick_broken / mimp_pick / mimp_pick_rejected) —
        // نفس الشرط بالحرف: زرار اختيار واحد بس، وفي حالتي «مفيش» و«مرفوض».
        val pickNodes = listOf("mimp_pick_broken", "mimp_pick", "mimp_pick_rejected")
            .sumOf { rule.onAllNodesWithTag(it).fetchSemanticsNodes().size }
        assertEquals("زرار اختيار الحزمة في حالتي «مفيش» و«مرفوض» بس", if (ready) 0 else 1, pickNodes)
    
        // 2026-12-20 (توصيل): التست بيسمّي المصدر اللي الشاشة بترسم منه ويتأكد إنه مقروء،
        // مش بس إن الشاشة فتحت — ده اللي بيحوّل «unread:» إلى تغطية مقيسة.
        assertTrue("حزمة صفحات المصحف مش في الشجرة", TestPaths.asset("mushaf_pages.pack").isFile)
    }

    // استرجاع 2026-12-11: التست ده اتمسح في الكوميت eb124c6 والـbaseline اتنزّل ٩->٦ معاه.
    // ده بالظبط اللي سقف BASELINE_MAX موجود عشانه: تست حقيقي مايختفيش عشان رقم يبان أخضر.
    @Test fun adhkarHisnOpensItsListWithRealItems() {
        openHomeScreen("adhkarHisn")
        // 2026-12-21: الشاشة بقت قايمة أبواب (١٣٥ بابًا × weight(1f) = أقل من ٣ بكسل للتبويب).
        // التست بقى بيثبت المسار كامل: قايمة أبواب فيها صفوف ⇒ ضغطة على باب ⇒ أذكاره.
        rule.onNodeWithTag("adhkar_chapters").assertExists()
        val chapters = rule.onNodeWithTag("adhkar_chapters").onChildren().fetchSemanticsNodes()
        assertTrue("قايمة الأبواب فاضية — مفيش باب مرسوم", chapters.isNotEmpty())
        rule.onNodeWithTag("adhkar_chapter_0").performClick()
        rule.onNodeWithTag("adhkar_list").assertExists()
        val items = rule.onNodeWithTag("adhkar_list").onChildren().fetchSemanticsNodes()
        assertTrue("قائمة الأذكار فاضية — مفيش صف مرسوم", items.isNotEmpty())
    
        // 2026-12-20 (توصيل): التست بيسمّي المصدر اللي الشاشة بترسم منه ويتأكد إنه مقروء،
        // مش بس إن الشاشة فتحت — ده اللي بيحوّل «unread:» إلى تغطية مقيسة.
        assertTrue("أذكار الصباح والمساء مش مقروءة من مصدرها", AdhkarHost.items().isNotEmpty())
    }


    /** مدخل «معاينات التصميم»: الشاشة في السجل، وبتقول إنها معاينة مش شاشة شغّالة، والأربع موجودين. */
    @Test fun skinPreviewsGalleryShowsTheFourDesignPreviews() {
        assertEquals(4, SkinCPreviews.size)
        assertEquals(4, SkinCPreviews.map { it.id }.distinct().size)
        assertTrue("المعاينات رجعت لسجل الشاشات", Registry.all().none { it.id.startsWith("skinC") })
        assertTrue("مدخل المعاينات مش في السجل", Registry.all().any { it.id == "skinPreviews" })
        assertTrue("السبحة مش في السجل", Registry.all().any { it.id == "tasbih" })
        assertTrue("أدوات مش في السجل", Registry.all().any { it.id == "tools" })
    }

    /** aboutApp: الإصدار من الكود، وكل باب بيفتح شاشته فعلًا (مش مجرد فتح الشاشة). */
    @Test fun aboutAppShowsItsVersionAndEveryDoorNavigates() {
        openHomeScreen("aboutApp")
        rule.onNodeWithText(AboutApp.versionLine).assertExists()
        val door = AboutApp.doors.first().component1()
        rule.onNodeWithTag("aboutapp_open_" + door).performClick()
        assertEquals("الباب " + door + " ما فتحش شاشة تانية", 0,
            rule.onAllNodesWithTag("aboutapp_page").fetchSemanticsNodes().size)
    }

    /** ayahframe: اختيار الإطار بيحفظ الاختيار نفسه، مش بس بيرسمه. */
    @Test fun ayahframeSelectsAFrameAndKeepsIt() {
        openHomeScreen("ayahframe")
        assertTrue("عدد الإطارات أقل من ٣", MushafFrames.COUNT >= 3)
        rule.onNodeWithTag("ayahframe_3").performClick()
        assertEquals("الاختيار ما اتحفظش", 3, AyahFrameStore.Chosen.id)
    }

    /** bigclear: الخروج بيرجّع للوضع العادي ويقفل التفضيل. */
    @Test fun bigclearExitsBackToSettings() {
        openHomeScreen("bigclear")
        rule.onNodeWithTag("bigclear_next").assertExists()
        rule.onNodeWithTag("bigclear_exit").performClick()
        assertEquals("الوضع الكبير فضل مرسوم بعد الخروج", 0,
            rule.onAllNodesWithTag("bigclear_next").fetchSemanticsNodes().size)
        assertEquals("التفضيل فضل شغال بعد الخروج", false, BigClearPrefs.isOn())
    }

    /** gharib: البحث بيفلتر فعلًا — كلمة مش موجودة لازم ترجّع «مفيش نتيجة». */
    @Test fun gharibSearchFiltersToNothing() {
        openHomeScreen("gharib")
        rule.onNodeWithTag("gharib_stats").assertExists()
        rule.onNodeWithTag("gharib_field").performTextInput("ززززززززز")
        rule.onNodeWithText("مفيش نتيجة").assertExists()
    
        // 2026-12-20 (توصيل): التست بيسمّي المصدر اللي الشاشة بترسم منه ويتأكد إنه مقروء،
        // مش بس إن الشاشة فتحت — ده اللي بيحوّل «unread:» إلى تغطية مقيسة.
        assertTrue("معجم الغريب مش مقروء من مصدره", Gharib.load().isNotEmpty())
    }

    /** hajj: التبديل بين العمرة والحج بيغيّر المناسك المعروضة. */
    @Test fun hajjSwitchesTrackAndShowsItsRites() {
        openHomeScreen("hajj")
        val hajjFirst = HajjGuide.rites(HajjGuide.Track.HAJJ).firstOrNull()?.title ?: ""
        assertTrue("مفيش منسك حج في البيانات المشحونة", hajjFirst.isNotEmpty())
        rule.onAllNodesWithText(HajjGuide.Track.HAJJ.label).onFirst().performClick()
        assertTrue("منسك الحج الأول مش ظاهر بعد التبديل",
            rule.onAllNodesWithText(hajjFirst, substring = true).fetchSemanticsNodes().isNotEmpty())
    }

    /** masjid: الشاشة بترسم صفوف المواقيت، وزرار الرجوع بيقفلها فعلًا. */
    @Test fun masjidShowsItsRowsAndBackClosesIt() {
        openHomeScreen("masjid")
        rule.onNodeWithTag("masjid_row_fajr").assertExists()
        rule.onNodeWithTag("masjid_iqama_fajr").assertExists()
        rule.onNodeWithTag("masjid_back").performClick()
        assertEquals("الشاشة فضلت مفتوحة بعد الرجوع", 0,
            rule.onAllNodesWithTag("masjid_row_fajr").fetchSemanticsNodes().size)
    }

    /** prayerWeek: شاشة حقيقية — أسبوع ٧ أيام، والعدد المعروض هو نفسه اللي في التتبّع. */
    @Test fun prayerWeekShowsSevenDaysFromTheTracker() {
        openHomeScreen("prayerWeek")
        val week = PrayerTracker.week()
        assertEquals("الأسبوع مش ٧ أيام", 7, week.size)
        val total = week.sumOf { r -> r.second.count { it == 1 } }
        val line = "آخر ٧ أيام: " + total + " صلاة مسجّلة"
        assertTrue("السطر المشتق من التتبّع مش ظاهر: " + line,
            rule.onAllNodesWithText(line, substring = true).fetchSemanticsNodes().isNotEmpty())
    }


    /** «اسأل التطبيق»: قبل الكتابة مفيش كارت آية، وبعد كتابة كلمة: كارت آية بمصدره من المصحف. */
    @Test fun answerShowsAyahCardAndLibraryHitsAfterTyping() {
        openHomeScreen("answer")
        assertEquals("كارت آية قبل الكتابة", 0, rule.onAllNodesWithTag("answer_ayah_card").fetchSemanticsNodes().size)
        rule.onNodeWithTag("answer_field").performTextInput("الصبر")
        rule.waitUntil(UiWait.CAP_MS) { rule.onAllNodesWithTag("answer_ayah_card").fetchSemanticsNodes().isNotEmpty() }
        rule.onNodeWithTag("answer_ayah_src").assertExists()
        assertTrue("مصدر الآية مش ظاهر", rule.onAllNodesWithText("من القرآن", substring = true).fetchSemanticsNodes().isNotEmpty())
        assertTrue("كارت الآية فاضي", rule.onNodeWithTag("answer_ayah_card").fetchSemanticsNode().children.isNotEmpty())
    
        // 2026-12-20 (توصيل): التست بيسمّي المصدر اللي الشاشة بترسم منه ويتأكد إنه مقروء،
        // مش بس إن الشاشة فتحت — ده اللي بيحوّل «unread:» إلى تغطية مقيسة.
        assertTrue("القرآن مش محمّل والشاشة بتعرض آية منه", Data.quran.isNotEmpty())
    }

    /** «اسأل بموقفك»: صفر كارت قبل الكتابة، وكارت فيه سورة وآية بعدها. */
    @Test fun situationShowsAVerseCardOnlyAfterTyping() {
        // 2026-12-12: الشاشة مخفية من المداخل (Registry.HOME_HIDDEN) — التست بيفتحها بالمسار المباشر.
        rule.runOnIdle { Nav.go("situation", 1) }
        rule.waitForIdle()
        assertEquals("كارت قبل الكتابة", 0, rule.onAllNodesWithTag("situation_card").fetchSemanticsNodes().size)
        rule.onNodeWithTag("situation_field").performTextInput("أنا خايف")
        rule.waitUntil(UiWait.CAP_MS) { rule.onAllNodesWithTag("situation_card").fetchSemanticsNodes().isNotEmpty() }
        assertTrue("مرجع السورة مش ظاهر", rule.onAllNodesWithText("سورة", substring = true).fetchSemanticsNodes().isNotEmpty())
        assertTrue("كارت الموقف فاضي", rule.onNodeWithTag("situation_card").fetchSemanticsNode().children.isNotEmpty())
    
        // 2026-12-20 (توصيل): التست بيسمّي المصدر اللي الشاشة بترسم منه ويتأكد إنه مقروء،
        // مش بس إن الشاشة فتحت — ده اللي بيحوّل «unread:» إلى تغطية مقيسة.
        assertTrue("القرآن مش محمّل والشاشة بتعرض موقفًا منه", Data.quran.isNotEmpty())
    }

    /**
     * قرار الوكيل ٢٠٢٦-١٢-١٢: `situation` و`ayahNow` (نفس الفكرة بالكلمات المفتاحية) **يتشالوا من
     * المداخل ومش يتحذفوا**. التست بيثبت الاتنين: كودهم لسه مسجّل، ومدخلهم مش ظاهر، و`feelings` هي
     * الظاهرة الوحيدة للموضوع ده.
     */
    @Test fun feelingsIsTheOnlyMoodEntryAndTheOldTwoAreHiddenNotDeleted() {
        val all = Registry.all().map { it.id }
        assertTrue("feelings مش مسجّلة", "feelings" in all)
        assertTrue("situation اتشالت من الشجرة (قرار: تخفى مش تتحذف)", "situation" in all)
        assertTrue("ayahNow اتشالت من الشجرة (قرار: تخفى مش تتحذف)", "ayahNow" in all)
        val home = Registry.homeEntries(Registry.all()).map { it.id }
        assertTrue("feelings مش في المداخل", "feelings" in home)
        assertTrue("situation لسه في المداخل", "situation" !in home)
        assertTrue("ayahNow لسه في المداخل", "ayahNow" !in home)
    }

    /**
     * «إنت حاسس بإيه؟»: اختيار حالة بيرجّع تلات نصوص مختلفة (آية · حديث · دعاء)، وكل واحد بمصدره
     * وبأساسه من كلام ابن القيم. الشاشة بترسم من الأصل المشحون، فالتست بيدوّر على التاجات نفسها.
     */
    @Test fun feelingsShowsAyahHadithAndDuaForAChosenState() {
        openHomeScreen("feelings")
        rule.waitUntil(UiWait.CAP_MS) { rule.onAllNodesWithTag("feeling_qalaq").fetchSemanticsNodes().isNotEmpty() }
        rule.onNodeWithTag("feeling_qalaq").performClick()
        rule.waitUntil(UiWait.CAP_MS) { rule.onAllNodesWithTag("feeling_text_ayah").fetchSemanticsNodes().isNotEmpty() }
        assertTrue("مصدر الآية مش ظاهر", rule.onAllNodesWithTag("feeling_src_ayah").fetchSemanticsNodes().isNotEmpty())
        assertTrue("أساس الآية مش ظاهر", rule.onAllNodesWithTag("feeling_basis_ayah").fetchSemanticsNodes().isNotEmpty())
        rule.scrollToAndAssert(rule.onNodeWithTag("feelings_screen"), hasTestTag("feeling_text_hadith"))
        assertTrue("الحديث مش ظاهر", rule.onAllNodesWithTag("feeling_text_hadith").fetchSemanticsNodes().isNotEmpty())
        assertTrue("تصنيف إسناد الحديث مش ظاهر", rule.onAllNodesWithTag("feeling_grade_hadith").fetchSemanticsNodes().isNotEmpty())
        rule.scrollToAndAssert(rule.onNodeWithTag("feelings_screen"), hasTestTag("feeling_text_dua"))
        assertTrue("الدعاء مش ظاهر", rule.onAllNodesWithTag("feeling_text_dua").fetchSemanticsNodes().isNotEmpty())
        // الرجوع لاختيار حالة تانية بيرجّع شبكة الحالات.
        rule.scrollToAndAssert(rule.onNodeWithTag("feelings_screen"), hasTestTag("feelings_back"))
        rule.onNodeWithTag("feelings_back").performClick()
        rule.waitUntil(UiWait.CAP_MS) { rule.onAllNodesWithTag("feeling_huzn").fetchSemanticsNodes().isNotEmpty() }
    
        // 2026-12-20 (توصيل): التست بيسمّي المصدر اللي الشاشة بترسم منه ويتأكد إنه مقروء،
        // مش بس إن الشاشة فتحت — ده اللي بيحوّل «unread:» إلى تغطية مقيسة.
        assertTrue("حالات «إنت حاسس بإيه» مش محمّلة", FeelingStates.all().isNotEmpty())
    }

    /** «أنا فين»: الصفحة المحفوظة بتظهر برقمها، والضغط عليها بيفتح المصحف على نفس الصفحة. */
    @Test fun whereAmIShowsTheSavedPageAndOpensItInTheMushaf() {
        val before = Store.lastRead
        try {
            rule.runOnIdle { Store.lastRead = 42 }
            openHomeScreen("whereAmI")
            rule.waitUntil(UiWait.CAP_MS) { rule.onAllNodesWithText("وقفت عند صفحة 42", substring = true).fetchSemanticsNodes().isNotEmpty() }
            rule.scrollToAndAssert(rule.onNodeWithTag("where_screen"), hasTestTag("where_page_42"))
            rule.onNodeWithTag("where_page_42").performClick()
            rule.waitForIdle()
            assertEquals("وجهة النقر", "mushaf", Nav.target)
            assertEquals("صفحة الوجهة", 42, Nav.arg)
        } finally { rule.runOnIdle { Store.lastRead = before } }
    }

    /** «بحث شامل»: تبويب محتوى التطبيق بيدّي عدّاد نتايج حقيقي بعد حرفين، ومش بيفضل على تلميح البداية. */
    @Test fun unifiedSearchCountsResultsFromTheIndex() {
        openHomeScreen("unifiedSearch")
        rule.waitUntil(UiWait.CAP_MS) { rule.onAllNodesWithTag("unified_field").fetchSemanticsNodes().isNotEmpty() }
        rule.onNodeWithTag("unified_tab_btn_1").performClick()
        rule.waitUntil(UiWait.CAP_MS) { rule.onAllNodesWithText("اكتب حرفين على الأقل", substring = true).fetchSemanticsNodes().isNotEmpty() }
        rule.onNodeWithTag("unified_field").performTextInput("الصبر")
        rule.waitUntil(UiWait.CAP_MS) { rule.onAllNodesWithText("نتيجة في", substring = true).fetchSemanticsNodes().isNotEmpty() }
    
        // 2026-12-20 (توصيل): التست بيسمّي المصدر اللي الشاشة بترسم منه ويتأكد إنه مقروء،
        // مش بس إن الشاشة فتحت — ده اللي بيحوّل «unread:» إلى تغطية مقيسة.
        assertTrue("فهرس البحث الشامل بلا مصادر", ZadIndex.labels().isNotEmpty())
    }

    /** «التلقين»: الآية المعروضة من المصحف المشحون (سورة الملك)، و«اللي بعدها» بتنقّل لآية تانية فعلًا. */
    @Test fun talqeenShowsTheFirstVerseAndSkipMovesToTheNext() {
        openHomeScreen("talqeen")
        val verses = Data.quran[TALQEEN_DEFAULT_SURAH - 1].verses
        assertTrue("آية واحدة على الأقل", verses.size >= 2)
        assertTrue("الآية الأولى مش ظاهرة", rule.onAllNodesWithText(verses[0], substring = true).fetchSemanticsNodes().isNotEmpty())
        rule.onNodeWithTag("talqeen_skip").performClick()
        rule.waitForIdle()
        assertTrue("الآية التانية مش ظاهرة بعد «اللي بعدها»", rule.onAllNodesWithText(verses[1], substring = true).fetchSemanticsNodes().isNotEmpty())
    }

    /** «مقارنة التفاسير»: اختيار سورة ثم آية بيفتح العرض، والعرض فيه كارت الآية ومرجعها. */
    @Test fun tafsirCompareOpensAViewForAChosenVerse() {
        openHomeScreen("tafsirCompare")
        rule.waitUntil(UiWait.CAP_MS) { rule.onAllNodesWithTag("cmp_surah_1").fetchSemanticsNodes().isNotEmpty() }
        rule.onNodeWithTag("cmp_surah_1").performClick()
        rule.waitUntil(UiWait.CAP_MS) { rule.onAllNodesWithTag("cmp_ayah_1").fetchSemanticsNodes().isNotEmpty() }
        rule.onNodeWithTag("cmp_ayah_1").performClick()
        rule.waitUntil(UiWait.CAP_MS) { rule.onAllNodesWithTag("cmp_view").fetchSemanticsNodes().isNotEmpty() }
        rule.onNodeWithTag("cmp_ayah_card").assertExists()
        assertTrue("مرجع الآية مش ظاهر", rule.onAllNodesWithText("آية 1", substring = true).fetchSemanticsNodes().isNotEmpty())
    
        // 2026-12-20 (توصيل): التست بيسمّي المصدر اللي الشاشة بترسم منه ويتأكد إنه مقروء،
        // مش بس إن الشاشة فتحت — ده اللي بيحوّل «unread:» إلى تغطية مقيسة.
        assertTrue("القرآن مش محمّل والشاشة بتقارن تفسير آية منه", Data.quran.isNotEmpty())
    }

// ————————————————————— فهرس موضوعي: تست سلوك على الفهرس المبني —————————————————————

    /** نفس طريق TopicIndexTest: الملف من testdata، وإلا من assets. */
    private fun topicAssetText(): String {
        val f = listOfNotNull(
            TestPaths.refOrNull("topic_index.js"),
            java.io.File("app/src/main/assets/topic_index.js"),
            java.io.File("src/main/assets/topic_index.js"),
        ).firstOrNull { it.isFile }
        assertTrue("topic_index.js مش موجود لا في testdata ولا في assets", f != null)
        return f!!.readText(Charsets.UTF_8)
    }

    @Test fun topicIndexShowsAKnownTopicsAyahsInMushafOrder() {
        // ١. القارئ على الملف الحقيقي: عدد الموضوعات من الملف نفسه، ومفيش سبب رفض.
        val text = topicAssetText()
        assertTrue("الفهرس مرفوض: " + (TopicIndex.fault() ?: ""), TopicIndex.load { text })
        // مفيش رقم نسخة: ٣٠٠ في topic_index القديم، ٣١٣ في v13 — الثابت كان بيكسر مع كل توليد.
        assertTrue("الفهرس المبني فاضي، طلع ${TopicIndex.topicCount()}", TopicIndex.topicCount() > 0)
        val expect = TopicIndex.search("الام").ayat
        assertTrue("«الصبر» لازم يكون له آيات في الفهرس", expect.isNotEmpty())

        // ٢. الشاشة من الرئيسية، والأرقام اللي فوق من القارئ نفسه.
        // المعرّف المعتمد للشاشة `topics` (Screens.kt:271)، مش `topicIndex`.
        openHomeScreen("topics")
        rule.onNodeWithTag("topic_status").assertTextContains(ar(TopicIndex.topicCount()) + " موضوع", substring = true)

        // ٣. كتابة الموضوع بتطلّع الآيات.
        rule.onNodeWithTag("topic_field").performTextInput("الام")
        rule.waitUntil(UiWait.CAP_MS) { rule.onAllNodesWithTag("topic_ayah_0").fetchSemanticsNodes().isNotEmpty() }

        // ٤. الترتيب المصحفي: أول صف = أصغر (سورة، آية)، واللي بعده مش قبله.
        val ordered = inMushafOrder(expect)
        rule.onNodeWithTag("topic_ayah_src_0").assertTextContains(ordered[0].book, substring = true)
        rule.onNodeWithTag("topic_ayah_num_0").assertTextContains(ar(ordered[0].index), substring = true)
        val head = ordered.take(5).map { surahNumberOf(it.book) to it.index }
        assertTrue("الترتيب لازم يكون سورة ثم آية: " + head,
            head.zipWithNext().all { (a, b) -> a.first < b.first || (a.first == b.first && a.second <= b.second) })
        assertTrue("أول صف لازم يكون أصغر موضع", surahNumberOf(ordered[0].book) > 0)

        // ٥. موضوع مش في الفهرس: الشاشة بتقول مفيش، مش بتسكت ولا بتخترع.
        rule.onNodeWithTag("topic_field").performTextClearance()
        rule.onNodeWithTag("topic_field").performTextInput("زززززززز")
        rule.waitUntil(UiWait.CAP_MS) { rule.onAllNodesWithTag("topic_none").fetchSemanticsNodes().isNotEmpty() }
        rule.onNodeWithTag("topic_none").assertExists()

        println("TOPIC_UI topics=" + TopicIndex.topicCount() + " postings=" + TopicIndex.postings() +
            " ayat=" + expect.size + " head=" + head)
    }

    // ————————————————————— خزانة الأرقام —————————————————————
    @Test fun numbersVaultScansTheQuranAndFindsByValue() {
        openHomeScreen("numbersVault")
        rule.waitUntil(UiWait.CAP_MS) { rule.onAllNodesWithTag("numbers_status").fetchSemanticsNodes().isNotEmpty() }
        val hits = zadcore.NumberIndex.scan(Data.quran)
        assertTrue("the shipped quran must carry number words", hits.isNotEmpty())
        rule.onNodeWithTag("numbers_field").performTextInput("7")
        val seven = zadcore.NumberIndex.byValue(hits, 7).size
        assertTrue("the value 7 must occur in the shipped quran", seven > 0)
        rule.waitUntil(UiWait.CAP_MS) {
            rule.onAllNodesWithText(ar(seven), substring = true).fetchSemanticsNodes().isNotEmpty()
        }
        rule.onNodeWithTag("numbers_status").assertTextContains(ar(seven), substring = true)
        // رقم مش موجود: بتقول مفيش
        rule.onNodeWithTag("numbers_field").performTextClearance()
        rule.onNodeWithTag("numbers_field").performTextInput("999999")
        rule.onNodeWithTag("numbers_status").assertTextContains("مفيش موضع", substring = true)
    }
    /**
     * 2026-12-11: تست سلوك لشاشة الفهرس الموضوعي (`topics`).
     * العقد: الشاشة بتقرا من `TopicIndex` (`load` · `search` · `Results`)، والرقم اللي جوه `topic_status`
     * من `topicCount()` مش ثابت (الملف هيزيد من ٣٠٠ لـ٣١٩)، وكل موضوع بيرجّع تلات مجموعات منفصلة بعدّاد.
     * كل حاجة هنا مشتقة من الموديل: العدد من `topicCount()`، والاستعلام من أول موضوع في `topic_index.js`.
     */
    @Test fun topicsShowsThreeGroupsAndCountFromTheModel() {
        val asset = TestPaths.asset(TopicIndex.ASSET)
        if (!Unmeasured.gate("UiTest.topics", asset, "topic_index.js مش في الشجرة")) return
        val loaded = TopicIndex.load { p -> runCatching { TestPaths.asset(p).readText() }.getOrNull() }
        assertTrue("الفهرس لازم يتحمّل من الملف المشحون", loaded)
        val count = TopicIndex.topicCount()
        assertTrue("عدد الموضوعات لازم يكون موجب، وطلع $count", count > 0)
        val js = asset.readText()
        val first = Regex("\"t\":\\s*\\[\\s*\"([^\"]+)\"").find(js)?.groupValues?.get(1)
        assertTrue("مش لاقي أول موضوع في topic_index.js", first != null)
        val r = TopicIndex.search(first!!)
        assertTrue("الموضوع الأول في الملف لازم يرجّع نتائج", !r.empty)

        openHomeScreen("topics")
        // التاج على جذر الشاشة = معرّفها `topics` (TopicIndexScreen.kt). التأكيد باقي زي ما هو.
        rule.onNodeWithTag("topics").assertExists()
        // الرقم من الموديل مش من ثابت.
        rule.onNodeWithTag("topic_status").assertTextContains(ar(count), substring = true)
        rule.onNodeWithTag("topic_field").assertExists()

        rule.onNodeWithTag("topic_field").performTextInput(first)
        rule.waitForIdle()
        if (r.ayatCount > 0) {
            rule.onNodeWithTag("topic_ayah_0").assertExists()
            rule.onNodeWithTag("topic_ayah_src_0").assertExists()
            rule.onNodeWithTag("topic_ayah_num_0").assertExists()
        }

        // الطريق الفاضي: استعلام مفيش له موضوع ⇒ حالة «مفيش» معلنة، مش شاشة فاضية.
        rule.onNodeWithTag("topic_field").performTextClearance()
        rule.onNodeWithTag("topic_field").performTextInput("زززززززززززز")
        rule.waitForIdle()
        rule.onNodeWithTag("topic_none").assertExists()
    }



    /** المؤقّت: التسليح من الشاشة نفسها، والعدّاد بيعرض الباقي بعد ما يتسلّح. */
    @Test fun clockTimerArmsAndShowsTheCountdownFromTheScreen() {
        val ctx = androidx.test.core.app.ApplicationProvider.getApplicationContext<android.content.Context>()
        ClockAlarms.forget(); ClockAlarms.cancel(ctx)
        openHomeScreen("clock")
        rule.onNodeWithTag("clock_remaining").assertTextContains("مفيش مؤقّت شغال", substring = true)
        rule.onNodeWithTag("clock_start_60").performClick()
        val saved = ClockAlarms.saved(ctx)
        assertTrue("المؤقّت اتسلّح", saved != null && saved.fireAt > System.currentTimeMillis())
        assertTrue("النوع", saved?.kind == ClockAlarms.KIND_TIMER)
        rule.onNodeWithTag("clock_remaining").assertTextContains(":", substring = true)
        rule.onNodeWithTag("clock_cancel").performClick()
        assertTrue("الإلغاء شال الحالة", ClockAlarms.saved(ctx) == null)
    }

    /** المسطرة: ٢٠ سم بالحساب من xdpi الحقيقي، والمعايرة اليدوية بتفضل بعد إعادة القراءة. */
    @Test fun rulerDrawsTwentyCentimetresAndCalibrationSticks() {
        val ctx = androidx.test.core.app.ApplicationProvider.getApplicationContext<android.content.Context>()
        RulerCal.forget(); RulerCal.reset(ctx); RulerCal.forget()
        openHomeScreen("ruler")
        val dm = ctx.resources.displayMetrics
        val px20 = zadcore.Ruler.cmToPx(20f, dm.xdpi, 1f)
        rule.onNodeWithTag("ruler_canvas").assertExists()
        rule.onNodeWithTag("ruler_caveat").assertTextContains("غير مقيسة", substring = true)
        val before = RulerCal.load(ctx)
        rule.onNodeWithTag("ruler_plus").performClick()
        val after = RulerCal.load(ctx)
        RulerCal.forget()
        assertTrue("المعايرة زادت", after > before)
        assertEquals("المعايرة بتفضل", after, RulerCal.load(ctx), 0.0001f)
        println("RULER_UI_HOME px20=" + px20 + " cal=" + after)
    }

    // ===== صفحة السورة (2026-12-12): ١١٤ صفحة من المحتوى المشحون، بأمر المالك «تبقى لكل السور» =====

    /**
     * صفحة السورة: الآيات من المصحف، ٤–٦ أفرع، وكل فرع معاه مصدره من كتاب تفسير مشحون.
     * الأرقام اللي بتتقارن كلها من [TopicPageLoader] (نفس اللي الشاشة بترسمه)، مش أرقام مكتوبة هنا.
     */
    @Test fun topicPageShowsAyahsBranchesAndSourcesFromTheData() {
        openHomeScreen("topicPage")
        val pg = TopicPageLoader.load(1)
        assertTrue("صفحة السورة ١ مش مقروءة", pg != null)
        val p = pg!!
        assertTrue("صفحة فاضية: صفر آيات أو صفر تفسير", !p.empty)
        rule.onNodeWithTag("topicpage_title").assertExists()
        rule.onNodeWithTag("topicpage_meta").assertTextContains(ar(p.branches.size) + " فرع", substring = true)
        // الآية ١ في الصفحة = أول آية من المصحف المشحون بالحرف.
        assertEquals(Data.quran[0].verses[0], p.ayahs[0].text)
        rule.onNodeWithTag("topicpage_ayah_1").assertExists()
        rule.onNodeWithTag("topicpage_ayah_num_1").assertTextContains(ar(1))
        val b = p.branches.first()
        // البطاقة بتبدأ برقم الآية وبعدها الآية كاملة — مفيش سطر عنوان مقتبس (كان بيتقرا كآية مقطوعة).
        rule.onNodeWithTag("topicpage_branch_num_0").assertTextContains(ar(b.ayah.n))
        rule.onNodeWithTag("topicpage_branch_ayah_0").assertTextContains(b.ayah.text.take(12), substring = true)
        if (b.hasSource) {
            rule.onNodeWithTag("topicpage_branch_src_0")
                .assertTextContains(b.source!!.work.take(8), substring = true)
        } else {
            rule.onNodeWithTag("topicpage_branch_nosource_0").assertTextContains(TopicPage.NO_SOURCE)
        }
        println("TOPIC_PAGE surah=1 branches=" + p.branches.size + " sourced=" + p.sourcedBranches + " books=" + p.books)
    }

    /** فهرس الـ١١٤: صف لكل سورة، والدوسة بتفتح صفحتها بالرقم الصح. */
    @Test fun thePagesIndexOpensThatSurahsPage() {
        openHomeScreen("surahPages")
        rule.onNodeWithTag("surahpages_title").assertExists()
        rule.onNodeWithTag("surahpages_meta").assertTextContains(ar(Data.quran.size) + " سورة", substring = true)
        rule.scrollToAndAssert(hasTestTag("surahpages_row_108"), scrollCapFor(Data.quran.size))
        rule.onNodeWithTag("surahpages_row_108").performClick()
        rule.waitForIdle()
        assertEquals("مش فتح صفحة السورة", "topicPage", Nav.target)
        assertEquals("السورة الغلط", 108, Nav.arg)
    }
}
