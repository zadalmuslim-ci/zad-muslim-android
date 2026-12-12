# PATCH_QUEUE — سجل الپاتشات

قاعدة: أي پاتش يوصل يتسجّل هنا **قبل** التطبيق. لو پاتش جديد بيلمس ملف موجود في صف «منتظر» ⇒
**متطبّقوش**، ويتبلّغ بالتقاطع. مالك واحد لكل ملف. كل صف: الاسم · البصمة · الملفات · الحالة · مين سلّمه.

آخر تحديث: 2026-12-13 · الأساس: `660ef8fa` (فوق `453c6e35` بعد مسح الاسم والعنوان من التاريخ).

## مطبَّق

| # | الپاتش | البصمة (sha256) | الملفات | الحالة | من |
|---|---|---|---|---|---|
| 1 | `zad_ui_spell_patch-681887db.diff` | `2c3a3da4…b978` | ١٧ ملف UI + `tools/gates.py` + `tools/ui_spell_forbidden.tsv` | مطبَّق على الأساس القديم | وكيل الإملاء |
| 2 | توحيد `@Config(sdk)` + شظايا التستات | — (شغل هنا) | ١٩ كلاس تست · `.github/workflows/verify.yml` · `tools/app_test_shards.py` | مطبَّق — `0e1049d6` | هنا |
| 3 | عدّاد البوابات EXC/BROKEN | — | `tools/gates.py` | مطبَّق — `660ef8fa` | هنا |
| 4 | مسح الاسم/العنوان من المعاينة | — | `tools/preview/V2Preview.kt` | مطبَّق — `6227df61` (وتاريخ الريبو أُعيد كتابته) | هنا |
| 5 | `01-isnad-timeout-guard-3ff216d2.patch` | `b99520e2…a0ce` | `core/src/main/kotlin/zadcore/Isnad.kt` | مطبَّق محليًا — `714c553e` | وكيل الإسناد |
| 6 | `02-isnad-bounds-test-6db40d0c.patch` | `0b17f64b…d565` | `core/src/test/kotlin/zadcore/IsnadBoundsTest.kt` (جديد) | مطبَّق محليًا — `74f531ab` | وكيل الإسناد |
| 7 | `03-rijal-key-07cf0c25.patch` | `6cd91f54…2a60` | `app/src/main/java/com/zadmuslim/app2/Rijal.kt` | مطبَّق محليًا — `20da7be6` | وكيل الإسناد |
| 8 | `zad_ui_spell_wave2_gate-a7318b3b.diff` | `640cfcf2…580d` | `gate_ui_spell.py` · `gates.py` · `ui_spell_allow.tsv` · `ui_spell_forbidden.tsv` (بلا `LegacyRoutes.kt`) | مطبَّق محليًا — `e64c2c31` | وكيل الإملاء |
| 9 | G148 (الحل أ) | — | `tools/gate_tests_filters.py` | مطبَّق محليًا — `57cf1f07` | هنا |

## منتظر / موقوف

| # | الپاتش | البصمة | الملفات | الحالة | السبب |
|---|---|---|---|---|---|
| 10 | `0001-fix-OiLib-load-…-735e22ec.patch` | `26d6b8f7…1c68` | `OiLib.kt` | **موقوف** | `git apply --check` فشل: `patch failed: OiLib.kt:458` — مكتوب على `eb811195`؛ محتاج إعادة أساس على `660ef8fa` |
| 11 | `oi_empty_title_sections-107209e9.patch` | `eff93f24…b3eb` | `DisplayText.kt` · `OiLib.kt` · `OiLibTitleSectionsTest` | منتظر | بيلمس `OiLib.kt` بعد پاتش الـIO (تعارض محتمل بأمر الأب) |
| 12 | `repair-honesty-ab0a9d34.patch` | `04aec6db…e8a6` | `Guard.kt` · `MainActivity.kt` · `RepairPass.kt` · `Revive.kt` · `SelfHeal.kt` · `RepairHonestyTest.kt` (جديد) | منتظر | بعد استرجاع المحتوى بأمر الأب |
| 13 | `zad_map-50e502dd.patch` | `bed77fcf…a60e` | ٢٦ ملف (Kotlin + بيانات + ٤ JUnit) | منتظر | دوره بعد كوميت التستات |
| 14 | `wave3-03-07-presentation-e7eb0326.patch` | `294df29b…09a3` | ١٨ ملف | منتظر | بعد الموجة التانية |
| 15 | `wave3-01-02-counts-and-reader-f49af38a.patch` | `4b447d7d…da8a` | ٧ ملفات — **منها `MainActivity.kt`** | **موقوف** | تعارض مع ملف محجوز لوكيل المصلح الذاتي |
| 16 | `wave4-02-wird-engine-9d36bcae.patch` | `195dc3dc…499` | `WirdEngine.kt` · `WirdEngineTest.kt` (جديدان) | جاهز (٥٨ تست JUnit عدّت محليًا) | مع الموجة الثالثة أو بعدها |
| 17 | حزمة القياس/التراخيص (٩ ملفات) | — | perf + benchmark + `LIB_LICENSES.tsv` + `gate_lib_licenses.py` | منتظر | بعد الإسناد و`repair-honesty` |

## محجوز لوكيل المصلح الذاتي

`RepairPass.kt` · `Revive.kt` · `SelfHeal.kt` · `Guard.kt` · `MainActivity.kt` · `RepairHonestyTest.kt` (جديد).
حجزه انتهى بعد ما پاتش `repair-honesty` وصل (`04aec6db`)، وبيسري من جديد على أي پاتش تاني بيلمسهم.

## ملفات ساخنة — كل تعديل يتعمل rebase على آخر رأس قبل الدفع

`tools/gates.py` (عدّادات + G173 + G176 + G177 + G148) · `.github/workflows/verify.yml` (شظايا).
