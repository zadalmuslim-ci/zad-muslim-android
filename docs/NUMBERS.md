# NUMBERS — مولَّد بـ`tools/numbers.py`. ممنوع التعديل بالإيد.

الشجرة: tree-sha256 `9513178fd707ee0b6f7a3916fcc0b339a34f2b14e17e5b4843d02cacdf61182e` · ملفات متتبَّعة: 2484 · التاريخ: 2026-12-12 · المولّد: `tools/numbers.py`

| الرقم | قيمته | العدّاد اللي حسبه | الحالة |
|---|---|---|---|
| الشاشات | UNMEASURED | Registry.all() محتاج Compose runtime — مفيش gradle/SDK هنا. الأمر: gradle :app:testDebugUnitTest --tests '*NumbersProbe*' | UNMEASURED |
| كتب المكتبة | 303 | json.load(oi_books.json)['books'] | MEASURED |
| ملفات oi_lz | 625 | glob(app/src/main/assets/vol/data/oi_lz/*.lzma) | MEASURED |
| إجمالي ملفات الشجرة | 2489 | os.walk(root) بلا .git/build/.gradle/__pycache__، وبلا docs/NUMBERS.md نفسه | MEASURED |
| Integrity.FILES | UNMEASURED | kotlinc not available | UNMEASURED |
| Integrity.VOL_FILES | UNMEASURED | kotlinc not available | UNMEASURED |
| السمات | UNMEASURED | Themes22.kt مش Kotlin نقي (بيستخدم CryptoStore من Security.kt المحتاج Android) — محتاج runtime | UNMEASURED |
| البوابات المسجّلة | 128 | import gates.py → len(GATES) | MEASURED |
| البوابات PASS/FAIL/N/A | UNMEASURED | PASS/FAIL/N/A محتاج تشغيل البوابات كلها. الأمر: python3 tools/gates.py . | UNMEASURED |
| عناصر تفاعل شاشة الإعدادات | 110 | SettingsV2.kt:62-101 (30 ZadSetting) · :127 كبير وواضح · :194/198 تنفيذ · ZadIdentity.kt:217-219 (3 اتجاه) · ReadingSection.kt:68/94/133 × (ReadingPrefs.kt:18 3 أنواع · SCALE 5 مقاسات · DisplayModes.kt:35 5 أوضاع) · AdhanSettingsUi.kt:76/121/158/222 × (PrayerTracker.kt:22 5 صلوات · 4 مدد · 7 أصوات · ١ اختبار) | MEASURED |
| تستات (@Test) | 2049 | grep -c '@Test' على 370 ملف | MEASURED |
| تستات معلَّقة (@Ignore) | 0 | grep -c '@Ignore' (صفر مقبول هنا: مفيش معلَّق) | MEASURED |
| حجم الـAPK (بايت) | UNMEASURED | حجم الـAPK محتاج بناء. الأمر: gradle :app:assembleDebug | UNMEASURED |
| تكافؤ الـAPK (%) | UNMEASURED | تكافؤ الـAPK محتاج بناء + قياس. الأمر: gradle :app:assembleDebug + tools/apk_breakdown.py | UNMEASURED |

قاعدة: `UNMEASURED` يعني العدّاد ما اشتغلش — مش صفر ومش نجاح.
