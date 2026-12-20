# البوابات — السجل

كل بوابة هنا ليها **عطل مزروع** (كاناري) بيثبت إنها بتمسك، مش بس إنها بتطبع PASS.
بوابة من غير كاناري = بوابة مش متحققة.

## الجديدة (2026-12-13)

### G187 — `tools/gate_optin_experimental.py`
نداء لـAPI تجريبي في Compose من غير `@OptIn` = **FAIL قبل الكومبايل**.
- المقاس على `81a5ea54`: `(True, 'صفر نداء تجريبي بلا @OptIn (ملفات مقيسة=301 · APIs مراقبة=5)')`.
- التغطية **بالكتلة**: `@OptIn` ← أول `{` بعده ← القوس المقابل. سطر `@OptIn` فوق النداء بسطرين **مش** تغطية.
- الكاناري: `ZAD_SELFTEST_ONLY=G187` ⇒ اتمسك ١/١.
- **الحدّ:** بتعرف ٥ APIs (`invisibleToUser` · `isTraversalGroup` · `FlowRow` · `FlowColumn` · `combinedClickable`) و**مش بتحل symbols** زي الكومبايلر. فـAPI تجريبي جديد مش في القايمة مش هتسمكه.
- **G187 تكمّل `compileCiTestKotlin`، مش بديل عنها** — بس بتوفّر ٤ دقايق رن: البوابة بتلقط في ثانية على أي ماكينة من غير Gradle ولا Android SDK، والكومبايل بيفشل بعد ٤ دقايق.
- السبب المباشر: `DailyHadithCard.kt:95` نادى `semantics { invisibleToUser() }` بلا `@OptIn` ⇒ `:app:compileCiTestKotlin` فشل (smoke run 509fa30e). الإصلاح في `81a5ea54`.

### G189 — `tools/gate_no_deletion.py`
حذف ملف محتوى (`.pack` · `assets/` · `oi_*.json` · `data/**` · `LICENSES.txt` · `content_manifest.txt`) من غير سطر في `tools/REMOVED.tsv` أو `REMOVED_PATHS.tsv` = **FAIL بالاسم**.
- بيقارن `HEAD^..HEAD`، فمحتاج `fetch-depth: 2` (متوصل في `ci.yml`/`gates-files`).
- متحقّق بكاناري على مستودع مؤقت: حذف `x.pack` ⇒ `FAIL حذف محتوى بلا سطر`؛ وبعد إضافة السطر ⇒ `PASS`.
- بيحوّل «ممنوع الحذف» من وعد إلى قاعدة مفروضة.
