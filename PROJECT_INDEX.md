# زاد المسلم — دليل الشجرة

آخر تحديث: ١٢ ديسمبر ٢٠٢٦. **النسخة الرسمية هي `origin/main` فقط.** أي شجرة تانية تفرّع = عيب.

## ابدأ من هنا

```bash
export JAVA_HOME=/downloads/toolchain/jdk-17.0.13+11
export ANDROID_HOME=/downloads/toolchain/android-sdk
export PATH=$JAVA_HOME/bin:/downloads/toolchain/gradle-8.7/bin:$PATH
export ZAD_CORPUS=/downloads/zad_corpus.pack
./gradlew :app:compileDebugKotlin --offline --no-daemon      # ~95 ثانية
python3 tools/gates.py .                                      # كل البوابات، ~27 ثانية
```

## خريطة المجلدات

| المسار | فيه إيه |
|---|---|
| `app/src/main/java/com/zadmuslim/app2/` | كل شاشات ووحدات التطبيق (Kotlin) |
| `app/src/main/assets/` | الأصول: المصحف، التفاسير، الأذكار، الفهرس الموضوعي، المساجد |
| `app/src/main/assets/data/oi_lz/` | ١٠٤ ملف كتب OpenITI — **منسوخة داخل الباك كمان** |
| `app/src/main/assets/vol/data/` | التفاسير والكتب المساندة — **منسوخة داخل الباك كمان** |
| `app/src/test/` | تستات JVM |
| `app/src/androidTest/` | تستات الجهاز |
| `tools/gates.py` | كل بوابات منع الرجوع — **مصدر الحقيقة للجودة** |
| `tools/SCREEN_SPECS.tsv` | صف لكل شاشة: مصدر بياناتها ومواصفتها (مولَّد بـ`spec_scan.py`) |
| `tools/TREE_MANIFEST.txt` | بصمة كل ملف (مولَّد بـ`gen_tree_manifest.py`) |
| `tools/BehaviorCoverageTest` → `app/src/test/...` | خريطة الشاشة → تست السلوك |
| `tools/gen_screens_snap.py` | مولّد `screens_snap.json` (يحتاج الباك، بطيء — مكانه CI) |
| `tools/pack_update.py` | تحديث الباك: `--entry PATH=FILE` · `--no-seal` · `--apply` |
| `tools/zpk_unpack.py` | فك الباك: `zpk_unpack.py <pack> <outdir>` (~٢٫٤ ثانية) |
| `tools/spell_audit.py` | `freq` ثم `pin` — التدقيق الإملائي |
| `tools/tafsir_char_gate.py` | بوابة مطابقة الاقتباس القرآني في التفاسير |

## القواعد الستة — كل واحدة اتولدت من عطل حقيقي

1. **قبل أي باتش:** `git diff --binary origin/main...HEAD` ثم `git apply --check` على worktree نضيف من `origin/main`. الباتش العادي بيقص الأصول الباينري.
2. **بعد أي rebase:** `rg '^<<<<<<<'` — علامات تعارض اتسربت في باتش وكسرت ترجمة التستات.
3. **أي باتش فيه ملف تحت `src/test`:** `compileDebugUnitTestKotlin` مش `compileDebugKotlin` بس. التاني مش بيلمس التستات.
4. **الباتش على أساس قديم بيفشل كله، لكن الملفات الجديدة جواه سليمة دايماً** — تُستخرج بـ`git apply --include` وتتوصّل بيدي.
5. **بعد كل باتش:** `gen_tree_manifest.py --tree . --out tools/TREE_MANIFEST.txt` وإلا G58 بتحمر.
6. **`src/app` سيملينك لـ`app`** — أي glob على `.kt` بيرجّع كل ملف مرتين. لازم ديدوبليكيت بالـrealpath.

## قاعدة المحتوى الحاكمة

**التطبيق بيقرا المحتوى من الباك الأول، والـ`assets` بديل.** كل ملف محتوى موجود في الاتنين، فلو اتصلّح في مكان واحد بس، التصحيح مش هيوصل للمستخدم. **أي تصحيح محتوى لازم يمشي على المسارين**، وأي قياس يتاخد من **فك الباك** مش من `assets/`.

## ممنوعات

- **ممنوع تعديل نص قرآني أو تفسيري بيد برمجية.** التصحيح بنقل حرفي من مصحف مشحون، وبجدول قبل/بعد.
- **ممنوع رفع `BASE_UNCOVERED`** عشان بوابة تعدّي. السقف ما يترفعش؛ التست هو اللي يتكتب.
- **ممنوع «مش مقيس» يتحسب PASS.** البوابة اللي مش قادرة تقيس ترجّع N/A صريحة.
- **ممنوع شرط بيرمي صفوف بصمت.** أي فلتر بيرمي صف لازم يسجّله «مش مقيس» — الصمت بيعدّي.
- **صفر صلاحية إنترنت · صفر إعلانات · صفر حساب.**

## الحالة المقيسة

- البوابات: **٩٤ ناجحة · ٧ فاشلة · ٢ غير مقيس**.
- نسخة التسليم `ship`: **٩٣١١٨٠٤٦ بايت = ٨٨٫٨ ميجا** (السقف ١٠٠ · خط الإنذار ٩٥).
- الشاشات المسجّلة: **٩٠**.
- الفاشل الحالي: G46 · G79 · G81 · G84 · G100 · G107 · G111.
