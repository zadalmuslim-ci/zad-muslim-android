/* © زاد المسلم · 2026 */
package com.zadmuslim.app2

import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * BehaviorTestPerScreen ratchet. A screen has a behaviour test only when it appears here with a real
 * test method that interacts with it and checks a result. Opening alone does not count.
 * Rule: no registered screen may be added without a behaviour test; the uncovered count may only fall.
 *
 * **2026-12-14 — البوابة كانت معطوبة، والرقم اللي كانت بتقوله مش مقيس.** أربع عيوب، كل واحد مقيس:
 *
 *  ١. **الشاشات اللي كانت مخفية عنها: ٦٢.** كانت بتقرا `Screens.kt` لوحده، فـ`HAND_SCREENS` كانت
 *     بتطلع ١٣٢ بدل ١٩٤، وكل شاشات بيانات المستخدم (٦٢ معرّف في `UserDataSpecs`) كانت **بره الحساب**
 *     — يعني الشاشات اللي بتخزّن ومحدش بيقرا كانت هي نفسها اللي البوابة مش شايفاها. دلوقتي الاكتشاف
 *     على كل `app/src/main/java`: `ScreenDef("…")` · `SpecRegistry.of("…")` · `UDSpec("…")`.
 *  ٢. **«فيه تست» كانت بتتقاس بالاسم.** `Regex("fun $t\\(")` بتعدّي على `fun x() {}` الفاضي.
 *     بقى فيه شرط تاني: كل شاشة بيانات مستخدم لازم تستها **يقرا المخزن ويؤكّد عليه**
 *     (`UserData.` أو `UserDataDigest.` + `assert`)، لأن ده الفرق بين «فتحت الشاشة» و«البيانات رجعت».
 *  ٣. **`BASE_UNCOVERED` كان `setOf("libLicenses")` وسقفه ١.** الرقم الحقيقي كان ٦٣. السقف بقى
 *     مطابق للقايمة بالظبط (مساواة، مش `<=`)، فأي شاشة تتغطى لازم تنزّل السقف، وأي شاشة جديدة
 *     من غير تست بتفشل من أول يوم.
 *  ٤. **`File("src/test/…")` كان بيتحسب من مجلد التشغيل.** لو الـCWD اتغيّر، كل تستات الخريطة
 *     «مش موجودة» والبوابة تفشل على الفاضي. المسار بقى مشتق من جذر المشروع، زي `UserDataReadPathTest`.
 *
 * الملفات المولّدة والمداخل اللي مش شاشات (زي `GEN_ENTRIES` في `Gen713.kt`: ١٨٤ صف كتالوج بيتعرضوا
 * بقوالب، مش `ScreenDef`) بره الحساب ده عن قصد — وده مكتوب هنا عشان يفضل مقيس، مش منسي.
 */
