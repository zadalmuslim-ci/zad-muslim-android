# أخطاء النهاردة — قواعد مش بوابات

كل صف هنا إما بوابة مشغّلة (اسمها ورقمها) أو قاعدة مكتوبة. الصفوف اللي مالهاش بوابة مكتوب
عليها **«قاعدة مش بوابة»** — ومش بتتشال من السجل. السبب إنها لو اختفت، العطل بيرجع بلا أثر.

---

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

## (10) an error message naming a fake key sends everyone hunting a mirage -> gate: G363
`build_pack.py` derived the key name in its missing-keys report with `re.sub(r'\d+$','',base)`, so
`arb4001.lzma` became `arb`, `x01801.lzma` became `x` and `ms10901` became `ms`. None of those is a
catalog key, so the owner searched for impossible keys and lost time on a shortage that did not exist.
Rule: any error message naming an identifier must derive it with the same rule the code uses
(`VOL_LZMA`), and should confirm the identifier really exists. G363 fails if any file in `data/oi_lz`
opens on a key absent from `tools/PACK_KEYS.txt` or absent from the catalog; its canary plants the
wrong name (`arb`) and asserts the gate goes red.

## (11) a gate that counts rows instead of books -> gate: G361 (fixed)
G361 reported `books=310 duplicates=0` while `oumd` and `umdat` are the same book on the same
OpenITI file. Two reasons: the rule compared row names only, and the id reader knew one phrasing
(`الملف:`) while the catalog also writes `معرّف OpenITI:` and `المصدر:`. Reading all three finds 10
pairs, not 1. Rule: a uniqueness gate must be defined on the identity the product uses (the source
file), not on the row; and an id reader must cover every phrasing the data actually contains,
measured rather than assumed.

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

