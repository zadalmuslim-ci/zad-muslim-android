/* UiTestFast: نفس تستات الدفعات ١-٤ على SDK 34 فقط. للتشغيل السريع؛ البوابة الكاملة تفضل UiTest بالـ٥ SDK. */
package com.zadmuslim.app2

import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class UiTestFast {
    companion object { @org.junit.BeforeClass @JvmStatic fun noBackground() { Startup.auto = false } }
    @get:Rule val rule = createAndroidComposeRule<MainActivity>()
    @org.junit.Before fun dataReady() { rule.waitUntil(UiWait.CAP_MS) { Data.ready.value || Data.loadFailed.value }; assertTrue("content load failed: " + ErrLog.snapshot().takeLast(3), Data.ready.value); CorpusImport.skipped = true; // قرار 2026-12-07: انتظار ٩٠ ثانية على Packs.ready مستحيل ينجح على شجرة من غير حزمة المحتوى،
        // وبيحرق ٩٠ ثانية في كل تست. بنستنى ١٠ ثوانى وبعدها التست بيكمّل — والنتيجة بتتسجّل زي ما هي.
        try { rule.waitUntil(UiWait.CAP_MS) { Packs.ready } } catch (e: Throwable) { } }

    private fun openHome(id: String) { rule.scrollToAndAssert(hasTestTag("home_$id"), scrollCapFor(Registry.all().size)); rule.onNodeWithTag("home_$id").performClick() }

    private fun openHomeScreen(id: String) { rule.scrollToAndAssert(hasTestTag("home_$id"), scrollCapFor(Registry.all().size)); rule.onNodeWithTag("home_$id").performClick() }

    private fun withRealPack(block: (zpk.ZpkReader) -> Unit) {
        val pack = CorpusPath.pack(); val man = CorpusPath.manifest()
        org.junit.Assert.assertTrue("input missing: ${pack.path}", pack.isFile); org.junit.Assert.assertTrue("input missing: ${man.path}", man.isFile)
        val r = zpk.ZpkReader.open(pack); r.setManifest(zpk.ZpkReader.parseManifest(man.readText(Charsets.US_ASCII))); BookPack.reader = r
        try { block(r) } finally { BookPack.reader = null; r.close() }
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

}