class BehaviorCoverageTest {
    private val behaviour = mapOf(
        "surahSearch" to "surahSearchFilters", "qTour" to "qTourNext", "bookmarks" to "bookmarkSavedFromReader",
        "duaJami" to "duaCategoryOpensItsItems", "emergency" to "emergencyListsLastEntryFromData", "cities" to "citiesListsLastCityFromData", "qisas" to "qisasItemOpensItsBody", "seerah" to "seerahItemOpensItsBody", "ulum" to "ulumItemOpensItsBody", "healthy" to "healthyItemOpensItsBody", "sunan" to "sunanItemOpensItsBody", "occasions" to "occasionsItemOpensItsBody", "riyad" to "riyadChapterOpensHadithAndText", "dalil" to "dalilStageOpensItemAndDetail", "selfcheck" to "selfCheckRunsThirtyCyclesAndShowsNumbers", "textStats" to "textStatsShowsTotalsFromData", "juzMap" to "juzMapReachesJuz30", "quran" to "quranListOpensReaderWithFirstVerse", "asd" to "asdVolumeSectionReaderFromRealData", "bz" to "bzCategoryItemDetailFromRealData", "bzd" to "bzdCategoryItemDetailFromRealData", "bzj" to "bzjCategoryItemDetailFromRealData", "bzn" to "bznCategoryItemDetailFromRealData", "library" to "libraryBookSectionReaderFromRealPack", "kbank" to "kbankIndexShowsGroupsAndCounts", "about" to "aboutExplainsTheThreePermissions", "jumua" to "jumuaShowsNextFridayAndArmsTheAlarm", "sirpop139" to "sirpop139OpensTheLicensedFolkEpicWithWarning", "tafsirJalalayn" to "tafsirJalalaynOpensSurahAndAyah", "tafsirBaghawi" to "tafsirBaghawiOpensSurahAndAyah", "hisn" to "hisnChapterOpensItsTexts", "wd117" to "wd117ShowsEntriesFromWikidata", "wiki118" to "wiki118OpensArticleBodyFromData", "wikt120" to "wikt120ShowsWordDefinitions", "bukhari" to "bukhariKitBabHadithFromRealPack", "muslim" to "muslimKitBabHadithFromRealPack", "tirmidhi" to "tirmidhiKitBabHadithFromRealPack", "hijri" to "hijriShowsTodaysConvertedDateFromTheTable", "prayer" to "prayerShowsAllSixTimesFromTheCalculator", "wisdom" to "wisdomShowsTodaysEntryFromData", "asma" to "asmaListsAll99FromData", "azkar" to "azkarCategoryOpensItsItems", "surah" to "surahBehaviour", "mushaf" to "mushafBehaviour",
        "places" to "searchFindsThePlaceByItsOwnName", "placeDetail" to "ayahBoxesMatchTheDataNotAHardcodedCount", "stories" to "theTimelineIsDrawnFromTheShippedAssetAndTheCounterComesFromTheData", "hifzHide" to "hifzHideHidesMemorisedVersesAndRevealsOnTap", "pdfReader" to "pdfReaderShowsPickPromptBeforeAFileIsChosen", "placeItem" to "placeItemOpensTheFixedPlaceWithItsOwnContent",
        "tasbih" to "tasbihCountsUndoesAndResets", "calc" to "calcComputesAllFourOpsAndRejectsBadInput", "datecalc" to "dateCalcCountsDaysAndFlagsBadDate", "tools" to "toolsHubOpensEachOfItsFourTools", "qibla" to "qiblaShowsTheBearingComputedFromTheSavedCity",
        "changelog" to "changelogShowsEveryVersionWithAllItsLines", "dedication" to "dedicationShowsTheFourFixedLinesExactly", "licenses" to "licensesListsEveryBookAndTheFontLicence", "guide" to "guideEverySectionPointsAtARealScreenAndOpensIt", "sources" to "sourcesListsEveryMuezzinWithItsLicenceStatusAndTheFatwaTerms", "tafsirMuyassar" to "tafsirMuyassarOpensSurahAndAyah", "tafsirMokhtasar" to "tafsirMokhtasarOpensSurahAndAyah",
        "abudawud" to "abudawudKitBabHadithFromRealPack", "nasai" to "nasaiKitBabHadithFromRealPack", "ibnmajah" to "ibnmajahKitBabHadithFromRealPack", "malik" to "malikKitBabHadithFromRealPack", "darimi" to "darimiKitBabHadithFromRealPack", "ibnhibban" to "ibnhibbanKitBabHadithFromRealPack", "ibnkhuzaymah" to "ibnkhuzaymahKitBabHadithFromRealPack", "adabmufrad" to "adabmufradKitBabHadithFromRealPack", "tafsirSadi" to "tafsirSadiOpensSurahAndAyah",
        "calendars" to "calendarsShowTodayInFourCalendarsAndTheDeclaredHolidays", "clockdate" to "clockDateManualOffsetAndMonthCorrection", "corpusImport" to "corpusImportOffersImportAndSkipClearsTheNeed", "emergencyCorner" to "emergencyCornerListsItsSectionsFromTheDataFile", "fiqhTopics" to "fiqhTopicsListsTopicsAndOpensABookFromThem", "muezzin" to "muezzinListsEveryVoiceAndSelectingOneMarksIt", "settings" to "settingsRowsOpenTheirScreensAndTheDirectionSwitchSticks", "themes22" to "themes22ListsAllThemesAndPickingOneChangesTheCurrentTheme", "clock" to "clockTimerArmsAndShowsTheCountdownFromTheScreen", "ruler" to "rulerDrawsTwentyCentimetresAndCalibrationSticks",
        "adhkarHisn" to "adhkarHisnOpensItsListWithRealItems",
        // 2026-12-12 (إذن main): الشاشتين كانوا في الشجرة بلا سطر في الخريطة، والتست بتاعهم موجود
        // في ملف تاني — مش ناقص. السقف ما اترفعش: BASE_UNCOVERED = setOf() و BASELINE_MAX = 0.
        "tafsirList" to "listsEveryShippedTafsirAndEachRowOpensItsRegisteredScreen",
        "repair" to "theScreenCallsBothEnginesForReal",
        "appIcons" to "appIconsListsTenAndPickingOneSticks",
        "aboutApp" to "aboutAppShowsItsVersionAndEveryDoorNavigates",
        "ayahframe" to "ayahframeSelectsAFrameAndKeepsIt",
        "bigclear" to "bigclearExitsBackToSettings",
        "gharib" to "gharibSearchFiltersToNothing",
        // 2026-12-12: الشاشة معلنة ScreenDef وليها تست سلوك في SurahMapTapsTest — الخريطة كانت ناقصة الصف.
        "surahmap" to "theSurahEntryButtonOpensTheMapForThatSurah",
        "topics" to "topicIndexShowsAKnownTopicsAyahsInMushafOrder",
        "numbersVault" to "numbersVaultScansTheQuranAndFindsByValue",
        "hajj" to "hajjSwitchesTrackAndShowsItsRites",
        "masjid" to "masjidShowsItsRowsAndBackClosesIt",
        "prayerWeek" to "prayerWeekShowsSevenDaysFromTheTracker",
        "skinPreviews" to "skinPreviewsGalleryShowsTheFourDesignPreviews",
        "autostart" to "autostartShowsTheDetectedRomItsStepsAndReportsWhatHappened",
        "hifz" to "hifzReviewAddsGradesAndClearsTheDueItem", "khatma" to "khatmaPlansThePortionAdvancesAndRefusesAnImpossibleTarget",
        "onthisday" to "onThisDayShowsTodayEventWithItsSource", "facts" to "factsShowsAFactWithItsSourceAndNextChangesIt",
        "takhrij" to "takhrijRefusesShortQueryAndSaysSo", "wird" to "wirdReviewOpensTheMushafAtTheSavedPage",
        "askCalc" to "askCalcComputesACountAndRefusesTheUnknown",
        "folkSira" to "folkSiraOffersOnlyCleanTextAndRefusesScans",
        "deeds" to "deedsShowsTodaysDateAndTogglingADeedChangesTheStoredLog",
        "ayahNow" to "ayahNowShowsTheMoodVerseAndChangesWithTheMood",
        "ayahComplete" to "ayahCompleteSearchesTheShippedMushaf",
        "mushafPack" to "mushafPackShowsOneRealStateAndButtonsThatFollowIt",
        "answer" to "answerShowsAyahCardAndLibraryHitsAfterTyping",
        "situation" to "situationShowsAVerseCardOnlyAfterTyping",
        "feelings" to "feelingsShowsAyahHadithAndDuaForAChosenState",
        "whereAmI" to "whereAmIShowsTheSavedPageAndOpensItInTheMushaf",
        "unifiedSearch" to "unifiedSearchCountsResultsFromTheIndex",
        "talqeen" to "talqeenShowsTheFirstVerseAndSkipMovesToTheNext",
        "tafsirCompare" to "tafsirCompareOpensAViewForAChosenVerse",
        "recovery" to "recoveryShowsStepsFromContent", "guides" to "guidesOpensAStepFromContent",
        "shareApp" to "shareAppShowsTheInviteTextAndTheLinkState", "rootSearch" to "rootSearchShowsTheRootOfATypedWord",
        "blindReader" to "blindReaderMovesBetweenSurahs",
        "hadithBooks" to "hadithBooksOpensACollectionFromTheList",
        "narrator" to "narratorCardOpensFromTheChainWithItsNameAndDate",
        // 2026-12-12: صفحة السورة وفهرسها — التست في TopicPageTapsTest (Robolectric، زي خريطة السورة).
        "surahPages" to "thePagesIndexOpensThatSurahsPage",
        "topicPage" to "topicPageShowsAyahsBranchesAndSourcesFromTheData",
        // 2026-12-12: التلات شاشات دي كانوا بلا سطر في الخريطة، **وتستاتهم موجودة** في ملفات
        // مستقلة (MonthChallengeTest · DeedsHonorsTest · MosquesScreenTest). الخريطة كانت ناقصة
        // الصف، مش التست. والأسماء تحت بتشاور على التست الحقيقي اللي بيثبت السلوك.
        "challenge" to "unreachableGoalIsFlaggedNotHidden",
        "honor" to "streakBeatsHistoryInTheOrder",
        "mosques" to "nearestIsSortedByDistanceAndKeepsTheLimit",
        // 2026-12-13: البندين الناقصين عن المنافس — لكل شاشة تست سلوك في ملفها.
        "muhasaba" to "muhasabaAnswersScoreAndReviewListMissed",
        "dailyHadith" to "dailyHadithArchiveAndSearchComeFromTheShippedAsset",
        // 2026-12-14: شاشة «خريطة العالم» — تست سلوك في ملفها (فتح من السجل + إيماءة تكبير + تغيّر اللافتة).
        "worldmap" to "worldMapScreenOpensItsShippedLayerAndZoomChangesTheLabel",
        // 2026-12-14: الموجة الأولى دفعة ١ (WaveOneScreens.kt) — التستات كانت موجودة في
        // WaveOneScreensTest ومش مسجّلة هنا، فالبوابة كانت بتعدّهم «مش مغطّيين» وهي غلط.
        "b20Sadaqa" to "sadaqaAddsAndTotalsAndSurvivesReread",
        "budget" to "budgetShowsRemainingAndPercent",
        "b3Prio" to "prioritiesProgressMovesWhenToggled",
        "b20Shop" to "shoppingListCountsWhatIsInIt",
        "b20Countdown" to "countdownShowsTheNearestEventAndItsDays",
        // 2026-12-14: الموجة الأولى دفعة ٢ (WaveOneRecords.kt) — ٨ قوالب كانت بتخزّن ومحدش بيقرا.
        // كل تست بيكتب ويضغط ويقرا الرقم الظاهر ويقرا المخزن تاني.
        "notes" to "notesShowTheStoredCountAndFilterToTheQuery",
        "journal" to "journalCountsTodayAndSaysWhenTheLastEntryWas",
        "ideas" to "ideasCountTheDoneOnesAndTheirPercent",
        "contacts" to "contactsKeepTheNumberAndSearchFindsItByNameOrNumber",
        "dates" to "datesShowTheNearestEventAndTheDaysLeft",
        "debts" to "debtsNetTheTwoDirectionsFromTheStoredSigns",
        "expenses" to "expensesTotalTodayAndTheLastThirtyDays",
        "goals" to "goalsAdvanceStepsAndShowThePercentFromTheStore",
    )

