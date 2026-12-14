# أخطاء النهاردة — قواعد مش بوابات

كل صف هنا إما بوابة مشغّلة (اسمها ورقمها) أو قاعدة مكتوبة. الصفوف اللي مالهاش بوابة مكتوب
عليها **«قاعدة مش بوابة»** — ومش بتتشال من السجل. السبب إنها لو اختفت، العطل بيرجع بلا أثر.

---

## الفهرس — إيه اللي بيوقع، في ٦ سطور

**(١) البوابة كانت بتقيس جزءها أو نفسها وبتحكم على الكل** — المشغّل بيطبع ٣ من ٤٤ · ٧ شاردات تُقتل والمجموع يتعرض كأنه الطقم · فاحص العلامات بيقرا سطر العلامة ضمن «فوق» · الباك بيتقارن ببين التطبيق مش بالشجرة.

**(٢) البوابة كانت بتقيس كلام بدل قياس** — كود ميت · علامة بلا فحص · `ACCEPT_UNTESTED` · تعليق في الكود اتاخد كحقيقة · رقم مكتوب بالإيد جنب محتوى بيتغيّر.

**(٣) القياس بلا مقام مش قياس** — `shards=N/M` · `printed=N/M` · `marks ⇒ MISSING` · `window=N` · «٣٧٨ فاشل» من غير «من كام».

الشرح الكامل تحت كل عنوان في الأقسام اللي بعد الفهرس.

## (١) `git apply --check` ≠ إثبات → **بوابة: G235**
ستة أنواع عيوب عدّت الفحص في يوم واحد: hunk مقطوع · `tmp/` مسرّب · base قديم · ملف untracked
ناقص · رقم بوابة مكرر · كود لا يُصرَّف. الإثبات = `tools/patch_proof.sh` (تطبيق + `py_compile`).

## (٢) رقم بوابة مكرر بين وكلاء → **بوابة: G232**
`G228` اتكتب عند وكيلين، وكل شجرة نضيفة لوحدها. السجل `tools/gate/gate_id_claims.tsv`،
والرقم بيتحجز قبل الاستخدام.

## (٣) ملف مولّد بيتعدل بإيد → **بوابة: G233**
`Integrity.kt` سطر ٤ مكتوب عليه `GENERATED` واتعدّل بإيد مرتين. المولّد بيمسح التعديل في أول
تشغيل، فالشجرة بتفضل صح في الظاهر وغلط في الواقع. السجل `tools/gate/generated_files.tsv`.

## (٤) `grep | head` كحكم → **بوابة: G238** + القاعدة
`grep ... | head -20` اتبني عليه حكم «مفيش `dependsOn`» والسطر ٥٩٢ كان موجود. النتيجة المقصوصة
اتعاملت كأنها كاملة.
**القاعدة:** أي `grep` بيبني عليه قرار يطلع عدّاد كامل. `| head` مسموح للعرض بس، مش للحكم.
`G238` بيمنع `grep ... | head` في سكربتات الأدوات.

## (٥) شِردة بتطبع `SHARD_FAIL` وبتخرج 0 → **بوابة: G234**
رن 49109171256: شردة ١ `SHARD_FAIL=11` · شردة ٢ `SHARD_FAIL=9`، والـjob أخضر. «18/20 نجحت»
كان معناه «18 خلصت». القاعدة في `tools/shard_exit_gate.sh`، والبوابة بتشغّله بأرقام مزروعة.

## (٦) فاحص معطوب بيولّد تصنيف منتج → **مفيش بوابة (كوتلن)**
`ButtonSweepRobolectricTest` فيه صفر `performTextInput`، فكل زر «أضف» بيتدوس والخانة فاضية ⇒
`NO_RESPONSE`. ١٠ أزرار اتصنّفوا «عطل منتج» وهم مش عطل.
**القاعدة:** أي فاحص لازم `--selftest` بيزرع الحالة اللي المفروض يمسكها قبل ما نصدّق نتيجته.

## (٧) رسالة خطأ عامة → **مفيش بوابة (كوتلن)**
`MainActivity.kt:286` بيسجّل `bad=-1` بس، واسم الملف بيتكتب في `ErrLog` ومش بيتقرى ولا بيتعرض.
**القاعدة:** كل رسالة عطل تسمّي الملف · المتوقع · الفعلي · السبب من مجموعة محددة.

## (٨) `--offline` قفل تنزيل Robolectric → **مفيش بوابة (مستني رن)**
`--offline` على gradle بيقفل كمان `org.robolectric:android-all-instrumented` اللي بيتنزّل **وقت
التشغيل**. ٥٢ فشل بيئة في رن واحد. الإصلاح المقترح `-Drobolectric.offline=true` +
`-Drobolectric.dependency.dir` **مش مقيس** بعد.

## (٩) تعليق في الكود اتاخد كحقيقة → **قاعدة مش بوابة**
بنيت اعتراضًا على سطر تعليق (`stage_packs.py`) والمولّد الحقيقي `sync_pins.py`. التعليق بيوصف
نية، مش سلوك. أي تصريح عن سلوك كود لازم AST أو قياس.

---

## قاعدة الكاناري (من غلطة النهاردة)
كل كاناري لازم يتأكد إن العطل **اتزرع فعلًا** قبل ما يشوف البوابة حمرّت.
مرتين في نفس اليوم كان الكاناري بيزرع حاجة تانية: `G999` اللي طلع مسجّل فعلًا، وسياق باتش
بأرقام سطر غلط طبّقه git بإزاحة. الاتنين طلعوا `SELFTEST 4/5` واتصلحوا قبل الدفع.
**زرعت؟ لا ⇒ الكاناري غلط، مش البوابة.**

