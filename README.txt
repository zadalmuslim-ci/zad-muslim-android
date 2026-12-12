ZAD_PACKS_TRUTH — تشخيص جدول الباكات + بوابة مصلَّحة + جدول نظيف
================================================================

الخلاصة: **الباكات سليمة. الجدول هو الغلط.** الاتنين اللي شفتهم (حجم مختلف + بصمة مختلفة) سببهما
إن الباكات في شجرة البناء **مختومة v3** والجدول مسجّل **v2 (plaintext)**.

١) إثبات مقيس (شغّلته هنا الآن):
   tools/zpk_encrypt.py --in backup/v2packs/oi_new6.pack.v2 --out /tmp/oi_sealed.pack --id oi_new6 --keys /tmp/keys.bin --verify
   ⇒  oi_new6: v2 2628773 B -> v3 2628829 B (+56 B, 2 chunks, 6 files)
   الرقم 2,628,829 هو **بالظبط** اللي في شجرتك. يعني +56 بايت = غلاف التشفير، مش تلف.
   fatawa: 9,077,174 → 9,078,238 (+1,064) وهو بالظبط اللي عندك.
   والبصمة مختلفة كمان لأن الـDEK عشوائي: ختمت نفس الملف مرتين ⇒ بصمتين. **مستحيل جدول ثابت يطابق باك مختوم.**

٢) فتحت كل باك فعليًا (tools/pack_verify.py، فهرس ZPK مش تخمين):
   zad_corpus.pack   291,924,634  v2  1,724 ملف  أول data/bid/bid01.js   آخر data/wikt120.js   + data/search/manifest.js (500 B)
   oi_new6.pack        2,628,773  v2      6 ملفات  data/oi_lz/*.lzma (admuf … umm)
   fatawa_plain.pack   9,077,174  v2     97 ملفًا  bz 24 · bzd 29 · bzj 8 · bzn 36 (77.8 MB غير مضغوطة)
   كلهم بيفتحوا وبصماتهم مطابقة للجدول الجديد. مفيش باك تالف.

٣) fatawa_plain: 629,372 (الجدول) ← 9,077,174 (الملف). مش مصدر غريب: هو **إعادة بناء مجلدات الفتاوى الأربعة**
   (bz/bzd/bzj/bzn = مجموع فتاوى ابن باز · فتاوى الدروس · فتاوى الجامع الكبير · نور على الدرب) — نفس الأربعة
   المذكورة في Packs.kt. سطر 629,372 منسوخ حرفيًا من جلسة 2026-12-05 ولسه موجود في جلسة 2026-12-10
   بنفس البصمة be7de523… ⇒ **اتنقل وماتقاسش تاني**، وده سبب «الفرق ١٤ ضعف».

٤) الباكات الغايبة: gap252 · zadlib_apk · zadlib_vol2 **متقاعدة بالكود**:
   Integrity.CORPUS_PACKS = fatawa_plain.pack, oi_new6.pack · Packs.kt:11 «legacy packs retired» ·
   Guard.kt بيربط oi_new6 وfatawa_plain بس. المانيفستات بتاعتهم لسه بتشحن كأصول صغيرة ومثبتة.
   **بس فيه محتوى ناقص فعلًا**: zadlib_vol2 كان فيه data/asd/asd01..07.js (٧ ملفات = أسد الغابة)،
   وهي مش في أي باك مشحون ولا في assets/vol/ ⇒ شاشة «أسد الغابة» عندها الفهرس (489,017 بايت، ٧ أجزاء) ومفيش متن.
   (تغطية المسارات: gap252 25/252 · zadlib_apk 54/212 · zadlib_vol2 73/80 — الناقص هو الـ٧ asd.
    وكل data/had_*.js الـ١١ وdata/bid/bid01..20.js موجودين في الكوربس.)

٥) اللي في الحزمة:
   tools/pack_verify.py   — يفتح أي باك ويطبع (حجم · sha256 · إصدار · عدد ملفات · أول/آخر مفتاح) + جدول نظيف.
   tools/PACK_SHA256.txt  — ٣ سطور بتاريخ واحد، مقيسة من الملفات، مفيش سطر لباك غير مشحون.
   tools/gate_pack_hash.py— مصلَّحة: المجموعة المتوقعة من Integrity.CORPUS_PACKS (مفيش «expected 5»)،
                            سطر قديم = FAIL، باك مش بيفتح = FAIL، باك v3 = SEALED ويقارن الحجم فقط.
   tools/stage_packs.py   — بقى بيكتب PACK_SHA256.txt آليًا في نفس خطوة الختم (seal) والرجوع (revert).
   tools/zpk_v2.py        — قارئ ZPK المستقل اللي pack_verify.py بيستخدمه.
   LIMITS.md              — بند (١٢) جديد: المشحون/المختوم/المتقاعد/الناقص بالأرقام.

التحقق هنا: gate_pack_hash.py . ⇒ PACKS: 3 expected checked, 0 bad · sync_pins ⇒ pins in step · gates.py ⇒ PASS=38.

## تشغيل بوابات القياس
كل بوابة ليها `--selftest` بيزرع العيب اللي بتحرس منه: **`python3 tools/<gate>.py --selftest`** —
ولو الأداة بتاخد مسار الشجرة، الجذر الافتراضي `.` لما أول وسيط يبدأ بـ`-`:
`python3 tools/matrix_script_gate.py --selftest` يعمل زي `python3 tools/matrix_script_gate.py . --selftest`.
**أي عدّاد بيقرا كود Kotlin يقراه بـ`tools/ktsrc.py`** (بلا تعليقات)، وبوابة `tools/gate_ktsrc_use.py` بتفرض ده.
