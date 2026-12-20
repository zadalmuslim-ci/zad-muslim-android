# المتمم — آلية إنجاز مقيسة (مش وثيقة)

## بيشتغل إزاي
- `.github/workflows/mutammim.yml`: كل 15 دقيقة + عند كل دفع + يدوي. بيشغّل كاناري 61 حالة، بعدين دورة، بعدين بوابة منع الرجوع، بعدين الخواص الـ48، بعدين الإنذارات، وبعدين `can-push` (بيقفل الدفع لو شرط فشل).
- `.github/workflows/mutammim-daily.yml`: تقرير واحد الساعة 8 الصبح القاهرة (06:00 UTC).
- `tools/mutammim_daemon.sh`: نفس الدورة على أي جهاز/رنر دائم، بيرجع لوحده لو وقع.

## الملفات
| ملف | وظيفته |
|---|---|
| `tools/DEFECTS.tsv` | سجل العيوب الوحيد (ملحق فقط، صفر حذف) |
| `tools/QUEUE.tsv` | كل بند انطلق ولم يُنجز، بمالك ومهلة |
| `tools/PROPERTIES.tsv` | 48 خاصية، كل واحدة ببوابة وكاناري |
| `tools/DECISIONS.tsv` | كل قرار معماري بسببه والبديل المرفوض |
| `tools/ALERTS.tsv` | الإنذارات بحالتها ومالكها ودليل إقفالها |
| `tools/screens.tsv` | سجل الشاشات (اسم · ملف · مصدر محتوى · حد أدنى · مسار) |
| `tools/provenance.tsv` | مصدر كل ملف محتوى |
| `tools/mutammim.py` | المحرك: دورة · إقفال بدليل · بوابة · تسليم · خواص · إنذارات |
| `tools/mutammim_probes.py` | المسابر: بناء · شاشات · تكرار · تستات · بوابات · تقسيم · أداء · رسايل · مصادر · إملاء · أيتام · قرارات |
| `tools/test_mutammim.py` | 61 كاناري (كل خاصية بتتفشل قبلها وتعدي بعدها) |
| `tools/mutammim_audit.py` | تراجع الخواص بند بند: اتبنت فين + البوابة + الكاناري |

## أوامر
```
python3 tools/mutammim.py --tree . cycle      # دورة كاملة + تقرير
python3 tools/mutammim.py --tree . verify --id D-001
python3 tools/mutammim.py --tree . gate       # بوابة منع الرجوع
python3 tools/mutammim.py --tree . deliver    # 14 شرط تسليم
python3 tools/mutammim.py --tree . props      # 48 خاصية ببواباتها
python3 tools/mutammim.py --tree . alerts
python3 tools/mutammim.py --tree . daily
python3 tools/mutammim.py --tree . can-push   # سلطة الإيقاف
```

## اللي محتاج تأكيد على الشجرة الحقيقية (3 مسارات)
1. `probes.bid.parts_glob` — مسار أجزاء «البداية والنهاية» (`assets/data/bid/bid*.js` افتراضيًا).
2. `tools/screens.tsv` — لازم يتعبى من سجل الشاشات الحقيقي (اسم · ملف · مصدر محتوى · مسار).
3. `probes.perf.report` — مصدر تقرير الأداء (`tools/perf_report.json`).
وكمان: `tools/spelling_dict.txt` لازم يتولّد من المحتوى، و`tools/provenance.tsv` لازم يتعبى بمصدر كل ملف.
أي واحد منهم فاضي ⇒ المتمم بيرجّع FAIL بالرقم (مدخلات صفر = FAIL)، مش PASS ومش N/A.