## (١٠) دفع والفحص لسه حمرا → **قاعدة: الفحص قبل الدفع، مش بعده**
دفعت `e44b7e7` والـselftest بتاع `G232` كان **٤/٥**: نطاق «الصف القديم» بقى محلي المالكين، والحالة
المزروعة كانت بمالك `agent-b` فاتخطّت. اتصلحت في `e2ba338`.
**القاعدة:** أي دفع بيتسبقه تشغيل الفحص اللي بيغطيه، ومخرجاته هي اللي بتقرر — مش الذاكرة إنه كان شغّال.

## (١١) اسم وصفي اتاخد كمالك → **بوابة: G232 (`BLOCK_OVERLAP`)**
`a11y-agent` و`silentwrite` طلعوا نفس الوكيل `agent-01M9QG8JGH2CQRZYNTJHSRRQ5F`، والجدول حسبهم
مالكين فطلع «بلوك مشترك». المالك هو المعرّف، مش الاسم الوصفي.

## (١٢) قاعدة «الأطول الأول» طلّعت ١٤ إنذار كاذب → **بوابة: G442**
`apple_limits.py:252` بدائله معكوسة (`clickable|zadClickable`): الأقصر بيمنع الأطول إنه يتطابق أبدًا.
القاعدة اللي اتكتبت أول مرة كانت **ترتيب الطول**، فعلى نفس الملف طلّعت ١٤ إنذار على `fadeIn` قبل
`slideOutHorizontally` — بدائل مش بادئة ولا محتوى، ومفيش عطل. بوابة بتصرخ على الصح بتتشال بعد أسبوع.
**القاعدة:** شرط البوابة هو **العطل**، مش شكل الكود: بديل بيمنع بديل أطول من إنه يتطابق =
(بادئة له) أو (حاصل جوه). ترتيب الطول لوحده مش عيب مطابقة ومش بندخل فيه.
الملف مرتّب الأطول-الأول برضه، فالقاعدة الشكلية متحققة من غير ما تبقى حكم.
## (١٢) مكتبة بتسجّل: غياب مفتاح التشغيل = no-op ناجح، مش خطأ → **بوابة: G48**
`captureRoboImage` في Roborazzi من غير `roborazzi.test.record` **مش بيكتب الملف أصلًا**، والتست
بيعدّي أخضر وهو مش مصوّر حاجة. اتكشف ٢٠٢٦-١٢-١٣ على أربع ملفات (`DirectionShotsTest` ·
`ScreenshotCaptureTest` · `KMapShotTest` · هارنس الزراير): صور بتتسجل، ومحدش بيسجل حاجة، والبوابة خضرا.
**القاعدة:** أي أداة بتحفظ نتيجة، لازم بوابة تتأكد إن الملف **موجود وفيه حبر** — مش إن النداء حصل.
`isFile` لوحده ما بيكفيش (إطار أبيض بيكتب PNG سليم)، فالدليل بكسلات: `getPixel`/`PixelProof.assertHasInk`
(حبر > ٥٠ وألوان ≥ ٨). صورة فاضية = MISSING مش PASS.
## (12) a consistency gate mistaken for a currency gate -> gate: G364
`:app:verifyCorpusSha` proves the pack handed to the build is the one the branch pins. It cannot see
that the branch's own pin is old: `origin/main` pinned `b512bbf7` / 68,560,422 while release
`corpus-v1` held `9c7719d2` / 118,043,939, and every build stayed green. Rule: a gate that compares a
file to a pin answers "is it the file we expected", never "is it the current file". Currency needs a
second, named source of truth - here the release the build downloads from, read through the GitHub
API (size + sha256 digest), not guessed. `--severity warn` keeps `main` buildable until the shipping
sync, and turns to `fail` once shipping is done.

## (13) a readiness check that asks about the pack, not the content -> gate: none (Kotlin) / two tests
`CorpusImport.check` decided whether to show the import screen from `Packs.corpusReady` alone. That is
"is the corpus pack open", not "does the app have books". On the 2026-12-13 tree the APK ships 675
volumes + 312 index files under `assets/vol/data/oi_lz`, `corpusReady` is false because the pack is not
inside the APK, so the app opened on the import screen with the whole library inside it. Rule: a
readiness check asks about the thing the user needs (content), and treats an optional accelerator (the
pack) as an accelerator. Measured counts come from two sources and the larger wins: the build's own
declaration (`Integrity.VOL_FILES`) and the actual `assets/vol/data/oi_lz` listing; a failed listing is
-1 ("unknown"), never 0 ("none"). Tests: `CorpusImportPolicyTest.theImportScreenIsForMissingContentNotForAMissingPack`
and `CorpusImportCheckTest.contentInTheApkTreeMeansNoImportScreenEvenWithNoPack`.


## (14) four gates reported green; only a planted fault tells you whether the green is real -> gates: G88 · G442 · G203 · G_License
2026-12-14. A gate that stays green with the fault it exists to catch is worse than no gate: it is a
promise the project relies on. Each of these four was given the fault it exists to catch, planted on a
real copy of the tree, measured, then removed. **All four went red and named what they found.**

| gate | fault planted | line it printed |
|---|---|---|
| `G88` (contrast 4.5) | `CONTRAST_TEXT_SMALL_MIN` 4.5f -> 4.6f (ink sits at 4.50) | `L2 FAIL التباين ٤٫٥ — جمر/A: الحبر الباهت 4.57 · كهرمان/A: الحبر الباهت 4.59 · كهرمان/A: حبر التمييز 4.51` |
| `G442` (alternation order) | `apple_limits.py:196` `zadClickable\|clickable` -> `clickable\|zadClickable` | `FAIL tools/apple_limits.py:196 «clickable» جوه «zadClickable» · shadowed_alternatives=1` |
| `G203` (gate coverage) | a gate module with `AUTO_REGISTER` and no canary | `G203 ⇒ FAIL · 3 مشكلة` (2 before the plant; it counted the new one) |
| `G_License` (book licences) | a row for real key `z144` with no licence, no source, no reason | `بلا رخصة 0⇒1 · معرّف مصدر ناقص 2⇒3 · رابط مصدر ناقص 137⇒138` (seven counters moved) |

