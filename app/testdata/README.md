# refs/ — مراجع التستات (مجمّدة)

قاعدة: المرجع هنا **يتجمّد**. أي تغيير في المحتوى لازم يظهر كفشل في التست، مش كتعديل في المرجع.
كل ملف معاه سطر provenance: جاي منين، إمتى، وsha256. التستات بتلاقي المجلد ده من `ZAD_REF` أو `-Dzad.ref`
(انظر `TestPaths.refRoot`)، والربط بيتم من الـgradle مش من متغير خارجي.

## الجرد الكامل من الكود (`TestPaths.ref(...)`)

| المرجع | عدد النداءات | مين بيقراه |
|---|---|---|
| `zad_corpus.pack` (+ `.manifest`) | 1 + عبر `CorpusPath.SHIPPED` | كل تستات المحتوى |
| `zad_corpus_2m_v2.pack` | 3 | مقارنة نسخة الـ2m |
| `zadlib.pack` | 1 | مقارنة النسخة القديمة |
| `gap252.manifest` | 5 | تستات الفجوة |
| `zadlib_vol2.manifest` | 1 | المجلد الثاني |
| `m1_file_decisions_20261204.csv` | 1 | `AllContentReachableTest` |
| `app_patched/` (+ `app_patched/data`, `data/bid_index.js`, `data/tafsir_baghawi.js`) | 4 | `AllContentReachableTest` وأخواته |
| `lzma_full_20261204/expected.csv` | 1 | LZMA |
| `cal_ref_20261205.csv` | 1 | `CalendarTest` ×3 |
| `books_ref_20261204/bid_expected.csv` | 1 | `BooksDiffTest` |
| `mock` | 1 | تست مساعد |

## الحالة

مفيش ولا واحد من الملفات دي في الشجرة ولا في أي أرشيف متاح. أدوات الشجرة نفسها بتدوّر عليها في
`/downloads/` (مثال `tools/book_export.py:7`) وده مسار من بيئة قديمة مش موجودة هنا.

| الملف | موجود؟ | مصدره |
|---|---|---|
| `zad_corpus.pack` + `.manifest` | لا | آخر حزمة محتوى مقبولة (وكيل الكوربس) |
| `zad_corpus_2m_v2.pack` | لا | بناء ٢ ميجا المقبول |
| `zadlib.pack` | لا | النسخة القديمة المحفوظة |
| `gap252.manifest` | لا | وكيل الكوربس (مع `gap252_plain.pack`) |
| `zadlib_vol2.manifest` | لا | وكيل الكوربس |
| `m1_file_decisions_20261204.csv` | لا | قرارات M1-4 |
| `app_patched/` | لا | الشجرة المرجعية المصحّحة |
| `lzma_full_20261204/expected.csv` | لا | مخرجات LZMA المقبولة |
| `cal_ref_20261205.csv` | لا | مخرجات التقويم المقبولة |
| `books_ref_20261204/bid_expected.csv` | لا | مرجع الكتب المقبول |

## provenance — الملفات اللي اتحطت فعلًا (٢٠٢٦-١٢-٠٦)

| الملف في refs/ | جاي منين | sha256 | ملاحظة |
|---|---|---|---|
| `zadlib_vol2.manifest` | وكيل الكوربس عبر Main (attachment `zadlib_vol2-36f4d1e7.manifest`) | `69de7ded7a283e456870b55f0c5c04d45ba645c146249f386eba788f968ce4b1` | ١٠٬١٢٢ بايت |
| `gap252.manifest` | وكيل الكوربس عبر Main (attachment `gap252-5f037686.manifest`) | `28f256ed9d5533d3ce70504f89902cf15e45a15f405d171449f7f0879d787c60` | ٢٠٬٨٤٢ بايت · ٢٥٢ مدخل |
| `lzma_full_20261204/expected.csv` | وكيل الكوربس عبر Main (attachment `expected-da4e629b.csv`) | `1332ef2942ec4a6c164682dc0c84831e02047a8edcd1aad23cdb62fde83632f5` | ٤٬٨٩٣ بايت |
| `cal_ref_20261205.csv` | وكيل M5 عبر Main (attachment `cal_ref_20261205-ee8eb32a.csv`) | `544d631222544a5c3ae8f5928599bcbededf2139b4bfde04bd607a1a5f152cac` | **مرجع مُعاد بناؤه ٢٠٢٦-١٢-٠٦، مش الأصل — الأصل مش موجود في أي أرشيف** · ١٠ صفوف + هيدر |
| `books_20261206.pack` | وكيل الكوربس عبر Main (`books_20261206_pack_1611-f82cb0c5.tgz`) | `3efa1ad17d74e04e2e9e6d86995ed33d34a8d8b5925d18a606481085cff94f82` | ٥٬٩١٧٬٨٧٧ بايت · ٤٠ مدخل · ٣٤ قطعة × 1 MiB · v2 غير مشفّر |
| `books_20261206.manifest` | نفس الحزمة، **بس مش زي ما وصل** | `9515e620e2c93af03aae314c39b8fa3d58baffa510d4f38c9830697a1d66363e` | **المانيفست الأصلي المسلَّم كان ناقص سطر `ZPKMANIFEST2-END`؛ القارئ رفضه (`ZpkCorruptException: manifest end`)؛ السطر مضاف بالبصمة اللي القارئ نفسه بيحسبها.** الأصل كما وصل: ٣٬٤٦٢ بايت · `4298a04e37396094232fddd3f17a27356899064d4a0f9c006effa234249e4143` |

## درس (٢٠٢٦-١٢-٠٦)

أي محاكي بنكتبه لازم يتولّد من القارئ الحقيقي، وأي بوابة بتقبل ملف لازم تتشغّل بالقارئ الحقيقي مرة واحدة على الأقل قبل ما نعتبرها مغلقة. المحاكي بيوفّر وقت، مش بيثبت صحة.