    /** جذر المشروع: أول أب فيه `app/src/main/java/com/zadmuslim/app2`. */
    private val projectDir: File =
        generateSequence(File("").absoluteFile) { it.parentFile }
            .firstOrNull { File(it, "app/src/main/java/com/zadmuslim/app2").isDirectory }
            ?: File("").absoluteFile

    private val mainRoot: File = File(projectDir, "app/src/main/java")
    private val testRoot: File = File(projectDir, "app/src/test/java")

    /** كل شاشة مسجّلة في الشجرة، من أي ملف — مش `Screens.kt` بس. */
    private val registered: Set<String> by lazy { discoverScreens(mainRoot) }

    /** الشاشات اللي محتواها بيانات المستخدم: كل `UDSpec` — دي اللي لازم تستها يقرا المخزن. */
    private val dataScreens: Set<String> by lazy {
        idsIn(mainRoot, Regex("UDSpec\\(\\s*\"([A-Za-z0-9_]+)\"") )
    }

    /** اسم كل تست سلوك ← جسمه (بلا تعليقات)، من كل ملفات التست. */
    private val testBodies: Map<String, String> by lazy {
        val out = HashMap<String, String>()
        val files = testRoot.walkTopDown().filter { it.isFile && it.name.endsWith(".kt") }.toList()
        for (f in files) {
            val code = codeOnly(f.readText())
            for (m in Regex("fun\\s+([A-Za-z0-9_]+)\\s*\\(").findAll(code)) {
                val body = bodyOf(code, m.range.last + 1) ?: continue
                out[m.groupValues[1]] = body
            }
        }
        out
    }