**Rule:** a green means nothing until someone has planted the fault and watched it go red. Record the
planted fault next to the gate, not the green.

**And the finding that came out of the last row:** a licence row whose key is **not in the shipped
catalog** was ignored in silence. Someone adds a row with a mistyped key, believes a book is
documented, the gate says nothing, and the book ships undocumented — a false belief about coverage,
which is the same class as a silent write. `gate_license` now counts those rows and fails, naming the
keys. It found three on the day it was added: `ar-stems` (a stem file, not a book), `key` (the table's
own header row being read as data) and `ry12014` (a key absent from `oi_books.json`).

**A planted fault must land where the gate actually measures.** The first `G88` attempt put the pale
ink in `PaperTone.inkHex`; the gate did not move, because `L2` computes contrast from the `Themes22`
palettes. The gate was right and the experiment was wrong — say so before reporting a gate as blind.

## (15) known scope limits of gates that are otherwise honest — do not read these greens as coverage
`G88` (contrast) computes from the `Themes22` palettes and its own `inkOn` logic. It does **not** read
`PaperTone.inkHex` (`app/src/main/java/com/zadmuslim/app2/PaperTone.kt`), which is the function the
screens actually call to pick the ink. A defect that lands inside `inkHex` — a pale colour returned
there — moves no counter and prints the same numbers. Proven 2026-12-14: planting `"#DDDDDD"` as the
return of `inkHex` left `G88` green with byte-identical output. **So a `G88` green covers the palettes,
not every ink the app draws.** Closing it means either making `inkHex` read from the palettes or adding
a check that compares the two; until then, treat this line as the limit.

`G212` (write results) **did not** flag a write whose value is dropped as the tail of a `when` branch:
```kotlin
fun f(p: Int) { when (p) { 1 -> CryptoStore.write("k", byteArrayOf(2)); else -> println("y") } }
```
It was caught 2026-12-14 and closed the same day: `discarded()` now resolves the `when`'s own context —
a branch value is consumed when the `when` is assigned, returned, or passed as an argument, and thrown
away when the `when` is a statement. Planted four ways on a real tree, all as intended: statement
`when` branch tail **red** (`when-branch-tail`), assigned `when` branch tail **green**, a write
followed by another statement inside a branch **red** (`statement-then-more`), and a write used as the
`when` condition **green**.

## SHARD_RAN_ZERO_TESTS — شِردة ما نفّذتش ولا تست وعدّت كأنها خضرا (2026-12-14)

**العطل:** رن `49194609820` · `shard 12/20` · خطوة «Seed the Robolectric android-all jars» وقعت
بـ`curl exit code 22` (٢٠ شِردة بتنزّل نفس جرّين Robolectric في نفس اللحظة من repo1.maven.org).
الشِردة **ما شغّلتش ولا تست**، واللي طلع هو تحذير `No files were found with the provided path:
**/build/test-results/**/*.xml`. يعني شِردة بصفر قياس بتعدّي، والطقم يبان أخضر لأن محدش ناقضه.

**الحارس:** بوابة التنفيذ في `app-tests.yml` بقت تعدّ ملفات XML: صفر ملف ⇒
`::error::SHARD_RAN_ZERO_TESTS` وخروج ١. الجملة المطبوعة: «القياس مش صفر، القياس ما حصلش».

**الإصلاح الجذري:** جوب `seed-jars` بينزّل الأربع ملفات مرة واحدة ويرفعهم أرتيفاكت، والشِردات
بتستعيد منهم (صفر شبكة جوه الشِردة). والفشل مفرّق: `429/403/503` = استنى بمضاعفة وأعد، أي كود
تاني = فشل بالاسم. والأرتيفاكت الناقص = `SHARD_SEED_MISSING`.

**القاعدة اللي طلعت من الليل (مرتين):** كاش قديم أو ملف ناقص بيخلي «أخضر» يعني «ما اتقاسش».
امسح الكاش، اذكر الـsha، وتأكد إن عدد المدخلات المقيسة أكبر من صفر قبل ما تصدّق أي أخضر.

## 2026-12-14 — `ojc02`: السطر الزيادة كان نقص في الأصل، مش تلويث في الريپاك

**العَرَض:** بعد دمج باندل الريپاك، مقارنة نص ٢٤ مجلد `ojc` قبل/بعد: ٢٣ متطابقين حرفيًا
بعد تحييد المفتاح، و`ojc02` فيه سطر زيادة `DB.oi=window.DB.oi||{};`.

**القراءة الأولى (اترفضت):** «الباندل لوّث مجلدًا». **القراءة المقيسة:** السطر ده هو **رأس
الملف اللي المولّد بيكتبه** — `tools/build_oi_part.py:494`:
`head = 'DB.oi=window.DB.oi||{};DB.oi["%s"]=' % a.key`.

**والعدّ على ٢٤ مجلد:** قبل الريپاك **٢٢** فيهم الحارس، و`ojc02` و`ojc_idx` هما اللي
ماكانوش فيه. بعد الريپاك **٢٣** فيهم الحارس — يعني `ojc02` **اتطابق مع أخواته**، والقديم
هو اللي كان بره الوصفة. **الحكم: السطر يفضل.**

