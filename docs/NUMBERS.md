# NUMBERS — مولَّد بـ`tools/numbers.py`. ممنوع التعديل بالإيد.

الشجرة: `a40c83ad799ae8ed5e2a72676f212028fa31f21c` · التاريخ: 2026-12-12 · المولّد: `tools/numbers.py`

| الرقم | قيمته | العدّاد اللي حسبه | الحالة |
|---|---|---|---|
| الشاشات | UNMEASURED | Registry.all() محتاج Compose runtime — مفيش gradle/SDK هنا. الأمر: gradle :app:testDebugUnitTest --tests '*NumbersProbe*' | UNMEASURED |
| كتب المكتبة | 303 | json.load(oi_books.json)['books'] | MEASURED |
| ملفات oi_lz | 625 | glob(app/src/main/assets/vol/data/oi_lz/*.lzma) | MEASURED |
| إجمالي ملفات الشجرة | 2526 | os.walk(root) بلا .git/build/.gradle/__pycache__، وبلا docs/NUMBERS.md نفسه | MEASURED |
| Integrity.FILES | UNMEASURED | kotlinc not available | UNMEASURED |
| Integrity.VOL_FILES | UNMEASURED | kotlinc not available | UNMEASURED |
| السمات | UNMEASURED | Themes22.kt مش Kotlin نقي (بيستخدم CryptoStore من Security.kt المحتاج Android) — محتاج runtime | UNMEASURED |
| البوابات المسجّلة | 128 | import gates.py → len(GATES) | MEASURED |
| البوابات PASS/FAIL/N/A | UNMEASURED | PASS/FAIL/N/A محتاج تشغيل البوابات كلها. الأمر: python3 tools/gates.py . | UNMEASURED |
| تستات (@Test) | 2064 | grep -c '@Test' على 373 ملف | MEASURED |
| تستات معلَّقة (@Ignore) | 0 | grep -c '@Ignore' (صفر مقبول هنا: مفيش معلَّق) | MEASURED |
| حجم الـAPK (بايت) | UNMEASURED | حجم الـAPK محتاج بناء. الأمر: gradle :app:assembleDebug | UNMEASURED |
| تكافؤ الـAPK (%) | UNMEASURED | تكافؤ الـAPK محتاج بناء + قياس. الأمر: gradle :app:assembleDebug + tools/apk_breakdown.py | UNMEASURED |

قاعدة: `UNMEASURED` يعني العدّاد ما اشتغلش — مش صفر ومش نجاح.