    @Test fun everyMappedTestExistsAndMapsToARegisteredScreen() {
        val missingScreen = behaviour.keys.filter { it !in registered }
        assertEquals("ids with no registered screen: ${missingScreen.sorted()}", emptyList<String>(), missingScreen)
        val missingTest = behaviour.entries.filter { (_, t) -> !testBodies.containsKey(t) }
            .map { it.key + "→" + it.value }
        assertEquals("screens whose test does not exist: ${missingTest.sorted()}", emptyList<String>(), missingTest)
    }

    /**
     * شاشة بيانات مستخدم «مغطّاة» يعني تستها بيقرا المخزن فعلًا ويؤكّد على النتيجة.
     * «فتح الشاشة» مش تغطية، و`fun x() {}` مش تغطية.
     */
    @Test fun everyDataScreenTestMeasuresTheStoredData() {
        val bad = ArrayList<String>()
        for ((id, t) in behaviour) {
            if (id !in dataScreens) continue
            val body = testBodies[t] ?: continue
            val reads = body.contains("UserData.") || body.contains("UserDataDigest.")
            val asserts = body.contains("assert")
            if (!reads || !asserts) bad += "$id→$t (reads=$reads asserts=$asserts)"
        }
        assertEquals("data screens whose test does not read the store and assert: ${bad.sorted()}", emptyList<String>(), bad)
    }