**و`ojc_idx` بلا الحارس لسبب مختلف:** شكله مش مجلد نص، هو فهرس — ورأسه
`window.DB=window.DB||{};DB.oiIdx=DB.oiIdx||{};DB.oiIdx["ojc"]=[…]`. والقارئ بيدوّره
بالاسم ده بالظبط (`OiLib.kt:127` → `DataJs.parse(own, "oiIdx[\"ojc\"]")`). المقيس:
يفك ١,٦٧٨,٤٦٦ حرف · ٢٣ مدخل (id 1..23) · و٢٣ ملف `ojc01..23` على القرص. **الشرط اللي
خلى مجلدًا يفتح فاضي (مفتاح القارئ ≠ مفتاح الملف) مش قائم هنا.**

**ودي مقارنة عقد بيانات — مش تشغيل للقارئ في Robolectric.** البند **مفتوح** لحد ما القارئ
يتشغّل على `ojc` فعلًا في تست ويوري محتواه.

**القاعدة:** فرق في مجلد واحد مقابل مصدره = تشكيك في الباندل، **إلا** لو المولّد نفسه
بيكتب الفرق — ساعتها القديم هو المشكوك فيه. الحكم من كود المولّد، مش من البوابة.

## 2026-12-14 — اللي بيقرأ من الباك بيرجّع فاضي في الـJVM، واللي بيقرأ أصلًا سايبًا بيشتغل

**الجملة اللي اتقاست:** أي قارئ بيمرّ على `BookPack.volumeJs(...)` بيرجّع قائمة فاضية في تست
الـJVM، وأي قارئ بيفتح ملفًا سايبًا في الشجرة بيشتغل.

**الدليل — نفس الشجرة، نفس الليل، مصدرين مختلفين:**
- `SurahMapTest` بيقرأ `app/src/main/assets/surah_maps/surah_map_00N.json` بقراءة ملف عادية
  → رجّع أرقامًا حقيقية في رن `49194609820` (`2407` موضوعًا، `170` loose، `4` للفاتحة).
- `Hisn.chapters()` (`Hisn.kt:22`) بيقرأ `BookPack.volumeJs("data/hisn106.js") ?: return emptyList()`
  → رجّع صفرًا في رن `49200288262` (`hisn must have chapters`).
- `Wd117.entries()` (`Sources.kt:24`) بيقرأ `BookPack.volumeJs("data/wd117.js")`، و`data/wd117.js`
  **مش موجود سايبًا في الشجرة أصلًا** → صفر بلا رسالة (`expected:<139> but was:<0>`).

**النتيجة:** ده عطل واحد باسمه (مسار الباك في بيئة التست)، مش عدة أعطال. ومش سبب مؤكد لـ
`Data.ready` لحد ما سطور `WD117_LOAD` تطلع من `ci/sources-probe`.

**العلاج المطلوب (بعد التشخيص، في تغيير مستقل):** القارئ مايرجّعش `emptyList()` وهو مش قادر
يقرأ — يرمي باسم المجلد والمسار اللي دوّر عليه، واللي بينادي يمسك ويوري حالة خطأ مسمّاة.

## 2026-12-14 — «design: pinned-by-contract» مش بيخلي الرقم صح

**القاعدة اللي تتقال لكل المشروع:** البين بيبقى بين لما **الحاجة اللي بيشير ليها هي اللي بتنتجه**.
الرقم المكتوب بالإيد جنبه تعليق واثق **أسوأ من مفيش رقم**، لأنه بيقرأ كأنه مقصود ومراجَع.

**والدليل من نفس الليل:** `SurahMapTest` كان فيه `assertEquals(46, s2.blocks.sumOf { it.topics.size })`
مكتوب جنبه `design: pinned-by-contract` — والمصدر المشحون `surah_map_002.json` فيه **١٣٠**. الرقم
فضل غلط لحد ما اتشال، **والتعليق هو اللي كان بيخلي حد يثق فيه**. وده السبب إن المولّد لازم يكون
من القارئ نفسه، مش من سكربت تاني بيتفق معاه في أربع حقول.

## 2026-12-14 — التست الأحمر اللي فيه رقم كان بيقول الحقيقة، وإحنا اللي حسبناه ضوضاء

`ArchiveFingerprintTest` كان بيقول `expected:<2416> but was:<637>` طول الليل، واتقرأ كـ«رقم بايت
محتاج تحديث». الحقيقة: **٦٣٧ هو عدد مداخل الباك اللي الـCI بينزّله من إصدار `corpus-v1`، والشجرة
فيها ١٧٣٨**. يعني التست كان بيقول إن الباك أقدم من مصدره بـ١١٠١ مدخل، وإحنا كنا بنصلّح الرقم.

**القاعدة:** تست أحمر فيه رقمين مش ضوضاء — هو أرخص قياس متاح. **الرقم الغلط هو اللي بيتصلّح،
والرقم الصح هو اللي بيتفسّر.** ولو الرقمين مااتفسّروش، العيب في الفهم مش في التست.

**والحارس دلوقتي:** `tools/gate_pack_matches_tree.py` — بيقارن مانيفست الباك بأسماء وأحجام
`tools/MANIFEST_ALL.tsv`، وبيفشل بالرقمين (`الباك 637 · الشجرة 1738 · ناقص 1101`)، وبيرجّع
`NOT-MEASURED` وخروج ٢ لو المانيفست مش موجود — لأن «مش قادر أقيس» مش نجاح.

## 2026-12-14 — العيب الحقيقي في المشروع: نسخ يدوية من بيانات مشتقة

تلات مرات في ليلة واحدة، وكلها نفس الشكل: **حاجة المفروض تتولّد، مكتوبة بالإيد، وبتتأخر عن مصدرها.**

