# خط محتوى زاد المسلم — بناء كتب OpenITI الناقصة

الخط ده هو اللي بيولّد ملفات المحتوى بصيغة التطبيق من نصوص مشروع OpenITI.
قبله مكانش في الشجرة أي سكربت بيحوّل مصدر OpenITI إلى `vol/data/oi_lz/*.lzma` — الكتب المشحونة
اتعملت بأدوات مؤقتة ضاعت.

## المتطلبات

- `python3` (3.8+) + `lzma` من المكتبة القياسية (liblzma) — **صفر pip**.
- `curl` للتنزيل.
- مساحة: المصادر الخام ~٩٠٠ ميجا · المخرج المضغوط ~١٠٠ ميجا.

## المتغيرات

| المتغير | معناه | الافتراضي |
|---|---|---|
| `ZAD_TREE` | جذر المستودع (فيه `app/src/main/assets`) | `/tmp/zad` |
| `ZAD_WORK` | مجلد العمل: `src/` · `build/` · `manifest.tsv` · `build.tsv` | `/tmp/w` |

## الملفات

| ملف | إيه هو |
|---|---|
| `content_build.py` | الأمر الواحد: `fetch` · `build` · `gate` · `integrate` |
| `oiconv.py` | **المنظّف + المحوّل**: `convert(text) -> [[عنوان, متن], ...]` — إزالة `#META#` · وسوم HTML · `msNNN` · `PageV..P..` · `$BIO_MAN$` · `ENDNOTES` · أسطر الزخرفة `~~~`، وتقسيم الأقسام |
| `manifest.tsv` | قائمة الكتب: `key · name · oid (repo_id) · status · chars · local_path · url` |

## الأوامر بالحرف

```bash
export ZAD_TREE=/path/to/zad-muslim-android
export ZAD_WORK=/path/to/work

# ١) تنزيل المصادر (١٣٧ ملف من OpenITI/RELEASE master)
python3 content_build.py fetch --workers 8

# ٢) بناء كتاب واحد: حط سطر واحد في manifest.tsv وشغّل
python3 content_build.py build --workers 1

# ٣) بناء الدفعة كلها (يستأنف: بيتخطى الموجود في build/oi_lz)
python3 content_build.py build --workers 4

# ٤) البوابة
python3 content_build.py gate

# ٥) الدمج في الشجرة (نسخ + تحديث oi_index.js)
python3 content_build.py integrate
```

بعد `integrate` لازم في المستودع:

```bash
python3 tools/gen_tree_manifest.py --tree . --out tools/TREE_MANIFEST.txt   # G58
python3 tools/gates.py .                                                    # كل البوابات
python3 tools/build_pack.py --keys keys.txt --src app/src/main/assets/vol/data/oi_lz \
        --out zad_corpus.pack --under data/oi_lz/
```

## الإدخال والإخراج

- **الإدخال:** نص mARkdown من `https://raw.githubusercontent.com/OpenITI/RELEASE/master/<local_path>` (العمود `url` في `manifest.tsv`).
- **المخرج:** `<ZAD_WORK>/build/oi_lz/<key>01.lzma` — `lzma.FORMAT_ALONE`، محتواه:

```
/*<الاسم> — النص من مستودع OpenITI RELEASE (master): <repo_id> — المتن ملك عام، وراجع الرخصة قبل الشحن*/
window.DB=window.DB||{};DB.oi=DB.oi||{};DB.oi["<key>1"]=[[<عنوان>,<متن>],...];
```

- **الفهرس** (في `integrate`): `DB.oiIdx["<key>"]=[{"id":1,"secs":[<العناوين>]}]` جوه `app/src/main/assets/oi_index.js`.

## قواعد التحويل (مستخرجة من الملفات المشحونة ومتحقَّق منها)

- كتاب فيه عناوين `# | نص` ⇒ العناوين أقسام، و`# نص` فقرة متن، و`~~` تكملة للسطر/الفقرة، والفقرة بتوصل بـ`\n`.
- كتاب **بلا** `# |` ⇒ كل فقرة صف مستقل: العنوان = أول سطر ملتف من المصدر، والمتن = باقي الفقرة.
  (دي نفس سياسة `ojx01` و`ole01` المشحونين.)
- صفر حذف: أي نص قبل أول عنوان بيفضل في صف.

## البوابة (`gate`) — شروط القبول

1. الترويسة وصيغة `DB.oi["<key>1"]` سليمة، وعدد الصفوف > ٠.
2. **صفر كتلة عرض بلا نص** (صف عنوانه ومتنه فاضيين).
3. **صفر تسريب ماركر** (`msNNN` · `PageV..P..` · `$BIO_MAN$` · `#META#`).
4. **الرخصة فيها معرّف OpenITI** في `oi_books.json` (الرخصة أولًا: كتاب بلا معرّف مايتشحنش).
5. **تكافؤ الحروف** بين المصدر (بعد إسقاط `#META#`) والمخرج داخل **±٠٫٥٪**.

