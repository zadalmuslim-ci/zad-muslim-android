# NUMBERS — مولَّد بـ`tools/numbers.py`. ممنوع التعديل بالإيد.

الشجرة: tree-sha256 `d8d2aec6267101eb5f0defbd1d4562561865576d9b65d7481c4881426b3b3db8` · ملفات متتبَّعة: 2506 · التاريخ: 2026-12-12 · المولّد: `tools/numbers.py`

| الرقم | قيمته | العدّاد اللي حسبه | الحالة |
|---|---|---|---|
| الشاشات | UNMEASURED | Registry.all() محتاج Compose runtime — مفيش gradle/SDK هنا. الأمر: gradle :app:testDebugUnitTest --tests '*NumbersProbe*' | UNMEASURED |
| كتب المكتبة | 303 | json.load(oi_books.json)['books'] | MEASURED |
| ملفات oi_lz | 625 | glob(app/src/main/assets/vol/data/oi_lz/*.lzma) | MEASURED |
| إجمالي ملفات الشجرة | 2509 | os.walk(root) بلا .git/build/.gradle/__pycache__، وبلا docs/NUMBERS.md نفسه | MEASURED |
| Integrity.FILES | UNMEASURED | kotlinc not available | UNMEASURED |
| Integrity.VOL_FILES | UNMEASURED | kotlinc not available | UNMEASURED |
| السمات | UNMEASURED | Themes22.kt مش Kotlin نقي (بيستخدم CryptoStore من Security.kt المحتاج Android) — محتاج runtime | UNMEASURED |
| البوابات المسجّلة | 129 | import gates.py → len(GATES) | MEASURED |
| البوابات PASS/FAIL/N/A | UNMEASURED | PASS/FAIL/N/A محتاج تشغيل البوابات كلها. الأمر: python3 tools/gates.py . | UNMEASURED |
| عناصر تفاعل شاشة الإعدادات | 110 | SettingsV2.kt:70-109 (30 ZadSetting) · :135 كبير وواضح · :203/207 تنفيذ · ZadIdentity.kt:226-228 (3 اتجاه) · ReadingSection.kt:68/94/133 × (ReadingPrefs.kt:18 3 أنواع · SCALE 5 مقاسات · DisplayModes.kt:35 5 أوضاع) · AdhanSettingsUi.kt:76/121/158/222 × (PrayerTracker.kt:22 5 صلوات · 4 مدد · 7 أصوات · ١ اختبار) | MEASURED |
| تستات (@Test) | 2077 | grep -c '@Test' على 375 ملف | MEASURED |
| تستات معلَّقة (@Ignore) | 0 | grep -c '@Ignore' (صفر مقبول هنا: مفيش معلَّق) | MEASURED |
| حجم الـAPK (بايت) | UNMEASURED | حجم الـAPK محتاج بناء. الأمر: gradle :app:assembleDebug | UNMEASURED |
| تكافؤ الـAPK (%) | UNMEASURED | تكافؤ الـAPK محتاج بناء + قياس. الأمر: gradle :app:assembleDebug + tools/apk_breakdown.py | UNMEASURED |

قاعدة: `UNMEASURED` يعني العدّاد ما اشتغلش — مش صفر ومش نجاح.