1. **أرقام المحتوى في التستات** (`assertEquals(1063, …)`) — اتحادّت لعدّاد مولّد من القارئ.
2. **`tools/PACK_KEYS.txt`** — قائمة مفاتيح يدوية؛ `build_pack.py --dry-run` بيقول ناقصة
   `arb · bk · dalil · data:الأدب المفرد · سنن أبي داود · سنن ابن ماجه · سنن الترمذي`.
3. **الباك المنشور `corpus-v1`** — أصل يتنزّل بدل ما يتبني: **٦٣٧ مدخلًا مقابل ١٧٣٨ في الشجرة**.

**القاعدة:** أي ملف بيتكتب بالإيد وبيوصف شيئًا بيتغيّر = عيب، حتى لو صح النهارده. الحل واحد:
مولّد + `--check` في البوابة، والملف يتكتب بأمر مش بإيد. والبوابة اللي بتقيس النسخة اليدوية
لازم تفشل لما تتأخر، وترجّع `NOT-MEASURED` لما ماتقدرش تقيس — مش تعدّي.

## 2026-12-14 — طقم بوابات بيقول عدّادًا بلا أسماء غير قابل للاستخدام

سجل `deliver` على `88e74a1e`: `FAIL=44` والرسالة مطبوعة لـ**٣ بوابات بس** (`G301` · `G400` · `G690`).
الـ٤١ الباقيون في العدّاد وبلا اسم ولا سبب. **بوابة فاشلة لازم تطبع اسمها ورسالتها، دايمًا** — لأن
الطقم بيشتغل ٣ الصبح، وساعتها عدّاد بلا أسماء مش تقرير، هو لغز. الإصلاح في مشغّل البوابات:
كل فشل بيتطبع باسمه، ولو مفيش رسالة يتطبع `(بلا رسالة)` صريحة بدل ما يختفي.

### G101: بوابة خضرا مش دليل إن الپاتش صح (2026-12-14)

البوابة بتقيس الانحراف عن قاعدة، مش صحة السلوك. باتش G101 اللي بيرجّع
`.then(Modifier.zadTouchRipple(src))` بلا شرط عدّى البوابة بنفس درجة الباتش الصح، وهو بيرسم موجتين
لما الشاشة تجيب `indication` بتاعها — عكس قرار ١٢ ديسمبر المكتوب فوق السطر نفسه.
أي باتش بيغيّر سلوك يتقارن بالقرار المكتوب، مش بلون البوابة.
المعتمد: تحديث الـneedle في `tools/INTERACTION.txt` — السلوك ما اتغيّرش.

## البوابة بتقيس جزءها وبتحكم على الكل

أربع حالات في ليلة واحدة، وكلها نفس الشكل: أداة بتشوف جزءًا من الحقيقة وبتصدر حكمًا على الكل.

- مشغّل البوابات بيطبع **٣ رسائل من ٤٤** ويعدّ ٤٤.
- **٧ شاردات** بتُقتل عند `timeout-minutes` والملخص بيعرض المجموع كأنه الطقم كله.
- فاحص علامات `arity` بيقرا سطر العلامة نفسه ضمن «فوق» ⇒ كل علامة كانت هتعدّي ببلاش.
- الباك المنشور بيتقارن ببين التطبيق ومابيتقارنش بالشجرة (٦٣٧ مقابل ١٧٣٨).

**المؤشر الإحصائي: رقم بلا مقام.** أي تقرير بيطلع رقمًا لازم يطلع معاه المقام:
`shards=N/M` · `printed=3/44` · `marks=0 ⇒ MISSING` · `window=10 lines`.
رقم بلا مقام مش قياس، هو نصف قياس.

# حراسة عند المستهلك على حالة المنتج بيمنعها = كود ميت (2026-12-14)
MushafMap: load() بيفلتر a.length() < 5 قبل التخزين، فـv[1..4] مستحيل يطلع بره المدى. الحراسة اللي اتكتبت عند المستهلك كانت ميتة. العطل الحقيقي في نفس الملف: a.getInt بترمي JSONException على قيمة نص أو null، وensure() (catch Throwable) بتبلعها وترجّع false => خريطة مصحف فاضية بصمت. القاعدة: قبل أي حراسة، اسأل: هل المنتج بيمنع الحالة؟ لو بيمنعها، الحراسة عند المستهلك كود ميت والعطل في المنتج. والإصلاح: المنتج مايبلعش الفشل — الصف يتسقّط باسمه في قايمة، والفاضي كله يبقى خطأ ظاهر في السجل.

### بوابة معرّفة ومش مسجّلة = بوابة مش موجودة (2026-12-14)
G413 اتكتبت كدالة في gates.py ومحدش ضافها لـGATES، فالعدّاد فضل 230 والبوابة ماشتغلتش في أي رن، وكل العلامات (4، VERIFIED=4) كانت مش مقيسة. الحكم على البوابة مش بوجود الكود، بالظهور في السجل وباسم في الملخص. الفحص: python3 -c "import tools.gates as g; print(len(g.GATES), any(x[0]==G413 for x in g.GATES))" — والبوابة الجديدة على المشغّل لازم تفشل على أي def GNNN مش مسجّل.

### إصلاح بيبلع الفشل بدل ما يظهره = رجوع بالمستخدم لورا (2026-12-14)
MushafMap.load: صف مرفوض كان بيوقّع الاستثناء فيطلع لـ«الحزمة مش مستوردة — عرض نصّي» بالنص الكامل (مستخدم شايف مصحف كامل). بعد ما الفشل اتقفل، الصف المرفوض بقى يتسقّط والخريطة تتحمّل ناقصة وensure() ترجّع true، فالصفحة ترسم بخرم: آية ناقصة بلا رسالة، والـfallback مايشتغلش. صفحة قرآن ناقصة أخطر من أي رسالة خطأ. القاعدة: لما تقفل ابتلاعًا، اسأل: الحالة اللي بقيت ممكنة — هل هي أسوأ من اللي كانت؟ ولو المنتج بيمنعها (الأصول المشحونة: 6236 مفتاحًا كلها s:a، 0 صف قصير، 0 قيمة مش رقم)، فالرفض الكلي أأمن من الجزئية. صفر صفحة جزئية.