## الأرقام المقيسة (١٢ ديسمبر ٢٠٢٦، صندوق بأنوية ١)

- التنزيل: **١٣٧/١٣٧** نجح · ٨٩٢ ميجا · صفر فشل.
- البناء: **١٢٧ كتابًا في ~١٢ دقيقة** على نواة واحدة (٩١٫٣ ميجا مضغوطة).
- ⇒ التقدير: **١٣٧ كتابًا ≈ ١٣ دقيقة على نواة واحدة · ≈ ٤–٥ دقائق على ٤ أنوية** (تقدير خطّي؛
  lzma هو العنق، ومفيش توازٍ حقيقي على نواة واحدة).
- البوابة: **١٢٦ PASS · ١ FAIL** (`x093` = سطر زخرفة `~~~~` — اتصلّح بعد كده) · صفر كتلة فاضية.
- أسوأ تكافؤ حروف: **-٠٫٠٤٣٪**.

## العشرة الباقية (لسه مش مبنية)

`dimashq` · `lisan` · `miraat` · `oml` · `umdat` · `x027` · `x028` · `x029` · `x054` · `x095`

## تحذير لازم يتقال

`htmlclean ← merge ← idxgen` (الاسم اللي كان في `QUEUE.tsv`) **مكانش موجود**؛ الملف ده أول تنفيذ ليه.
والمحتوى المشحون الحالي **مش قابل لإعادة البناء من المعرّفات المعلنة**: من ١٣٠ كتابًا مشحونًا بمعرّف
OpenITI، **٢ فقط** نسبة حروفهم للمصدر المعلن داخل ±٥٪ (والباقي +٨٪ إلى +٢٠٠٪). يعني ملفات الشجرة
هي النسخة الوحيدة من النص، ولازم تتأرشف كما هي.

## باك المحتوى (`zad_corpus.pack`) — الأمر الوحيد المعتمد (قرار نهائي، 2026-12-20)

قبل النهاردة كان في بنّاءين بيطلّعوا باكين مختلفين لنفس المحتوى: `rebuild_content.py` (المرحلة ٦)
بيبني بـ`pack_update.py` انطلاقًا من الباك المنشور القديم، و`build_pack.py` بيبني من الشجرة.
القياس: المحتوى **متطابق** في الاتنين (٦٤٥ مدخل، ونفس sha256 لكل مدخل، ونفس `content_fingerprint`)،
والبايتات مختلفة بـ٢١ بايت في الحاوية فقط. الاعتماد على باك قديم مش إعادة بناء — فالمعتمد بقى
**`build_pack.py` من الشجرة**، وهو الوحيد اللي بيقرا الشجرة النهائية ومش محتاج أي باك سابق.

```bash
# 1) قايمة المفاتيح من الشجرة (مش مكتوبة بالإيد — القايمة اليدوية بتتأخر عن الشجرة)
python3 tools/build_pack.py --keys-from-tree /tmp/KEYS_corpus.txt \
        --src app/src/main/assets/vol/data/oi_lz

# 2) الباك — الأمر الوحيد. --src جذر الـassets و--under مجلد الكتب،
#    عشان مداخل الباك تبقى vol/data/oi_lz/<file> زي ما التطبيق بيقرا.
python3 tools/build_pack.py --keys /tmp/KEYS_corpus.txt \
        --src app/src/main/assets --under vol/data/oi_lz/ \
        --out /tmp/zad_corpus.pack --repro \
        --expect-entries 896 --expect-bytes 248910141 \
        --expect-sha256 b71eec5e765dd3417831aea2fa998981243b586cb26ab0b92339ed91ccfe29c5
```

**بصمة القياس (2026-12-20 على `content/fix-empty` بعد موجة الإصلاح والتوسعة):** 896 مدخل · 248,910,141 بايت ·
sha256 `b71eec5e...29c5` (الباك القديم قبل الموجة كان ٦٤٥ مدخل · 114,743,879 بايت · `20642dee...a12e`) · liblzma 5.2.5 · chunk 2097152 · preset 6.
**الحتمية مقيسة:** نفس الأمر مرتين متتاليتين ⇒ بايت-بايت متطابقين (`cmp` متطابق).

**تحذير مقيس:** `--src app/src/main/assets/vol/data/oi_lz` بدون `--under` بيطلّع المداخل بأسماء
مجردة (`admuf01.lzma`) بدل `vol/data/oi_lz/admuf01.lzma` — باك بيتبني "بنجاح" ومش بيتقري في التطبيق.
ولو الأمر طلع بايت مختلف عن المثبَّت، الشجرة اتغيّرت — متغيّرش البصمة قبل ما تعرف السبب.
