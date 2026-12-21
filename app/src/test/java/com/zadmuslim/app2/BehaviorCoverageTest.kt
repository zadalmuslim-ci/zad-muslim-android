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
        // 2026-12-21: شاشتين جداد — البوصلة الحية وقسم النساء، وكل واحدة ليها تست سلوك بيقيس فعلًا.
        "qiblaCompass" to "compassNeedleFollowsTheDevice", "nisa" to "nisaFiltersFatwasByChapterField",
        // 2026-12-21: `digits` كانت بلا تست على fc928806 (G46/G79 أحمر قبل شغلي) — اتغطّت بتست مش بتوسيع الـbaseline.
        "digits" to "digitsScreenShowsTheChosenMode",
        "changelog" to "changelogShowsEveryVersionWithAllItsLines", "dedication" to "dedicationShowsTheFourFixedLinesExactly", "licenses" to "licensesListsEveryBookAndTheFontLicence", "guide" to "guideEverySectionPointsAtARealScreenAndOpensIt", "sources" to "sourcesListsEveryMuezzinWithItsLicenceStatusAndTheFatwaTerms", "tafsirMuyassar" to "tafsirMuyassarOpensSurahAndAyah", "tafsirMokhtasar" to "tafsirMokhtasarOpensSurahAndAyah",
        "abudawud" to "abudawudKitBabHadithFromRealPack", "nasai" to "nasaiKitBabHadithFromRealPack", "ibnmajah" to "ibnmajahKitBabHadithFromRealPack", "malik" to "malikKitBabHadithFromRealPack", "darimi" to "darimiKitBabHadithFromRealPack", "ibnhibban" to "ibnhibbanKitBabHadithFromRealPack", "ibnkhuzaymah" to "ibnkhuzaymahKitBabHadithFromRealPack", "adabmufrad" to "adabmufradKitBabHadithFromRealPack", "tafsirSadi" to "tafsirSadiOpensSurahAndAyah",
        "calendars" to "calendarsShowTodayInFourCalendarsAndTheDeclaredHolidays", "clockdate" to "clockDateManualOffsetAndMonthCorrection", "corpusImport" to "corpusImportOffersImportAndSkipClearsTheNeed", "emergencyCorner" to "emergencyCornerListsItsSectionsFromTheDataFile", "fiqhTopics" to "fiqhTopicsListsTopicsAndOpensABookFromThem", "muezzin" to "muezzinListsEveryVoiceAndSelectingOneMarksIt", "settings" to "settingsRowsOpenTheirScreensAndTheDirectionSwitchSticks", "themes22" to "themes22ListsAllThemesAndPickingOneChangesTheCurrentTheme", "clock" to "clockTimerArmsAndShowsTheCountdownFromTheScreen", "ruler" to "rulerDrawsTwentyCentimetresAndCalibrationSticks",
        "adhkarHisn" to "adhkarHisnOpensItsListWithRealItems",
        // 2026-12-12 (إذن main): الشاشتين كانوا في الشجرة بلا سطر في الخريطة، والتست بتاعهم موجود
        // في ملف تاني — مش ناقص. القايمة بالاسم والعدد مساواة (BASE_UNCOVERED == BASELINE_MAX).
        "tafsirList" to "listsEveryShippedTafsirAndEachRowOpensItsRegisteredScreen",
        "repair" to "theScreenCallsBothEnginesForReal",
        "appIcons" to "appIconsListsTenAndPickingOneSticks",
        "aboutApp" to "aboutAppShowsItsVersionAndEveryDoorNavigates",
        "blocking" to "theTopOfTheScreenShowsTheStepsAndTheButton",
        // 2026-12-21: «قراءة نص من صورة» — تستها في OcrTest: الحالة الفاضية + الزرار + سطر المحرّك.
        "ocr" to "ocrScreenShowsItsEmptyStateAndThePickButton",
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
        // 2026-12-14: `libLicenses` كانت في القايمة — اتغطّت بأصل مولّد، فنزلت من القايمة (٥٠ ⇒ ٤٩).
        "libLicenses" to "libLicensesListsTheLibrariesFromTheGeneratedResource",
        // 2026-12-14: الـ٤٣ صف بتوع الموجة (docs/WAVE1_32.tsv) — ٣٨ صف جديد على الأساس ده.
        // الإعلان بيتاخد من جسم تستها، والنداء الحقيقي مش اسم الكلاس.
        "notes" to "notesShowTheStoredCountAndFilterToTheQuery",
        "journal" to "journalCountsTodayAndSaysWhenTheLastEntryWas",
        "ideas" to "ideasCountTheDoneOnesAndTheirPercent",
        "contacts" to "contactsKeepTheNumberAndSearchFindsItByNameOrNumber",
        "dates" to "datesShowTheNearestEventAndTheDaysLeft",
        "debts" to "debtsNetTheTwoDirectionsFromTheStoredSigns",
        "expenses" to "expensesTotalTodayAndTheLastThirtyDays",
        "goals" to "goalsAdvanceStepsAndShowThePercentFromTheStore",
        "program" to "programCountsTodaysDoneItems",
        "health" to "healthShowsTheLastValueAndTheDifference",
        "timetrack" to "timetrackTotalsTodaysMinutesAndTheTopProject",
        "salahLog" to "salahLogCountsTodayOutOfFiveAndTheStreak",
        "sadaqa" to "sadaqaOpensTheOneCardScreenAndWritesOneStore",
        "myGloss" to "myGlossCountsWordsAndFiltersToTheQuery",
        "noteTags" to "noteTagsCountsTheChosenTagFromTheStore",
        "b3Dead" to "deadLogSaysHowLongSinceTheLatestDate",
        "marks" to "marksMergesTheThreeStoresAndWritesOne",
        "highs" to "marksMergesTheThreeStoresAndWritesOne",
        "ahMarks" to "marksMergesTheThreeStoresAndWritesOne",
        "tracker" to "trackerIsMergedIntoTheSalahLogTemplate",
        "b20Ibadah" to "ibadahCountsTodayAndTheTotal",
        "iweek" to "iweekCountsTheLastSevenDays",
        "lifeChart" to "lifeChartShowsTheLastScoreAndTheAverage",
        "spiritDash" to "spiritDashCountsScoresAndAverages",
        "plans" to "plansTotalTheStepsOfTheStoredPlans",
        "b3Teacher" to "teacherAveragesTheStoredGrades",
        "b3Cert" to "certShowsTheCountAndTheLastCardText",
        "duanames" to "duaNamesCountAndShowTheLast",
        "b10vnote" to "verseNotesCountAndShowTheLastVerse",
        "cards" to "shareCardsCountAndShowTheLastCard",
        "hcards" to "hifzCardsTotalTheStoredAyahCounts",
        "niyyat" to "niyyatTotalTheStoredParts",
        "sharecodes" to "shareCodesCountAndShowTheLastCode",
        "tadabburLog" to "tadabburCountsAllAndTodays",
        "fontarch" to "fontArchiveTotalsTheSizes",
        "imgindex144" to "imageIndexCountsAndShowsTheLastImage",
        "b3Shared" to "sharedDeviceCountsAndShowsTheLastDevice",
        "meds" to "medsCountTheStoredReminders",
        // 2026-12-20 (توصيل): ١٩ شاشة بيانات مستخدم كانت في BASE_UNCOVERED بلا تست —
        // التستات في UserDataCoverageTest.kt، وكل واحدة بتسمّي نداء المخزن بتاعها.
        "adhkarRem" to "adhkarRemShowsItsStoredToggle",
        "b10dnd" to "b10dndShowsItsStoredToggle",
        "b12Quiet" to "b12QuietShowsItsStoredToggle",
        "focus" to "focusShowsItsStoredToggle",
        "protectionLimits" to "protectionLimitsShowsItsStoredToggle",
        "saver" to "saverShowsItsStoredToggle",
        "silat" to "silatShowsItsStoredToggle",
        "silence" to "silenceShowsItsStoredToggle",
        "b12Elder" to "b12ElderShowsItsToggleFromTheStore",
        "b20Mawarith" to "b20MawarithOpensTheApprovedEngine",
        "b7Calc" to "b7CalcSaysItNeedsAnApprovedSource",
        "b8MirathTree" to "b8MirathTreeOpensTheApprovedEngine",
        "budgetPlan" to "budgetPlanShowsItsDeclaredRuleAndStoredInput",
        "hijriage" to "hijriageShowsItsDeclaredRuleAndStoredInput",
        "qada" to "qadaShowsItsDeclaredRuleAndStoredInput",
        "b2QuoteCard" to "b2QuoteCardShowsTheStoredCard",
        "b8Quote" to "b8QuoteShowsTheStoredCard",
        "b20Meds" to "b20MedsShowsTheStoredRow",
        "studyPlan" to "studyPlanCountsTheStoredClasses",
        "hadithCards" to "theShippedFileHasFortyTwoCardsEachWithMatnAndSource",
        // 2026-12-21 (طلب محمد): الساعة · دفتر الميزانية · جدول المدرسة — منطق نقي مقيس في NewToolsTest.
        "stopwatch" to "stopwatchButtonStartsAndStopsAndTheClockShowsTheFormattedElapsed",
        "budgetBook" to "budgetDrawsAStoredRowAndAddsThroughTheScreen",
        "schoolTable" to "schoolDrawsStoredPeriodsAndAddsTheNextOne",
        "tarbiya" to "tarbiyaReadsTheShippedAdabMufradNotAuthoredText",
        "libIndex" to "libIndexIsBuiltFromTheShippedCatalogueNotAHandWrittenList",
        "salahNafl" to "theShippedFileHasFiveChaptersEachWithTextAndSource",
        "halalHaram" to "theShippedFileHasFortyEntriesEachWithTitleTextAndSource",
        "maanaAyat" to "maanaAyatShowsTheAyahAndTheShippedMeaning",
        "hadithCards" to "everyHadithRendersACardWithInk",
        "wirdAdvisor" to "wirdAdviceIsArithmeticFromTheLastPage",
        "hadithFinder" to "finderSaysFoundOrNotFoundWithoutRuling",
        "permissionScan" to "permissionScanListsWhatTheApkActuallyAsks",
        "networkScan" to "networkScanProvesNoInternetPermission",
        "streakDays" to "streakCountsConsecutiveDaysWithoutPunishing",
        "tawafCounter" to "tawafCountsSevenRoundsAndResets",
        "rakatCounter" to "rakatCountsAndUndoes",
        "breathingDhikr" to "breathingShowsItsPhaseAndTheShippedDhikr",
        "ramadanPlan" to "ramadanPlanMarksThirtyDays",
        "qr" to "qrShowsTheStoredRow",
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

    // 2026-12-14 (أمر main): كل صف بيعلن مصدر بيانات الشاشة، والبوابة بتتحقق من الإعلان **في جسم
    // التست اللي بيغطي الشاشة** (وجسم أي helper بيناديه) — مش في ملف التسجيل، ومتقارنش نص التست
    // بالإعلان. التحقق القديم بحاجة من نوعين كان بيعدّي كذب: «فيه ملف بالاسم ده في الشجرة» كان
    // بيسمح بإعلان أصل مالوش علاقة بالشاشة، و«الرمز معرّف في ملف الشاشة» كان بيسمح لسطر تسجيل
    // واحد في UserData.kt إنه يبقى تذكرة دخول لكل شاشاته.
    // الأنواع: asset:<مسار تحت app/src/main/assets> · model:<كائن> · none:<سبب مكتوب>
        // ملاحظة (المراجع، 2026-12-14): بعض الإعلانات نداءات طويلة فيها نصوص بمعلامات تنصيص مهروبة
    // (مثل `Books.sections(Oi.text("…")!!, "oi[\"usdg1\"]")`) — أي إعادة تنسيق للنداء هتحمّر
    // البوابة على الإعلان مش على السلوك. مقبول، ومقصود: الإعلان لازم يطابق الكود حرفيًا.
    private val dataSource = mapOf(
        // 2026-12-21: البوصلة بتقرا حساب القبلة؛ وقسم النساء بيقرا فهرس bzj — والاسمين مكتوبين في جسم التست.
        "digits" to "none:إعداد عرض الأرقام محفوظ في المخزن المشفّر، والتست بيغيّر الوضع ويقيس التحويل نفسه بلا ملف محتوى",
        "qiblaCompass" to "model:PracticalTools.qiblaBearing(30.0, 31.0)",
        "nisa" to "model:Fatawa.index(Assets.bzj, \"bzjIndex\")",
        "surahSearch" to "model:QTools.filter(Data.quran, \"2\")",
        "qTour" to "model:Data.pages",
        "bookmarks" to "model:Data.quran",
        "duaJami" to "model:Data.dua",
        "emergency" to "asset:emergency_v3.json",
        "cities" to "model:Data.cities",
        "qisas" to "model:Data.content",
        "seerah" to "model:Data.riyad",
        "ulum" to "model:Data.riyad",
        "healthy" to "model:Data.riyad",
        "sunan" to "model:Data.riyad",
        "occasions" to "model:Data.riyad",
        "riyad" to "model:Data.riyad",
        "dalil" to "model:Data.content",
        "selfcheck" to "none:شاشة فحص داخلي بتشغّل ٣٠ دورة على المحرّك وتطبع العدّاد؛ مفيش ملف بيانات مشحون",
        "textStats" to "model:Data.quran",
        "juzMap" to "model:Data.juz",
        "quran" to "model:Data.quran",
        "asd" to "model:Oi.load(Assets.oi)",
        "bz" to "model:Assets.bz",
        "bzd" to "model:Assets.bzd",
        "bzj" to "model:Assets.bzj",
        "bzn" to "model:Assets.bzn",
        "library" to "model:Oi.load(Assets.oi)",
        "kbank" to "model:KBank.manifest()",
        "about" to "model:AboutPermissions.items",
        "jumua" to "model:Jumua.nextLabel(System.currentTimeMillis())",
        "sirpop139" to "model:BookPack.corpusReader",
        "tafsirJalalayn" to "model:Data.quran",
        "tafsirBaghawi" to "model:Data.quran",
        "hisn" to "model:Hisn.chapters()",
        "wd117" to "model:Wd117.entries()",
        "wiki118" to "model:Wiki118.articles()",
        "wikt120" to "model:Wikt120.words()",
        "bukhari" to "asset:data/had_bukhari.js",
        "muslim" to "asset:data/had_muslim.js",
        "tirmidhi" to "asset:data/had_tirmidhi.js",
        "hijri" to "model:Hijri.g2h",
        "prayer" to "model:PrayerCalc.computeTimes",
        "wisdom" to "model:Data.ws",
        "asma" to "model:Data.asma",
        "azkar" to "model:Data.azkar",
        "surah" to "model:Data.quran",
        "mushaf" to "model:Mushaf.basmalaCount",
        "places" to "model:KPlaces.listed()",
        "placeDetail" to "model:KPlaceContent.of(PLACE_MADINAH)",
        "stories" to "model:StoryData.topics()",
        "hifzHide" to "model:Data.quran",
        "pdfReader" to "none:قارئ PDF مابيقراش غير الملف اللي المستخدم يختاره؛ التست بيختبر حالة ما قبل الاختيار",
        "placeItem" to "model:KPlaces.listed()",
        "tasbih" to "none:عدّاد حالة في الذاكرة بيتزوّد ويتنقص ويترجع لصفر",
        "calc" to "none:حساب مباشر من مدخلات المستخدم، مفيش بيانات مشحونة",
        "datecalc" to "none:حساب فرق بين تاريخين من مدخلات المستخدم؛ مفيش بيانات مشحونة",
        "tools" to "none:شاشة تجميع بتفتح أربع أدوات؛ مفيش بيانات مشحونة",
        "qibla" to "model:PrayerSettings.load(ctx)",
        "changelog" to "model:Changelog.entries",
        "dedication" to "model:Dedication.LINE",
        "licenses" to "model:Licences.rows(Assets.oi)",
        "guide" to "model:Guide.sections(Assets.guide)",
        "sources" to "model:Muezzins.list(ctx)",
        "tafsirMuyassar" to "model:Data.quran",
        "tafsirMokhtasar" to "model:Data.quran",
        "abudawud" to "asset:data/had_abudawud.js",
        "nasai" to "asset:data/had_nasai.js",
        "ibnmajah" to "asset:data/had_ibnmajah.js",
        "malik" to "asset:data/had_malik.js",
        "darimi" to "asset:data/had_darimi.js",
        "ibnhibban" to "asset:data/had_ibnhibban.js",
        "ibnkhuzaymah" to "asset:data/had_ibnkhuzaymah.js",
        "adabmufrad" to "asset:data/had_adabmufrad.js",
        "tafsirSadi" to "model:Data.quran",
        "calendars" to "model:Coptic.fromGregorian(today)",
        "clockdate" to "model:AppClock.get(ctx)",
        "corpusImport" to "model:CorpusImport.skipped",
        "emergencyCorner" to "model:EmergencyCorner.load(ctx)",
        "fiqhTopics" to "model:FiqhTopics.buildFromPack(Oi.load(Assets.oi))",
        "muezzin" to "model:Muezzins.list(ctx)",
        "settings" to "none:شاشة إعدادات بتفتح شاشات تانية؛ مفيش بيانات مشحونة",
        "themes22" to "model:Themes22.SPEC",
        "clock" to "model:ClockAlarms.forget()",
        "ruler" to "model:RulerCal.forget()",
        "adhkarHisn" to "model:AdhkarHost.items()",
        "tafsirList" to "model:Tafsir.title(TAFSIR_ROWS[i].key)",
        "repair" to "model:RepairPass.run(\")",
        "appIcons" to "model:AppIcons.current",
        "aboutApp" to "model:AboutApp.versionLine",
        "ayahframe" to "model:MushafFrames.COUNT",
        "bigclear" to "model:BigClearPrefs.isOn()",
        "gharib" to "model:Gharib.load()",
        "surahmap" to "model:SurahMap.load(1)",
        "topics" to "model:TopicIndex.fault()",
        "numbersVault" to "model:NumberIndex.scan(Data.quran)",
        "hajj" to "model:HajjGuide.rites(HajjGuide.Track.HAJJ)",
        "masjid" to "none:جدول إقامة المسجد من إعدادات المستخدم، مفيش ملف مشحون",
        "prayerWeek" to "model:PrayerTracker.week()",
        "skinPreviews" to "none:معاينات التصميم من قايمة في الكود؛ مفيش ملف مشحون",
        "autostart" to "none:خطوات الروم من كائن OemAutostart في الكود؛ مفيش ملف مشحون",
        "hifz" to "model:HifzStore.forget()",
        "khatma" to "model:HifzStore.forget()",
        "onthisday" to "model:AppClock.today()",
        "facts" to "model:AppClock.today()",
        "takhrij" to "model:TakhrijIndex.BOOKS",
        "wird" to "model:Store.resume",
        "askCalc" to "model:ZadAsk.ask(\"كم آية في القرآن\")",
        "folkSira" to "model:FolkSira.available",
        "deeds" to "model:DeedsStore.save(ctx, com.zadmuslim.app2.deeds.DeedLog())",
        "ayahNow" to "model:Data.quran",
        "ayahComplete" to "model:Data.quran",
        "mushafPack" to "asset:mushaf_pages.pack",
        "answer" to "model:Data.quran",
        "situation" to "model:Data.quran",
        "feelings" to "model:FeelingStates.all()",
        "whereAmI" to "model:Store.lastRead",
        "unifiedSearch" to "model:ZadIndex.labels()",
        "talqeen" to "model:Data.quran",
        "tafsirCompare" to "model:Data.quran",
        "recovery" to "model:RgData.recoverySteps()",
        "guides" to "model:RgData.guides()",
        "shareApp" to "none:نص الدعوة وحالة الرابط من حالة التطبيق، مفيش بيانات مشحونة",
        "rootSearch" to "model:RootSearchData.rootOf(\"الصابرين\")",
        "blindReader" to "model:Data.quran",
        "hadithBooks" to "asset:data/had_bukhari.js",
        "narrator" to "asset:data/had_bukhari.js",
        "surahPages" to "model:Data.quran",
        "topicPage" to "model:TopicPageLoader.load(1)",
        "challenge" to "model:MonthChallenge.progress(DeedLog(), 2026, 12, 25, today)",
        "honor" to "model:Deed.HIFZ",
        "mosques" to "model:MosqueIndex.forget()",
        "muhasaba" to "model:MuhasabaBank.plan(day)",
        "dailyHadith" to "asset:daily_hadith.json",
        "worldmap" to "model:ZWorld.level(ZWORLD_NAME_Z03)",
        "b20Sadaqa" to "model:UserData.rows(\"b20Sadaqa\")",
        "budget" to "model:UserData.inputs(\"budget\")",
        "b3Prio" to "model:UserData.rows(\"b3Prio\")",
        "b20Shop" to "model:UserData.rows(\"b20Shop\")",
        "b20Countdown" to "model:UserData.rows(\"b20Countdown\")",
        "studyPlan" to "model:UserData.rows(\"studyPlan\")",
        "maanaAyat" to "model:Tafsir.ayahs(\"muyassar\"",
        "hadithCards" to "model:HadithCardGenerator.all(ctx)",
        "wirdAdvisor" to "model:WirdAdvice.advise(",
        "hadithFinder" to "model:hadithVerdict(",
        "permissionScan" to "model:requestedPermissions(ctx)",
        "networkScan" to "model:netFacts(ctx)",
        "streakDays" to "model:UserData.rows(\"streakDays\")",
        "ramadanPlan" to "model:UserData.rows(\"ramadanPlan\")",
        "tawafCounter" to "model:TawafCounterScreen()",
        "rakatCounter" to "model:RakatCounterScreen()",
        "breathingDhikr" to "model:AdhkarData.parse(",
        "libLicenses" to "asset:res/raw/aboutlibraries",
        "notes" to "model:UserData.rows(\"notes\")",
        "journal" to "model:UserData.rows(\"journal\")",
        "ideas" to "model:UserData.rows(\"ideas\")",
        "contacts" to "model:UserData.rows(\"contacts\")",
        "dates" to "model:UserData.rows(\"dates\")",
        "debts" to "model:UserData.rows(\"debts\")",
        "expenses" to "model:RecordsCalc.sum(UserData.rows(\"expenses\"))",
        "goals" to "model:UserData.rows(\"goals\")",
        "program" to "model:UserData.rows(\"program\")",
        "health" to "model:UserData.rows(\"health\")",
        "timetrack" to "model:RecordsCalc.sumOn(UserData.rows(\"timetrack\"), LocalDate.now().toEpochDay())",
        "salahLog" to "model:UserData.rows(\"salahLog\")",
        "sadaqa" to "model:UserData.rows(\"sadaqa\")",
        "myGloss" to "model:UserData.rows(\"myGloss\")",
        "noteTags" to "model:UserData.rows(\"noteTags\")",
        "b3Dead" to "model:UserData.rows(\"b3Dead\")",
        "marks" to "model:UserData.rows(\"marks\")",
        "highs" to "model:UserData.put(\"highs\", UDRow(\"البقرة:٢٥٥\", \"\", 5L).encode())",
        "ahMarks" to "model:UserData.rows(\"ahMarks\")",
        "tracker" to "model:UserData.put(\"tracker\", UDRow(\"الفجر\", \"1\", 5L).encode())",
        "b20Ibadah" to "model:UserData.rows(\"b20Ibadah\")",
        "iweek" to "model:UserData.rows(\"iweek\")",
        "lifeChart" to "model:UserData.rows(\"lifeChart\")",
        "spiritDash" to "model:RecordsCalc.sum(UserData.rows(\"spiritDash\"))",
        "plans" to "model:UserData.rows(\"plans\")",
        "b3Teacher" to "model:UserData.rows(\"b3Teacher\")",
        "b3Cert" to "model:UserData.rows(\"b3Cert\")",
        "duanames" to "model:UserData.rows(\"duanames\")",
        "b10vnote" to "model:UserData.rows(\"b10vnote\")",
        "cards" to "model:UserData.rows(\"cards\")",
        "hcards" to "model:RecordsCalc.sum(UserData.rows(\"hcards\"))",
        "niyyat" to "model:UserData.rows(\"niyyat\")",
        "sharecodes" to "model:UserData.rows(\"sharecodes\")",
        "tadabburLog" to "model:UserData.rows(\"tadabburLog\")",
        "fontarch" to "model:RecordsCalc.sum(UserData.rows(\"fontarch\"))",
        "imgindex144" to "model:UserData.rows(\"imgindex144\")",
        "b3Shared" to "model:UserData.rows(\"b3Shared\")",
        "meds" to "model:UserData.rows(\"meds\")",
        "adhkarRem" to "model:UserData.flags(\"adhkarRem\")",
        "b10dnd" to "model:UserData.flags(\"b10dnd\")",
        "b12Quiet" to "model:UserData.flags(\"b12Quiet\")",
        "focus" to "model:UserData.flags(\"focus\")",
        "protectionLimits" to "model:UserData.flags(\"protectionLimits\")",
        "saver" to "model:UserData.flags(\"saver\")",
        "silat" to "model:UserData.flags(\"silat\")",
        "silence" to "model:UserData.flags(\"silence\")",
        "b12Elder" to "model:UserData.flags(\"b12Elder\")",
        "b20Mawarith" to "model:MawarithUi.solve(\"b20Mawarith\")",
        "b7Calc" to "model:UdNeedsSource.message(\"b7Calc\")",
        "b8MirathTree" to "model:MawarithUi.solve(\"b8MirathTree\")",
        "budgetPlan" to "model:UserData.inputs(\"budgetPlan\")",
        "hijriage" to "model:UserData.inputs(\"hijriage\")",
        "qada" to "model:UserData.inputs(\"qada\")",
        "b2QuoteCard" to "model:UserData.raw(\"b2QuoteCard\")",
        "b8Quote" to "model:UserData.raw(\"b8Quote\")",
        "b20Meds" to "model:UserData.rows(\"meds\")",
        "qr" to "model:UserData.rows(\"qr\")",
    )

    /** الشاشات اللي إعلانها مش `unread:` — دي بس اللي بتتعدّ مغطّاة. */
    private fun coveredIds(): Set<String> = behaviour.keys.filter { !dataSource[it].isNullOrBlank() && !dataSource[it]!!.startsWith("unread:") }.toSet()

    @Test fun everyMappedScreenDeclaresItsDataSource() {
        val missing = behaviour.keys.filter { dataSource[it].isNullOrBlank() }.sorted()
        val extra = dataSource.keys.filter { it !in behaviour }.sorted()
        assertEquals("screens with no data-source declaration: $missing", emptyList<String>(), missing)
        assertEquals("declarations for screens not in the map: $extra", emptyList<String>(), extra)
        val bad = ArrayList<String>()
        for ((id, d) in dataSource) {
            val kind = d.substringBefore(":", "")
            val v = d.substringAfter(":", "")
            // 2026-12-14 (أمر main): جسم التست نفسه بلا helpers — الـhelper المشترك كان بيدي
            // مصدر واحد لعشرات الصفوف (٩ صفوف على azkar.js). لو التست محتاج مصدر، يسمّيه بنفسه.
            val code = testBodies[behaviour[id]] ?: ""
            when (kind) {
                "asset" -> {
                    // الأصل لازم يتسمّى في كود التست نفسه. res/raw/<اسم> بيتكتب R.raw.<اسم>.
                    val named = if (v.startsWith("res/raw/")) code.contains("R.raw." + v.removePrefix("res/raw/"))
                    else code.contains("\"" + v + "\"")
                    if (!named) bad += "$id→$d (asset not named by its test)"
                }
                // 2026-12-14 (أمر main): الرمز لازم يكون **النداء الكامل** زي ما هو مكتوب في جسم التست
                // (`UserData.rows("notes")`)، مش اسم الكلاس. اسم الكلاس كان بيسمح لرمز واحد مشترك
                // إنه يعدّي عشرات الصفوف.
                "model" -> if (!code.contains(v) || !v.contains(".")) bad += "$id→$d (call not in its test)"
                "none" -> if (v.trim().length < 20) bad += "$id→$d (no written reason)"
                "unread" -> if (v.trim().length < 20) bad += "$id→$d (no written reason)"
                else -> bad += "$id→$d (unknown kind)"
            }
        }
        assertEquals("data-source declarations that do not hold: ${bad.sorted()}", emptyList<String>(), bad)
        val by = dataSource.values.groupingBy { it.substringBefore(":") }.eachCount()
        println("DATA_SOURCE=${dataSource.size}/${behaviour.size} asset=${by["asset"]} model=${by["model"]} none=${by["none"]} unread=${by["unread"]} COVERED=${coveredIds().size}")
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
        // 2026-12-14 (أمر main): `unread:` معناها الشاشة بتقرا بيانات والتست مابيسمّيهاش — فمش مغطّاة،
        // وبتتحسب في القايمة. `none:` (مفيش بيانات مشحونة والسبب مكتوب) مغطّاة بحق.
        val uncovered = (registered - coveredIds()).sorted()
        println(
            "REGISTERED_SCREENS=${registered.size} BEHAVIOR_COVERED=${behaviour.size} " +
                "UNCOVERED=${uncovered.size} DATA_SCREENS=${dataScreens.size} " +
                "DATA_COVERED=${(dataScreens intersect behaviour.keys).size} baseline=${BASE_UNCOVERED.size}",
        )
        assertEquals("uncovered screens changed: ${uncovered.sorted()}", BASE_UNCOVERED.sorted(), uncovered)
        // 2026-12-20 (توصيل): البوابة G46 بتحرس «أي شاشة جديدة بلا تست تفشل» بسطر صريح اسمه
        // grown.isEmpty(). المساواة فوق أقوى منه (بتقفل الزيادة والنقص مع بعض)، والسطر ده بيفشل
        // **بالأسماء الجديدة** بدل ما يقول «القايمة اتغيرت» — نفس الحرس، رسالة أدق.
        val grown = uncovered.toSet() - BASE_UNCOVERED
        assertTrue("grown.isEmpty() — شاشات جديدة بلا تست: ${grown.sorted()}", grown.isEmpty())
    }

    /** السقف ينزل مش يطلع: أي شاشة اتغطت لازم تخرج من القايمة، وأي شاشة جديدة من غير تست بتفشل. */
    @Test fun baselineOnlyShrinks() {
        val stale = (BASE_UNCOVERED intersect coveredIds()).sorted()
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
        const val BASELINE_MAX = 0

        /**
         * الشاشات اللي لسه ملهاش تست سلوك، **بالاسم مش بالعدد** — والقايمة دي هي الرقم نفسه
         * (البوابة بتقارنها مساواة باللي مقيس على الشجرة).
         *
         * ٦٢ شاشة بيانات مستخدم في `UserDataSpecs`: ١٣ منهم اتغطّوا بتستات حقيقية
         * (٥ في `WaveOneScreensTest` + ٨ في `WaveOneRecordsTest`)، و٤٩ لسه.
         * `libLicenses` كانت هنا واتغطّت (أصل مولّد) — فالقايمة ٤٩. الباقي ٤٩ شاشة بيانات مستخدم.
         */
                // 2026-12-14 (أمر main): القايمة بالاسم. الـ68 = 49 شاشة بيانات مستخدم بلا تست
        // + 19 شاشة إعلانها `unread:` (بتقرا بيانات والتست مابيسمّيهاش) — دي مش مغطّاة.
                // 2026-12-14 (أمر main): القايمة بالاسم. الـ71 = 65 شاشة بيانات مستخدم بلا تست
        // + 22 شاشة إعلانها `unread:` (بتقرا بيانات وجسم التست مابيسمّيهاش) — مش مغطّاة.
                // 2026-12-14 (أمر main): الأساس 051783b2 — القايمة بالاسم، والعدد مساواة. الـ79 =
        // 57 شاشة بلا تست + 22 إعلانها unread: (بتقرا بيانات وجسم التست مابيسمّيهاش).
                // 2026-12-14 (أمر main): الأساس 051783b2. القايمة بالاسم، والعدد مساواة مع BASELINE_MAX.
        // الـ85 = شاشات بلا تست على الشجرة + الشاشات اللي إعلانها unread: (بتقرا بيانات
        // وجسم التست مابيسمّي النداء). أي شاشة جديدة بلا تست بتفشل بالاسم.
                // 2026-12-14 (أمر main): الأساس 051783b2 + پاتش الموجة. القايمة بالاسم، والعدد مساواة
        // مع BASELINE_MAX. الـ47 = شاشات بلا تست + الشاشات اللي إعلانها unread: (بتقرا
        // بيانات وجسم التست مابيسمّي النداء). أي شاشة جديدة بلا تست بتفشل بالاسم.
                // 2026-12-14 (أمر main): الأساس 051783b2 + پاتش الموجة. القايمة بالاسم، والعدد مساواة
        // مع BASELINE_MAX. الـ36 = شاشات بلا تست + الشاشات اللي إعلانها unread: (بتقرا
        // بيانات وجسم التست مابيسمّي النداء). أي شاشة جديدة بلا تست بتفشل بالاسم.
                // 2026-12-14 (أمر main): الأساس 051783b2 + پاتش الموجة (0ce3b748). القايمة بالاسم،
        // والعدد مساواة مع BASELINE_MAX. الـ36 = شاشات بلا تست + الشاشات اللي إعلانها unread:.
        val BASE_UNCOVERED: Set<String> = setOf()
    }
}
