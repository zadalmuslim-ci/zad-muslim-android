# BACKLOG — ديون مقيسة

سجل واحد للديون اللي ليها **دليل مقيس** ومالك. كل صف: العيب · الدليل · المالك · الحالة.
مفيش صف بلا مالك ومفيش صف بلا خطوة جاية.

## B-01 · `G78` كانت بترجّع PASS وفي سطرها `غير_مقيس=13`

**العيب:** رقم «غير مقيس» في سطر البوابة مش شرط — ١٣ هدف تنقّل مش مقيس كانوا بيمشّوا أخضر.
**الإصلاح (2026-12-12):** «غير مقيس» بقى **شرط**: كل موضع لازم يكون مسجّل بالاسم في
`tools/REACH_DYNAMIC.tsv` (مولَّد بأمر `python3 tools/reach_map.py . --write-baseline`).
موضع جديد مش في الـbaseline ⇒ **FAIL** · موضع اختفى والـbaseline لسه فيه ⇒ **FAIL**.

**الـ١٣ بالاسم (من تشغيل `reach_map.scan` على `ba1b9da`):**

| # | الموضع | النوع | السبب |
|---|---|---|---|
| 1 | `app/src/main/java/com/zadmuslim/app2/DailyFacts.kt:125` | نداء_محسوب | هدف التنقّل متغيّر وقت التشغيل: .zadClickable { Nav.go(bookId, 1) }) |
| 2 | `app/src/main/java/com/zadmuslim/app2/LegacyRoutes.kt:37` | نداء_محسوب | هدف التنقّل متغيّر وقت التشغيل: ZadTextButton({ Nav.go(destination, 1) }, modifier = Modifier.testTag("route_open_$id")) { |
| 3 | `app/src/main/java/com/zadmuslim/app2/MainActivity.kt:447` | نداء_محسوب | هدف التنقّل متغيّر وقت التشغيل: ZadNavTop(navShape, null, onPick = { Nav.go(it, 1) }, onHome = { open = null; Nav.target = |
| 4 | `app/src/main/java/com/zadmuslim/app2/MainActivity.kt:456` | نداء_محسوب | هدف التنقّل متغيّر وقت التشغيل: ZadNav(navShape, null, defs, onPick = { Nav.go(it, 1) }, onHome = { open = null; Nav.targe |
| 5 | `app/src/main/java/com/zadmuslim/app2/MainActivity.kt:463` | نداء_محسوب | هدف التنقّل متغيّر وقت التشغيل: onPick = { Nav.go(it, 1) }, |
| 6 | `app/src/main/java/com/zadmuslim/app2/MainActivity.kt:473` | نداء_محسوب | هدف التنقّل متغيّر وقت التشغيل: ZadNavTop(navShape, target.id, onPick = { Nav.go(it, 1) }, onHome = { open = null; Nav.tar |
| 7 | `app/src/main/java/com/zadmuslim/app2/MainActivity.kt:495` | نداء_محسوب | هدف التنقّل متغيّر وقت التشغيل: ZadNav(navShape, target.id, defs, onPick = { Nav.go(it, 1) }, onHome = { open = null; Nav. |
| 8 | `app/src/main/java/com/zadmuslim/app2/MainActivity.kt:502` | نداء_محسوب | هدف التنقّل متغيّر وقت التشغيل: onPick = { Nav.go(it, 1) }, |
| 9 | `app/src/main/java/com/zadmuslim/app2/OnThisDay.kt:153` | نداء_محسوب | هدف التنقّل متغيّر وقت التشغيل: .zadClickable { Nav.go(bookId, 1) }) |
| 10 | `app/src/main/java/com/zadmuslim/app2/Screens.kt:259` | نداء_محسوب | هدف التنقّل متغيّر وقت التشغيل: ScreenDef("aboutApp", "عن التطبيق", { AboutApp.versionLine }) { ZadGlassPage { AboutAppScr |
| 11 | `app/src/main/java/com/zadmuslim/app2/Screens.kt:305` | نداء_محسوب | هدف التنقّل متغيّر وقت التشغيل: ScreenDef("guide", "دليل الاستخدام", { need("قسم", Guide.sections(Assets.guide).size) }) { |
| 12 | `app/src/main/java/com/zadmuslim/app2/SpecScreen.kt:189` | نداء_محسوب | هدف التنقّل متغيّر وقت التشغيل: onClick = { r.go?.let { Nav.go(it, r.argc) } }, |
| 13 | `app/src/main/java/com/zadmuslim/app2/Screens.kt:199:0` | هدف_من_بيانات | معرّفات الشاشة بتيجي من أصل `oi` مش في الشجرة |

**الإثبات الهدّام:** زرع `ZzDyn.kt` فيه `Nav.go(id, 1)` ⇒ `FAIL — غير مقيس جديد مش مسجّل=1: نداء_محسوب:…/ZzDyn.kt:4` · حذفه ⇒ `PASS` · حذف سطر من الـbaseline ⇒ `FAIL` بالاسم.
**المالك:** main. **الحالة:** مفتوح — الـ١٣ محتاجين قرار: ١٢ نداء هدفه متغيّر وقت التشغيل (مشروع، محتاج كاناري إنه بيوصل)، و١ هدف أصله `oi` مش في الشجرة (محتاج قرار محتوى).

## B-02 · `code_only` — جرد اتعمل، والنتيجة: **صفر بوابات عمياء** (تصحيح)

**الحقيقة:** في `tools/` **اتنين** `code_only`، ومش زي بعض:

| الموضع | بيعمل إيه | استعماله |
|---|---|---|
| `tools/integration_map.py:62` | يشيل التعليقات **ويستبدل كل نص حرفي بـ`""`** | تحليل الوصول — الاستبدال **مقصود** |
| `tools/gates.py:46` و١٠ وحدات تانية | يشيل التعليقات بس — **النصوص بتفضل** | البوابات |

**التصحيح:** بلاغ سابق قال إن `G6` · `G17` · `G36` · `G44` بيقروا نصوص عبر النسخة اللي بتفرّغها ⇒ **غلط**.
الأربعة بيستخدموا `gates.py:46` اللي بيسيب النصوص. **البلاغ اتسحب، ومفيش بوابة اتغيّرت بسببه.**
**اللي فضل صحيح:** أداة بتقرا نصًا حرفيًا تستورد `strip_comments` — أول حالة كانت `G160` نفسها، واتصلحت قبل التسليم.
**الحالة:** مقفول (تصحيح، مش دين).

## بند: پاتش محدَّث لازم يتشال القديم الأول بـ`git apply -R`

**مقيس 2026-12-12:** `reader_toolbar_dict` الجديد (`bd82c9a3`، ٢٩٬٣٧٠ ب) رفض بـ٩ أخطاء على شجرة فيها القديم (`bd334714`، ٢٥٬٨٥٧ ب) مطبَّق.
**السبب:** القديم مطبَّق، فالجديد بيلاقي محتواه موجود ⇒ تعارض. `git apply -3` **مش بيعرف يشيل القديم**.
**الحل:** `git apply -R <القديم>` ⇒ `git apply <الجديد>` ⇒ صفر أخطاء.
**القاعدة:** كل پاتش محدَّث يتبعه سطر في الطابور: **«اتشال `<sha القديم>` الأول»**.