    /** الشاشات غير المغطّاة لازم تكون هي نفسها القايمة المعلنة بالاسم — مساواة، مش سقف. */
    @Test fun uncoveredScreensAreExactlyTheDeclaredOnes() {
        val uncovered = (registered - behaviour.keys).sorted()
        println(
            "REGISTERED_SCREENS=${registered.size} BEHAVIOR_COVERED=${behaviour.size} " +
                "UNCOVERED=${uncovered.size} DATA_SCREENS=${dataScreens.size} " +
                "DATA_COVERED=${(dataScreens intersect behaviour.keys).size} baseline=${BASE_UNCOVERED.size}",
        )
        assertEquals("uncovered screens changed: ${uncovered.sorted()}", BASE_UNCOVERED.sorted(), uncovered)
    }

    /** السقف ينزل مش يطلع: أي شاشة اتغطت لازم تخرج من القايمة، وأي شاشة جديدة من غير تست بتفشل. */
    @Test fun baselineOnlyShrinks() {
        val stale = (BASE_UNCOVERED intersect behaviour.keys).sorted()
        assertEquals("covered but still in BASE_UNCOVERED — شيلهم: $stale", emptyList<String>(), stale)
        assertTrue(
            "baseline grew: ${BASE_UNCOVERED.size} > $BASELINE_MAX — الـbaseline ينزل مش يطلع",
            BASE_UNCOVERED.size <= BASELINE_MAX,
        )
    }

    // ---------------------------------------------------------------- أدوات القراءة

    private fun discoverScreens(root: File): Set<String> {
        val out = HashSet<String>()
        out += idsIn(root, Regex("ScreenDef\\(\\s*\"([A-Za-z0-9_]+)\"") )
        out += idsIn(root, Regex("SpecRegistry\\.of\\(\\s*\"([A-Za-z0-9_]+)\"") )
        out += idsIn(root, Regex("UDSpec\\(\\s*\"([A-Za-z0-9_]+)\"") )
        return out
    }

    private fun idsIn(root: File, re: Regex): Set<String> {
        val out = HashSet<String>()
        val files = root.walkTopDown().filter { it.isFile && it.name.endsWith(".kt") }.toList()
        for (f in files) for (m in re.findAll(codeOnly(f.readText()))) out += m.groupValues[1]
        return out
    }

