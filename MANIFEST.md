# حزمة الإحساس الفيزيائى (Haptics)

**قبل:** صفر `HapticFeedback` / `performHapticFeedback` / `Vibrator` فى الشجرة كلها.
**بعد:** ٩١ سطح لمس بيعدّى على `ZadHaptic.fire` — ٦٠ زرار نصّى + ٩ زرار ممتلئ + ٢٢ سطح `zadClickable`.

## الملفات
| ملف | حالته |
|---|---|
| `app/src/main/java/.../ZadHaptic.kt` | **جديد**: `HapticKind` + `ZadHaptic` + `ZadTextButton` + `ZadFilledButton` |
| `app/src/main/java/.../ZadButton.kt` | باراميتر `kind` + `ZadHaptic.fire` على الضغط |
| `app/src/main/java/.../ZadDesign.kt` | `zadClickable(enabled, kind, onClick)` + إطلاق الاهتزاز |
| ١٨ ملف شاشات | `TextButton`→`ZadTextButton` · `Button`→`ZadFilledButton` · `.clickable`→`.zadClickable` |
| `app/src/test/java/.../HapticWiringTest.kt` | **جديد**: ٧ فحوص |

## مش متلمس
`build.gradle.kts` · المانيفست (صفر صلاحية جديدة) · `gates.py` · `Themes37.kt` · `ReaderKit.kt` · `ReaderTools.kt` · `DisplayModes.kt` · الأذان.

## غير مقيس
الإحساس نفسه على جهاز حقيقى. القياس المصدرى بس (كل زرار بيعدّى على الـhelper) — محتاج جهاز.