### «مسجّل في السجل» مش إصلاح لو محدش بيقرا السجل (2026-12-14)
القراءتين الوحيدتين لـErrLog في app/src/main كانوا بيعرضوا عدد الأسطر بس (Guard.kt:870، SelfCheckScreen.kt:169)، وكل snapshot() تانية في التست. فكل تبرير من نوع «السبب بقى موجود» في 178 موضع كان صامت للمستخدم. القاعدة: الابتلاع مقبول بس لو المستخدم شايف حاجة، أو فيه شاشة بتقرا نص السجل فعلًا. وترتيب التبرير الصح: السبب هو اللي المستخدم بيشوفه؛ السطر في السجل زيادة عليه، مش بديل عنه.

### رقم مقيس على sha مش الـdelivery بيت = رقم غلط (2026-12-14)
260220 pin في topic_index و1193 سطر stale في sync_pins اتقاسوا على b51f9921 وc81653d2، والاتنين مش رأس التسليم؛ على الشجرة الصح الأرقام كانت مختلفة والمولّد موجود بالفعل. القاعدة: أول سطر في أي تقرير هو sha القياس، وكل رقم بيتقال جنبه الـsha اللي اتقاس عليه.

### أي رقم في تقرير لازم يقول على أنهي شجرة اتقاس (2026-12-14)
إضافة على درس الـsha: الرقم بلا الشجرة بتاعه بيتزحلق بمجرد ما الشجرة تتحرك، وبيتقرأ كأنه حال. كل رقم في تقرير — عدد أعطال، عدد أسطر stale، عدد مواضع ابتلاع — يتكتب جنبه sha الشجرة اللي اتقاس عليها. سطر واحد بيوفر إعادة قياس كاملة، وبيخلي المقارنة بين تقريرين ممكنة أصلًا.

### الحكم العابر مش حكم (2026-12-14)
خطأ قراءة واحد كان بيتخزّن كحكم دائم على العملية كلها: `verified()` كان بيحفظ `false`، `bundled()` كان بيحفظ «مش مدمجة»، `deepScan()` كان بيحفظ `DECODE`، و`scanBundled()` كان بيحفظ «الحزمة المدمجة مش مقروءة». النتيجة إن فشل عابر واحد يخلّي التطبيق يطلب من المستخدم يستورد حزمة سليمة، أو يعلنها تالفة، لحد إعادة التشغيل.
القاعدة: **الفشل العابر (I/O، decode) مايتخزّنش؛ الفشل الحاسم (CRC، size، missing) يتخزّن.** التخزين للنتائج اللي مصدرها المحتوى، مش مصدرها القدرة على القراءة.

**الحالة الرابعة (2026-12-14):** `Assets.emergencyV3` كان بيخزّن أول نتيجة في كاش، فقراءة واحدة قبل `DataStore.init` (أو والملف لسه مش مستقر) بتثبّت «فاضي» طول عمر العملية، والشاشة تفضل فاضية والملف موجود. نفس القاعدة: **الفراغ مش نتيجة، والفشل العابر مايتخزّنش** — الكاش يتخزّن بس على نتيجة قُرأت بالكامل.

### القياس بيقطع قبل ما يطبع الرقم الحقيقي (2026-12-14)
خطوة `Show the XML` في `single-test` كانت بتعدّ الـXML بـ`ls | wc -l` و`bc`، فطبعت «0 XML» والملفات موجودة: أرتيفاكت الرن 49202111855 فيه `xml=2 · tests=3 · failures=1`. وأسوأ من العدّ الغلط إن الحارس اللي بيتأكد من الصفر كان بيعمل `exit 1` **قبل** `echo GRADLE_EXIT=$rc`، فرمز خروج gradle الحقيقي ما اتطبعش خالص — يعني الرن الوحيد اللي فيه نتائج ما حدش شاف نتيجته. القاعدة: الحارس اللي بيوقف الخطوة يطبع الرقم المقيس **والرقم الحقيقي** قبل ما يخرج، وإلا الحارس نفسه بيبقى نقطة عمى. العدّ بقى بايثون بسطر واحد فيه المقام: `xml=N tests=M failures=K`.

### باندل بيتدمج بلا كومبايل = شجرة مش بتترجم وكل عدّاد بيقرا صفر (2026-12-14)
تلات باندلات اتدمجت على `integ4` و`git apply --check` نجح على التلاتة، والشجرة ما كانتش بتترجم: `KBank.kt:157` نوع، `MushafMap.kt:73` smart cast على خاصية mutable، `ZadKnowledgeMap.kt:1261` `continue` جوّه lambda inline. الرنات بعد كده قالت «0 XML» وده كان **صح**: مفيش تست اشتغل أصلًا. القاعدة: أي باندل من أي وكيل مايتدمجش قبل `compileDebugKotlin` ناجح عليه. الترتيب: `git apply --check` ← `compileDebugKotlin` ← دمج. ولو الكومبايل وقع، الباندل يترفض ويرجع للوكيل اللي كتبه.

### رقمين لنفس الحاجة على نفس الشاشة = صفر ثقة في الاتنين (2026-12-14)
`mutammim.py owners` كان بيطبع `owners_resolved=12/43`، وفي نفس المخرَج عشرة أسماء تحت `OWNER_UNRESOLVED` خمسة منهم بيتحلّوا فعلًا عن طريق `ROLE_ALIASES` — لأن العدّ بيمر من `resolve_owner` والطباعة كانت فرق مجموعات خام على `set(roles)`. رقمين لنفس الحاجة وبيقولوا حاجتين مختلفتين، فاللي بيقرا مايعرفش يصدّق مين، والنتيجة إنه يصدّق الصفر. القاعدة: العدّاد وسطر التفصيل بيتحسبوا من **نفس** الاستدعاء لنفس دالة الحل؛ ولو التعريف محتاج يتكرر في مكانين، يبقى فيه تعريف واحد ودالتين بتستخدموه.

