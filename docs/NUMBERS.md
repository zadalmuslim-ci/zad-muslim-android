# NUMBERS — مولَّد بـ`tools/numbers.py`. ممنوع التعديل بالإيد.

<<<<<<< HEAD
الشجرة: tree-sha256 `e840549ef9374df6e51a365c243c9987a177b0099cd6cf2f98668db48f91f7cb` · ملفات متتبَّعة: 3616 · التاريخ: 2026-12-14 · المولّد: `tools/numbers.py`
=======
الشجرة: tree-sha256 `5e4f6aa2db9fbdd708b834081dccc85209abc62a2cf6b8b4d988b122827d3a76` · ملفات متتبَّعة: 3615 · التاريخ: 2026-12-14 · المولّد: `tools/numbers.py`
>>>>>>> 674ffa26 (regen نهائي بعد السلسلة)

| الرقم | قيمته | العدّاد اللي حسبه | الحالة |
|---|---|---|---|
| الشاشات | UNMEASURED | Registry.all() محتاج Compose runtime — مفيش gradle/SDK هنا. الأمر: gradle :app:testDebugUnitTest --tests '*NumbersProbe*' | UNMEASURED |
| كتب المكتبة | 321 | json.load(oi_books.json)['books'] | MEASURED |
| ملفات oi_lz | 1009 | glob(app/src/main/assets/vol/data/oi_lz/*.lzma) | MEASURED |
<<<<<<< HEAD
| إجمالي ملفات الشجرة | 3618 | git ls-files (ملفات متتبَّعة، ما عدا docs/NUMBERS.md نفسه) | MEASURED |
=======
| إجمالي ملفات الشجرة | 3617 | git ls-files (ملفات متتبَّعة، ما عدا docs/NUMBERS.md نفسه) | MEASURED |
>>>>>>> 674ffa26 (regen نهائي بعد السلسلة)
| Integrity.FILES | UNMEASURED | kotlinc not available | UNMEASURED |
| Integrity.VOL_FILES | UNMEASURED | kotlinc not available | UNMEASURED |
| السمات | UNMEASURED | Themes22.kt مش Kotlin نقي (بيستخدم CryptoStore من Security.kt المحتاج Android) — محتاج runtime | UNMEASURED |
| البوابات المسجّلة | UNMEASURED | import gates.py failed: Traceback (most recent call last):
  File "<string>", line 1, in <module>
  File "<frozen importlib._bootstrap_external> | UNMEASURED |
| البوابات PASS/FAIL/N/A | UNMEASURED | PASS/FAIL/N/A محتاج تشغيل البوابات كلها. الأمر: python3 tools/gates.py . | UNMEASURED |
| عناصر تفاعل شاشة الإعدادات | 109 | SettingsV2.kt:80-121 (29 ZadSetting) · :160 كبير وواضح · :261/263 تنفيذ · ZadIdentity.kt:283-285 (3 اتجاه) · ReadingSection.kt:71/99/139 × (ReadingPrefs.kt:18 3 أنواع · SCALE 5 مقاسات · DisplayModes.kt:35 5 أوضاع) · AdhanSettingsUi.kt:77/124/162/229 × (PrayerTracker.kt:22 5 صلوات · 4 مدد · 7 أصوات · ١ اختبار) | MEASURED |
| تستات (@Test) | 2642 | grep -c '@Test' على 495 ملف | MEASURED |
| تستات معلَّقة (@Ignore) | 0 | grep -c '@Ignore' (صفر مقبول هنا: مفيش معلَّق) | MEASURED |
| حجم الـAPK (بايت) | UNMEASURED | حجم الـAPK محتاج بناء. الأمر: gradle :app:assembleDebug | UNMEASURED |
| تكافؤ الـAPK (%) | UNMEASURED | تكافؤ الـAPK محتاج بناء + قياس. الأمر: gradle :app:assembleDebug + tools/apk_breakdown.py | UNMEASURED |

قاعدة: `UNMEASURED` يعني العدّاد ما اشتغلش — مش صفر ومش نجاح.
