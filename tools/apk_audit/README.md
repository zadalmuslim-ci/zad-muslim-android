# فحص الـAPK — حزمة تشغيل مستقلة

حزمة بايثون قياسية بالكامل (بدون `pip install`). بتشتغل على أي جهاز فيه Python 3.8+.

## تشغيل بأمر واحد

```bash
unzip zad_apk_audit.zip -d zad_apk_audit
cd zad_apk_audit
python3 apkcheck.py --apk /path/to/app.apk --expect zad_expect.json \
    --mutants ./mutants --json report.json | tee report.txt
```

المخرجات:
- `report.txt` — كل بند بسطر: رقم · نتيجة · الأرقام · الدليل · شرط الفشل
- `report.json` — نفس الشيء كامل (للأرشفة والمقارنة)
- `mutants/` — ٥ نسخ معدّلة من الـAPK نفسه (تعديل بايت · حذف مدخل · قطع `.lzma` · تعديل `keys.bin` · تبديل بصمة)

**كود الخروج:** 1 لو فيه بند FAIL، صفر لو مفيش. البنود اللي حالتها DEVICE مش بتتحسب ناجحة.

## لو عايز تحقق مستقل من المانيفست

```bash
python3 apkcheck.py --apk app.apk --expect zad_expect.json \
    --aapt2 /path/to/build-tools/aapt2 --json report.json
```

بيضيف بند S06 اللي بيقارن قراءتي للمانيفست بقراءة `aapt2 dump xmltree/badging`.

## الحالات

- `PASS` — اتقاس وطابق.
- `FAIL` — اتقاس وخالف؛ السبب مكتوب في نفس السطر.
- `WARN` — اتقاس وفيه ملاحظة محتاجة قرار.
- `INFO` — رقم للعلم، مفيش حكم.
- `SKIP` — الهدف مش موجود في الـAPK (بيقول إيه الناقص).
- `DEVICE` — محتاج جهاز حقيقي؛ **مش محسوب ناجح**، وإجراءه مكتوب.

## لو مش عايز تشغّل الأداة

الأوامر الخام في `COMMANDS.md`، وكل أمر معاه: إيه اللي بيثبته · إيه اللي يعتبره فشل. ابعت الناتج زي ما هو وأنا أقراه.