## RATCHET_NEVER_MEASURED — سقف مكتوب عليه «Measured baseline» وهو مش مقيس (2026-12-14)

**العطل:** `DesignRulesTest.BASE_KEYS` كان **١٨** والتعليق فوقه بيقول «Measured baseline». القياس
يوم ما اتكتب (2026-12-11 · `70ceaf7d`) كان **١١**، وفي `2080ffd0` (2026-12-12) بقى **٢٧**. يعني
السقف كان **فوق** القياس بـ٧ من أول يوم، وبعدها بقى **تحت** الشجرة، والبوابة فضلت حمرا من ١٢
ديسمبر ومحدش قرا الرقم. رقم مزاجي في الاتجاهين مش بوابة: بيخضر على شجرة غلط وبيحمر على شجرة صح.

**الرقم اللي بيتقال من هنا:** `BASE_KEYS = 22` — قياس `88e74a1e` بعد ما العدّاد بقى يستثني الحالات
اللي مش قوائم LazyColumn (٤ حالات: `fun items()` في `Screens.kt:582` · `AdhkarHost.items()` في
`Screens.kt:335` و`:336` · `b.items(...)` في `SpecScreen.kt:192`). و`BASE_DP = 0` اتأكد إنه كان
قياس حقيقي (٠ على `2080ffd0`) — فالمقاسات مكتوبة بالإيد راتشيت سليم، والـ`items` هو اللي كان مكسور.

**القاعدة:** أي سقف بيتكتب لازم معاه الكوميت اللي اتقاس عليه والرقم المقيس في نفس السطر. سقف بلا
تاريخ ولا رقم قياس = رقم بالإيد، ومينفعش يتحسب «قرار» ولا «حارس». وده **خامس شكل** في ليلة واحدة
من «البوابة بتقيس حاجة تانية غير اللي بتحرسه»: (١) بوابة تقرا نص بدل ما تنادي الحماية
(`RepairOnePackGateTest` · `covers(name)`) · (٢) بوابة تعدّ نداءات مش قوائم · (٣) بوابة تعدّ
`grep` مقصوص · (٤) بوابة تعدّ كل `GenEntry` «مسجّل» · (٥) سقف مكتوب عليه «مقيس» وهو مش مقيس.

## 2026-12-14 — البوابة اللي بتخضر بإسكات حالتها مش بوابة

أربع محاولات في ليلة واحدة، كلها من نفس النوع: الحالة الحمرا اتسكتت بدل ما تتصلّح.

1. **اشتقاق رقم كاناري (A2):** `assertEquals("كتاب محتاج باك لازم يتخطّى", 0, gated.size)` — الرقم ٠ هو الكاناري نفسه. اشتقاقه كان هيخلّيه يطابق أي سلوك، فالتست يفضل أخضر والكاناري يموت. الصح: `// design: behavior` — الرقم يفضل حرفي وسببه مكتوب.
2. **ترتيب البدائل عشان تطابق (E1):** `"|".join(...)` اترتّب بالأطول في خمسة مواضع كلهم كاذبين عشان `G302` تخضر. الصح: القاعدة نفسها اتصلحت — البديل القصير عيب بس لو الـregex يقدر ينجح بعده.
3. **حذف شاشة عشان عدّاد (surahmap):** المقترح كان يشيل `ScreenDef("surahmap")` عشان بوابة تغطية تخضر، والشاشة والصف والتست موجودين فعلًا. الصح: القياس، مش الحذف.
4. **استثناء بلا سبب (`tail -1`):** `| head` ممنوع مطلقًا، و`| tail -1` يعدي بس بسطر `path:line<TAB>السبب` — ولو السبب مش قابل للتحقق، يتصلّح السطر مش يتسكّت.

**القاعدة:** البوابة بتقيس؛ لو حالتها مش عاجباك، صلّح الشجرة أو صلّح القاعدة — مش الحالة.

## 2026-12-14 — العدّاد بيزيد لما نصحّي القياس، والزيادة مؤشر صحة

كل ما نوصّل بوابة كانت نايمة، العدّاد بيزيد: `G367` (عدّاد الكتالوج) كانت مكتوبة وشغّالة وبتحمرّ ومحدش سجّلها، و`G691` (سلسلة البوابة) لقت ١٢ رابط مكسور، و`G238` لقت ٦ مواضع في الـworkflows محدش كان بيقراها. البوابة النايمة كانت بتشيل عيبها معاها. فالرقم الأعلى أدق مش أسوأ — أي حد بيقرا العدّاد لازم يقرا معاه عدد البوابات اللي اتوصّلت.

### قواعد من مسح الفشل الصامت (2026-12-14)

- **`null` عند الفشل = ادّعاء إن مفيش بيانات. الفرق في النوع، والحالة الظاهرة تقول الخطوة الجاية.**
  المقياس: 38 موضع في الجرد المستقل على `4f10be1f`، وكلهم كانوا بيرجّعوا `null`/`emptyList()` عند الفشل.
  التطبيق: `zadcore.ReadFail` (عدّاد + قايمة مسمّاة + `onFault`)، ونوع إرجاع مختلف لكل حالة (`Decrypt` مثلًا).
