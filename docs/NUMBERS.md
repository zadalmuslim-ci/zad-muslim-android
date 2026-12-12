# NUMBERS — مولَّد بـ`tools/numbers.py`. ممنوع التعديل بالإيد.

الشجرة: tree-sha256 `fa8ce08ffd34958f9c7ee8b14e196e633f0788b18a82a9d00964f049fcc3cc46` · ملفات متتبَّعة: 2682 · التاريخ: 2026-12-12 · المولّد: `tools/numbers.py`

| الرقم | قيمته | العدّاد اللي حسبه | الحالة |
|---|---|---|---|
| الشاشات | UNMEASURED | Registry.all() محتاج Compose runtime — مفيش gradle/SDK هنا. الأمر: gradle :app:testDebugUnitTest --tests '*NumbersProbe*' | UNMEASURED |
| كتب المكتبة | 311 | json.load(oi_books.json)['books'] | MEASURED |
| ملفات oi_lz | 643 | glob(app/src/main/assets/vol/data/oi_lz/*.lzma) | MEASURED |
| إجمالي ملفات الشجرة | 2684 | git ls-files (ملفات متتبَّعة، ما عدا docs/NUMBERS.md نفسه) | MEASURED |
| Integrity.FILES | UNMEASURED | kotlinc not available | UNMEASURED |
| Integrity.VOL_FILES | UNMEASURED | kotlinc not available | UNMEASURED |
| السمات | UNMEASURED | Themes22.kt مش Kotlin نقي (بيستخدم CryptoStore من Security.kt المحتاج Android) — محتاج runtime | UNMEASURED |
| البوابات المسجّلة | UNMEASURED | import gates.py failed: Traceback (most recent call last):
  File "<string>", line 1, in <module>
  File "<frozen importlib._bootstrap_external> | UNMEASURED |
| البوابات PASS/FAIL/N/A | UNMEASURED | PASS/FAIL/N/A محتاج تشغيل البوابات كلها. الأمر: python3 tools/gates.py . | UNMEASURED |
| عناصر تفاعل شاشة الإعدادات | 109 | SettingsV2.kt:77-115 (29 ZadSetting) · :141 كبير وواضح · :214/216 تنفيذ · ZadIdentity.kt:236-238 (3 اتجاه) · ReadingSection.kt:68/96/136 × (ReadingPrefs.kt:18 3 أنواع · SCALE 5 مقاسات · DisplayModes.kt:35 5 أوضاع) · AdhanSettingsUi.kt:77/122/159/226 × (PrayerTracker.kt:22 5 صلوات · 4 مدد · 7 أصوات · ١ اختبار) | MEASURED |
| تستات (@Test) | 2296 | grep -c '@Test' على 422 ملف | MEASURED |
| تستات معلَّقة (@Ignore) | 0 | grep -c '@Ignore' (صفر مقبول هنا: مفيش معلَّق) | MEASURED |
| حجم الـAPK (بايت) | UNMEASURED | حجم الـAPK محتاج بناء. الأمر: gradle :app:assembleDebug | UNMEASURED |
| تكافؤ الـAPK (%) | UNMEASURED | تكافؤ الـAPK محتاج بناء + قياس. الأمر: gradle :app:assembleDebug + tools/apk_breakdown.py | UNMEASURED |

قاعدة: `UNMEASURED` يعني العدّاد ما اشتغلش — مش صفر ومش نجاح.
