# حالة الهجوم الأحمر — ١١ ديسمبر ٢٠٢٦

الشجرة المقيسة: `4f6ee82` (+ `.github/workflows`).

## الأرقام النهائية
- بوابات عدم الرجوع: ٢٨ · PASS ٢٧ · FAIL ١ (`R27`) · كاناري ٢٧/٢٨ متحقَّق.
- `tools/gates.py`: ٩٨ بوابة · ٩٨ كاناري.
- قواعد هجومية: ١١ (`tools/attack_rules.py`) · ١١/١١ كاناري أمسكت.
- بوابات الميزات: ٥ (`tools/feature_gates.py`) — ٤ FAIL لأن الميزات مش في الشجرة دي.
- تكرار: ٥ جولات على الشجرة، صفر اختلاف.

## عيوب مؤكَّدة باقية
1. `R27` — ١٤ ملف `.kt` بره نطاق أي بوابة: `content` (ByteSource · Content · Manifest · PackErrors · PackSource) · `cryptolab` (Main) · `zpk` (Attack · Bench · BigList · Dbg · EntryCap · K1Check · Verify · ZpkReader).
2. `ContentScreen.kt:245` — `if (scanCount > 0)` و`scanCount = 0` (سطر ١٦٥): فرع ميت. مستثنى بالاسم في `A11` لحد ما يتصلح.
3. ١٤ تست بلا تأكيد (قايمة في التقرير) — دين تغطية، محتاج تشغيل على جهاز.

## مش عيوب (اتأكد)
- `facts.json` — البصمة مطابقة (`assets/facts.json` · ٣٠٬٤٦١ بايت). `tools/facts.json` ملف تانٍ بنفس الاسم؛ `A3` محتاجة تقارن بالمسار الكامل.
- `A8` (`Packs.kt` · `MushafPack.kt`) — كل قناة بتتقفل أو بتتسلّم لـ`use`.
- `A6` — ٧ من ٢١ تأكيدهم مش `assert` (سليمين).
- `G43` · `G63` · `G100` · `G101` — الأربعة سليمة، كل واحدة FAIL على مدخل كله تالف (مشغَّلة فعليًا).

## ملفات التسليم
`regression_gates.py` · `attack_rules.py` · `feature_gates.py` · `patchR5..R8` · `REGRESSION_GATES.md`
