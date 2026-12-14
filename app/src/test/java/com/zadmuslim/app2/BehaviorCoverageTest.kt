/* © زاد المسلم · 2026 */
package com.zadmuslim.app2

import java.io.File
import org.junit.Assert.*
import org.junit.Test

/**
 * BehaviorTestPerScreen ratchet. A screen has a behaviour test only when it appears here with a real
 * test method in UiTest.kt that interacts and checks the result. Opening alone does not count.
 * Rule: no registered screen may be added without a behaviour test; the uncovered count may only fall.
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
    )
    // 2026-12-12 (إذن main): كان `UiTest.kt` لوحده، فتست في أي ملف تاني كان بيتقرا «مش موجود».
    // بوابة بتقول «التست مش موجود» وهو موجود أسوأ من بوابة مش موجودة — بتخلي الناس تكتب تستات مكررة.
    private val ui = File("src/test/java/com/zadmuslim/app2").walkTopDown()
        .filter { it.isFile && it.name.endsWith(".kt") }
        .joinToString("\n") { it.readText() }
    // 2026-12-11: الشاشة الموصوفة بتتسجّل بـ`SpecRegistry.of("id")` كمان، وإلا هتتعدّ مش مسجّلة.
    private val handSrc = File("src/main/java/com/zadmuslim/app2/Screens.kt").readText()
    private val handIds = (Regex("ScreenDef\\(\"([a-zA-Z0-9]+)\"").findAll(handSrc).map { it.groupValues[1] } +
        Regex("SpecRegistry\\.of\\(\"([a-zA-Z0-9_]+)\"\\)").findAll(handSrc).map { it.groupValues[1] }).toSet()

    @Test fun everyMappedTestExistsAndMapsToARegisteredScreen() {
        for ((id, t) in behaviour) { assertTrue("no screen $id", id in handIds); assertTrue("no test $t", Regex("fun $t\\(").containsMatchIn(ui)) }
    }
    @Test fun uncoveredHandScreensDoNotGrow() {
        val uncovered = handIds - behaviour.keys
        println("mapped_hand=${(handIds intersect behaviour.keys).size} BEHAVIOR_COVERED=${behaviour.size} HAND_SCREENS=${handIds.size} HAND_UNCOVERED=${uncovered.size} baseline=${BASE_UNCOVERED} uncovered=${uncovered.sorted()}")
        val grown = uncovered - BASE_UNCOVERED
        assertTrue("uncovered hand screens grew by ${grown.size}: ${grown.sorted()}", grown.isEmpty())
        assertTrue("covered fell", behaviour.size >= 22)
        // 2026-12-11: الـbaseline نفسه كان ثقب — أي حد يزوّد اسم ويفضل أخضر. الرقم ده بينزل بس.
        assertTrue("baseline grew: ${BASE_UNCOVERED.size} > $BASELINE_MAX — الـbaseline ينزل مش يطلع",
            BASE_UNCOVERED.size <= BASELINE_MAX)
    }
    companion object {
        /** سقف الـbaseline: بينزل كل مرة شاشة تتغطى، ومينفعش يطلع. */
        const val BASELINE_MAX = 1

        /** الشاشات اللي لسه ملهاش تست سلوك، بالاسم مش بالعدد. أي شاشة جديدة من غير تست بتفشل. */
        // 2026-12-13: `narrator` (شاشة شبكة الإسناد، پاتش الإسناد ١٩) دخلت الشجرة بلا صف تغطية.
        // سقف واحد بالظبط (0 ⇒ 1) بقرار main وبصف في tools/DECISIONS.tsv (narrator-coverage-1).
        // 2026-12-14 (قرار main): «سجّلهم في BASE_UNCOVERED — تسجيل العيب مش تغطيته».
        // `libLicenses` (Screens.kt، من 9d2cd17c) و`worldmap` (من db3de174) دخلوا الشجرة على التكامل
        // 84f90002 بلا صف تغطية، فـG79 وG46 كانوا حمرا قبل الدمج. السقف اترفع 0⇒2 بقرار main
        // وبصف في tools/DECISIONS.tsv (screen-coverage-2). التستات بند منفصل.
        // 2026-12-14 (پاتش kmap_worldmap_coverage): `worldmap` بقى ليه تست سلوك حقيقي
        // (`WorldMapScreenTest` — pinch ولافتة zoom بتتغيّر)، فخرج من الاستثناءات. السقف نزل ٢⇒١.
        val BASE_UNCOVERED: Set<String> = setOf("libLicenses")  // مكتوب setOf() مش emptySet() عشان G46 بتقرا الشكل ده.
    }
}