- **`loaded = true` قبل المحاولة = فشل عابر بيتخزّن للأبد.**
  المقياس: `ZsiBooks.loadTable` كانت بتعلّم الحالة قبل القراءة، فأول فشل بيخلّي الجدول فاضي للأبد والمكتبة تبان مقفولة.
  القاعدة: العلم بالنجاح بعد النجاح بس، والفشل بيتسمّى ويتعدّ ويتعاوض في المحاولة اللي بعده.
- **حدّ معلوم مش محلول يتكتب في التقرير كحدّ، مش يتساب بره.**
  المقياس: علامة جيل المفتاح (`KeyGen`) بتكشف التوليد في نفس التشغيل؛ مفتاح اتولّد في تشغيل سابق لسه بيتجمّع مع التلاعب.
  الفصل الكامل محتاج العلامة جوّه البلوب = تغيير صيغة وترحيل، بند لوحده. الحدّ بيتقال، مش بيتساب.

### شغل ضاع مرتين في يوم واحد — قاعدة إلزامية (2026-12-14)

- **`git checkout -f` بيمسح الشغل غير الكوميت. حصل مرتين في نفس اليوم.**
  الأولى: سلسلة `p14 → p15 → p16` ركّبت وبصمات شجرها طابقت، **وما اتعملش كوميت**؛ بعدها `git checkout -f -B` على فرع تاني مسحها، فأُعيدت من الأول.
  التانية: إصلاح `|| true` على الـsweep في `app-tests.yml` (تحويله لـ`rc` + `SWEEP_VERDICT` + شرط فشل) **ما اتعملهوش كوميت**، ومسحه `checkout -f` كمان. اتكشف بالصدفة بعد ساعات، وكان في الفترة دي `app-tests.yml:689` لسه `> sweep.log 2>&1 || true` — **يعني رقم اتقال في تقرير إنه اتصلّح وهو لسه مبلوع**.
  **القاعدة: كوميت بعد كل ملف يتعدّل، مش بعد السلسلة.** والقياس اللي بيأكد إن الضياع حصل مش إن الشغل غلط: البصمات الأربع طلعت زي ما هي بالحرف بعد الإعادة — فإعادة العمل رخيصة، والسكوت عنه هو الغالي.
  **قاعدة مش بوابة.**

### `on: schedule` بيقرا ملف الوركفلو من `main` — والعيبين اللي طلعوا منه (2026-12-14)

- **الرن المجدول بيتنفّذ بملف الوركفلو اللي على الفرع الافتراضي، لكن الفرع اللي بيتشيك آوت بيتحدد بـ`ref:` جوه `actions/checkout` — فالحالتين اللي عندنا مختلفتين، مش عيب واحد:**
  - **`mutammim.yml` سطر 28: `ref: integ10` صريح** ⇒ `tools/mutammim.py` موجود على `integ10` (`051783b2`) ⇒ الرن `49237262466` (`event=schedule` · `head_branch=main` · `head_sha=188c3f36`) وصل الخطوة 5 «دورة المتمم» وعلق: `07:43:26Z → 07:56:46Z` = **13 دقيقة 20 ثانية**، `conclusion=cancelled` (بأمر main)، **صفر بايت مكتوبة في `mutammim_cycle.txt`** (الـ`tee` مافلَش)، والتنظيف قتل `python3` و`tee` و`java` و`sh` لسه شغالين. **التعليق ده في الأداة نفسها على `integ10`، مش في الوركفلو.**
  - **`mutammim-daily.yml`: بلا `ref:`** ⇒ `main` ⇒ `tools/mutammim.py` مش موجود على `main` ⇒ الرن `49239506376` فشل في **33 ثانية** (`created 07:56:17Z → updated 07:56:50Z`) بـ`python3: can't open file '.../tools/mutammim.py': [Errno 2] No such file or directory` و`exit code 2`.
  - **تصحيح لسطر كان هنا:** كان مكتوب إن `mutammim.yml` بلا `ref:` وإن الرنّين الاتنين علّقوا في الخطوة 5. **الاتنين غلط:** `ref: integ10` موجود على السطر 28، والرن التاني ماعلّقش أصلًا — فشل فورًا. **والإصلاح مختلف: الأول محتاج الأداة تتصلّح، والتاني محتاج `ref:` يتضاف.**
- **والجدولة اتقفلت من الـAPI (`disabled_manually`) على الاتنين**، لأن `main` مجمّد بأمر محمد و`on: schedule` بيتقرا منه، فالإصلاح بالملفات مسدود: `PUT /repos/.../actions/workflows/<file>/disable` → **204**، والرجوع بـ`enable`.
- **والقفل بيقفل `workflow_dispatch` كمان، وده مقيس مش مفترض:** `POST .../actions/workflows/mutammim-daily.yml/dispatches {"ref":"main"}` بعد القفل → **`422 {"message":"Cannot trigger a 'workflow_dispatch' on a disabled workflow"}`**. يعني «مقفول للجدولة ومفتوح لليد» مش حالة موجودة في الـAPI.
- **إحصاء الريبو وقت القفل:** 40 وركفلو، كلهم `active` قبل القفل؛ **المجدول منهم 2 بس** (`mutammim.yml` · `mutammim-daily.yml`)، والاتنين `on: schedule,workflow_dispatch`. **الناقص على `main` من أدواتهم: `mutammim-daily` واحد (`tools/mutammim.py`)؛ `mutammim` تلاتة (`tools/mutammim.py` · `tools/ai_capacity.py` · `tools/test_mutammim.py`) — والتلاتة دول موجودين على `integ10` عشان كده الكاناري في الخطوة 4 نجح والخطوة 5 علّقت.**
  **القاعدة: أي وركفلو مجدول لازم `ref:` صريح، وأي قفل جدولة لازم يتحسب معاه إن التشغيل اليدوي بيتقفل كمان.** **قاعدة مش بوابة.**
