# حالة مفتوحة — بنود مقيسة لسه ما اتقفلتش

سجل البنود اللي **اتقاست** ولسه مفتوحة. كل بند بمصدره، عشان ما يضيعش بين الدورات.
آخر تحديث: 2026-12-12 · `fix/d03-d04-d07`

## محتوى

- **`riyad1` — `no-catalogue-book`**: من ٤٩٠ مفتاح في `zsi_keys.tsv`، **٤٨٩ قابلين للفتح وواحد لأ**.
  المصدر: `python3 tools/zsi_openable.py --tree . --out app/src/main/assets/zsi_keys.tsv`
  ⇒ `TABLE keys=490 (openable=489 + raw=1)` · `OPENABLE keys=489 of 490 · unopenable=1` · `UNOPENABLE riyad1 no-catalogue-book`.
  الحالة: مفتاح الفهرس بيشاور على كتاب مش في الكتالوج. **البند مسجّل، مش متصلّح.**
- **`riyad01.lzma` (٢٤٠٬٧٦١ ب) و`riyad_idx.lzma` (١٣٬١٧٠ ب)**: موجودين على القرص ومفيش صف في
  `oi_books.json` بيشاور عليهم. الصف الظاهر `ry12014` بيشاور على `riyad.js` (١٬٥٠٠٬٨٢٩ ب).
  مسجّلين في `app/src/main/assets/vol/data/HIDDEN.tsv`. **الملفات ما اتشالش.**
- **صفّان طلبهم `catalogue_patch` يتشالوا (`ibnqywabil` · `ibnqydawa`)** — ما اتشالش:
  `files: []` فمفيش إثبات تكرار بالبصمة. القاعدة: ما تشيلش صف قبل ما تثبت التكرار.

## بوابات

- **«PASS أقل ≠ بوابة أضعف»** — رقم البوابات **مش مقارن بين شجرتين**. قياس 2026-12-12:
  `main` `5c5393a` = `PASS=107 FAIL=11 N/A=1` · `fix/d03-d04-d07` `a182f95` = `PASS=96 FAIL=17 N/A=8 SKIP=1`.
  السبب: الفرع فيه ٤٠+ كوميت محتوى (٤٩٠ كتاب · ٣٠٤٬٦٨٢ قسم) فبوابات المحتوى بتنطبق فعلًا —
  `G107` · `G122` · `G123` · `G124` · `G137` **مش موجودة على `main`** لأن الكتب مش هناك.
  **أي رقم بوابات لازم يطلع ومعاه الشجرة والـsha، وإلا المقارنة غلط.**
- **`G46`/`G79` — «تست مش موجود» غلط في تشخيصه**: التستات **موجودة** بس مش في `UiTest.kt`.
  `theSurahEntryButtonOpensTheMapForThatSurah` موجود في `SurahMapTapsTest.kt:69` ·
  `listsEveryShippedTafsirAndEachRowOpensItsRegisteredScreen` في `TafsirListScreenTest.kt:48` ·
  `theScreenCallsBothEnginesForReal` في `RepairWiringTest.kt:26`.
  الفحص في `BehaviorCoverageTest.kt:69` بيدوّر على `Regex("fun $t\\(")` في `ui` = **`UiTest.kt` لوحده**.
  **العيب في نطاق الفحص مش في التستات** — والصلاح توسيع النطاق لكل `app/src/test/**` + سطرين في خريطة
  `behaviour`، مش رفع `BASELINE_MAX` ومش كتابة تستات جديدة.

- **`G46` / `G79` — `repair` و`tafsirList`**: شاشتين حقيقيتين (`Screens.kt:99` · `Screens.kt:201`)
  بلا تست سلوك. خط الأساس في `BehaviorCoverageTest.kt:81` هو `setOf()` و`BASELINE_MAX = 0`
  وتعليقه «بينزل مش يطلع» ⇒ تحديثه = رفع السقف من ٠ لـ٢. **محتاج قرار: تستين ولا سقف.**
- **`G79` — `surahmap->theSurahEntryButtonOpensTheMapForThatSurah`**: تست مذكور ومش موجود.
- **`G82`** = `N/A` مش `PASS` لما `render/coverage.tsv` مش موجود. البوابة لسه بتقبل الغياب كـN/A.
- **`G125`** — ٣ تعريفات خاملة في `ZadKnowledgeMap.kt`: `LAYER_SEERAH:442` · `screenX:785` · `screenY:788`.
- **`G84`** — `app/src/main/assets/oi_new6.pack` اتغيّر بلا تثبيت بصمة.
- **`G83`** — العدد اليدوي زاد من ٢ لـ٧٦ شاشة.
- **`G94`** — `RepairScreen.kt` زر أساسي بلا تصنيف · `QuranScreens.kt:SurahScreen` تصنيف بلا زر.
- **`G87`** — `AdhanSettingsUi.kt:183` مسار ضغط بلا توكن لمس.
- **`G89`** — `HomeOrnate.kt:292` مدة `6000ms` مكتوبة بالإيد بدل التوكن.
- **`G28`** — `ReaderToolbar.kt:ReaderToolbar` في الفهرس المحسوب بلا فحص.
- **`G8`** — `HomeOrnate.kt` بلا `!!` (V69).
- **`G101`** — جزء `map_polygons` غايب من `ZadKnowledgeMap.kt`.
- **`G107` · `G122` · `G123` · `G124` · `G137`** — عيوب استخراج العناوين والأقسام على
  **٤٩٠ ملف / ٣٠٤٬٦٨٢ قسم**: ٥٩٬٩٢١ قسم بمتن فاضي بلا سند · ٨٢٬٥٣٣ عنوان بلا أثر مصدر ·
  ٣٬٣٠٦ عنوان > ١٢٠ حرفًا · ٢٠٩ عنوان مكرر من المتن · ٥٨٥ إشارة فهرس خارج المدى في ٤١ جزء.

## بنية

- **`VisualCoverageTest` بيعمل `Startup.auto = false`** وما بينادي `CorpusSearchIndex.ensure()`،
  فـ`statusLine()` بيرجع `State.Idle` والحالة «الفهرس مبني» مستحيل تترسم
  (`CorpusSearchIndex.kt:406-425`). **العيب في الهارنس مش في الشاشة** — مسجّل في
  `tools/digits_states_baseline.txt` كـ`DEFERRED` لحد ما الهارنس يتصلّح.
- **الكومبايل المحلي مش متاح على البوكس ده**: `java 11.0.30` (AGP 8 عايز ١٧) · صفر `android-sdk` ·
  مفيش `~/.gradle` · مفيش `local.properties`. **الـCI هو الكومبايلر الوحيد.**