    /**
     * الكود بلا تعليقات: تعليق سطر · تعليق كتلة متداخل · نص عادي · نص خام · حرف.
     * النصوص بتفضل (المعرّفات اللي بنقيسها جوّاها)، والتعليقات بتتشال عشان `// ScreenDef("x")`
     * مايبقاش شاشة.
     */
    private fun codeOnly(text: String): String {
        val sb = StringBuilder()
        var i = 0
        val n = text.length
        while (i < n) {
            when {
                text.startsWith("//", i) -> {
                    val j = text.indexOf('\n', i)
                    i = if (j < 0) n else j
                }
                text.startsWith("/*", i) -> {
                    var depth = 0
                    var j = i
                    while (j < n) {
                        if (text.startsWith("/*", j)) { depth++; j += 2; continue }
                        if (text.startsWith("*/", j)) { depth--; j += 2; if (depth == 0) break; continue }
                        j++
                    }
                    i = j
                }
                text.startsWith("\"\"\"", i) -> {
                    val j = text.indexOf("\"\"\"", i + 3)
                    val end = if (j < 0) n else j + 3
                    sb.append(text, i, end); i = end
                }
                text[i] == '"' -> {
                    var j = i + 1
                    while (j < n) {
                        if (text[j] == '\\') { j += 2; continue }
                        if (text[j] == '"' || text[j] == '\n') break
                        j++
                    }
                    val end = if (j < n && text[j] == '"') j + 1 else j
                    sb.append(text, i, end); i = end
                }
                else -> { sb.append(text[i]); i++ }
            }
        }
        return sb.toString()
    }

    /** جسم دالة: من أول `{` بعد توقيعها لحد القوس اللي يقفلها، مع تجاوز النصوص. */
    private fun bodyOf(code: String, from: Int): String? {
        var i = from
        while (i < code.length) {
            when {
                code.startsWith("\"\"\"", i) -> {
                    val j = code.indexOf("\"\"\"", i + 3)
                    i = if (j < 0) code.length else j + 3
                }
                code[i] == '"' -> {
                    var j = i + 1
                    while (j < code.length) {
                        if (code[j] == '\\') { j += 2; continue }
                        if (code[j] == '"') break
                        j++
                    }
                    i = j + 1
                }
                code[i] == '{' -> return matchBraces(code, i)
                else -> i++
            }
        }
        return null
    }

    private fun matchBraces(code: String, open: Int): String? {
        var depth = 0
        var i = open
        while (i < code.length) {
            when {
                code.startsWith("\"\"\"", i) -> {
                    val j = code.indexOf("\"\"\"", i + 3)
                    i = if (j < 0) code.length else j + 3
                }
                code[i] == '"' -> {
                    var j = i + 1
                    while (j < code.length) {
                        if (code[j] == '\\') { j += 2; continue }
                        if (code[j] == '"') break
                        j++
                    }
                    i = j + 1
                }
                code[i] == '{' -> { depth++; i++ }
                code[i] == '}' -> {
                    depth--; i++
                    if (depth == 0) return code.substring(open, i)
                }
                else -> i++
            }
        }
        return null
    }

    companion object {
        /** سقف الـbaseline: بينزل كل مرة شاشة تتغطى، ومينفعش يطلع. */
        const val BASELINE_MAX = 50

        /**
         * الشاشات اللي لسه ملهاش تست سلوك، **بالاسم مش بالعدد** — والقايمة دي هي الرقم نفسه
         * (البوابة بتقارنها مساواة باللي مقيس على الشجرة).
         *
         * ٦٢ شاشة بيانات مستخدم في `UserDataSpecs`: ١٣ منهم اتغطّوا بتستات حقيقية
         * (٥ في `WaveOneScreensTest` + ٨ في `WaveOneRecordsTest`)، و٤٩ لسه.
         * `libLicenses` شاشة عادية لسه بلا تست. الباقي ٤٩ + ١ = ٥٠.
         */
        val BASE_UNCOVERED: Set<String> = setOf(
            "adhkarRem", "ahMarks", "b10dnd", "b10vnote", "b12Elder", "b12Quiet",
            "b20Ibadah", "b20Mawarith", "b20Meds", "b2QuoteCard", "b3Cert", "b3Dead", "b3Shared",
            "b3Teacher", "b7Calc", "b8MirathTree", "b8Quote", "budgetPlan", "cards", "duanames",
            "focus", "fontarch", "hcards", "health", "highs", "hijriage", "imgindex144", "iweek",
            "libLicenses", "lifeChart", "marks", "meds", "myGloss", "niyyat", "noteTags", "plans",
            "program", "protectionLimits", "qada", "qr", "sadaqa", "salahLog", "saver", "sharecodes",
            "silat", "silence", "spiritDash", "tadabburLog", "timetrack", "tracker",
        )
    }
}
