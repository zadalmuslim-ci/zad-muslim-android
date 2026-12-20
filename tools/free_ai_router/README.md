# free_ai_router — راوتر واحد فوق كل الموديلات المجانية

واجهة واحدة متوافقة مع OpenAI (`/v1/chat/completions` · `/v1/embeddings` · `/v1/images/generations`)
فوق سبع مزوّدين مجانيين. كل مزوّد عنده سقف، والسقف مش عائق: النداء بينتقل للمزوّد اللي بعده
تلقائيًا، والمستخدم مش حاسس مين رد.

بلا كارت · بلا اشتراك · بلا مفتاح مدفوع. المفتاح الوحيد المستخدم هو توكن Cloudflare الموجود
في الـvault أصلًا، وبيتقرا من متغير بيئة أو ملف — مش مكتوب في الكود.

## التشغيل

```bash
python3 router.py --port 8787
curl http://127.0.0.1:8787/health
```

```bash
curl -X POST http://127.0.0.1:8787/v1/chat/completions \
  -H 'Content-Type: application/json' \
  -d '{"model":"auto","messages":[{"role":"user","content":"إزاي أظبط وقتي؟"}]}'
```

أي عميل OpenAI (OpenCode, Continue, LangChain, codex) يشتغل عليه بـ `base_url=http://127.0.0.1:8787/v1`
و `api_key=anything`.

## الأوضاع (تُمرَّر في خانة `model`)

| الوضع | إيه اللي بيحصل |
|---|---|
| `auto` | يختار الوضع حسب الطلب: صورة → `vision`، آية/نص ديني → `verified`، عربي → `chat_ar` |
| `chat` / `chat_ar` | محادثة عادية بترتيب أولوية مقيس |
| `verified` | توليد + **بوابة تحقق**: كل آية بين ﴿﴾ تتقارن حرف بحرف بال corpus العثماني. فرق → رفض وإعادة مرة واحدة → فشل صريح |
| `tashkeel` | تشكيل، `phonellm-mini-alpha-2` أولًا (١٨٥٫٩ توكن/ث) |
| `vision` | صورة → نص، `qwen3-vl-30b-a3b` أولًا؛ لو كل موديلات الرؤية فشلت يقول «الرؤية مش متاحة» |
| `escalate` | الأسئلة الصعبة تروح على أكبر موديل |
| `rag` | استرجاع من الكوربس المشحون (lexical + bge-m3 rerank) → صياغة بنسخ حرفي → بوابة على المقتبس |
| `self-consistency` | نفس السؤال على ٣ موديلات → المتفق عليه يتسلّم، المختلف عليه يروح للكبير |
| `embed` / `image` | embedding / توليد صور |

## المزوّدين

| المزوّد | مفتاح | ملاحظة |
|---|---|---|
| Cloudflare Workers AI | توكن (vault) | `llama-3.3-70b` · `phonellm` · `bge-m3` · رؤية `llama-4-scout` |
| OVHcloud AI Endpoints | **بلا مفتاح** | ٣٣ موديل؛ البورت بيتقفل بعد ٣–٤ نداءات → cooldown ١٢٠ث |
| BlockRun | **بلا مفتاح** | ٩ موديلات؛ ٤٠٢ = الموديل ده مدفوع → يتحذف الموديل بس |
| Kilo Code | **بلا مفتاح** | `stream:true` إلزامي؛ الراوتر بيجمع الـstream بنفسه |
| pollinations | **بلا مفتاح** | احتياطي أخير |
| Cohere | مفتاح | **معطّل**: المفتاح في الـvault بيرجع 401 |
| OpenRouter | مفتاح | **معطّل**: محتاج موافقة المستخدم قبل نسخ المفتاح |

## الملفات

- `router.py` — السيرفر (stdlib فقط، بلا تبعيات)
- `providers.json` — المزوّدين · الموديلات · الترتيب لكل قدرة · سياسة الفشل
- `state.json` — حالة كل مزوّد (بيرسست: cooldown · dead · عدّادات)
- `log.tsv` — سطر لكل نداء: الوقت · الوضع · المزوّد · الموديل · الكود · الزمن · نتيجة البوابة
- `data/quran_uthmani.jsonl` — ٦٢٣٦ آية (النص العثماني) — بوابة التحقق
- `data/rag_corpus.jsonl` — نفس الكوربس بصيغة فقرات للـRAG
- `test_35.py` · `test_results.json` — اختبار القبول ٣٥ نداء
- `make_images.py` · `testdata/` — صور الاختبار + النص الأصلي (ground truth)

## سياسة الفشل

- **٤٢٩ / ٥xx / مهلة / شبكة** → المزوّد يتحط cooldown، والنداء يروح للتالي فورًا.
- **٤٠٢ (+ `x402Version`)** → الموديل ده مدفوع: يتحذف الموديل، المزوّد يفضل شغال.
- **٤٠١ / ٤٠٣** → اعتماد المزوّد ميت: يتحذف المزوّد.
- **رد فاضي** → يعتبر فشل ويكمّل.
- الهيدرز بتتقرا: `x-free-model: true` = مجاني · `x402Version` = مدفوع.

## الأسرار

```bash
mkdir -p ~/.config/free_ai_router
# التوكن من الـvault:
#   tools vault write-file --key password --name "Cloudflare Workers AI API key (project account)" ...
chmod 600 ~/.config/free_ai_router/cf_token
```

الراوتر يقرا `CF_API_TOKEN` من البيئة أولًا، وبعدها الملف. مفيش مفتاح في الكود ولا في الريبو.


## للوكلاء — سطر واحد بلا مفتاح وبلا سيرفر

```bash
python3 tools/free_ai_router/router.py chat --prompt "إزاي أظبط وقتي؟"                 # auto
python3 tools/free_ai_router/router.py chat --mode tashkeel --prompt "بسم الله الرحمن الرحيم"
python3 tools/free_ai_router/router.py chat --mode verified --prompt "آية الصبر في سورة الشرح"
python3 tools/free_ai_router/router.py chat --mode escalate --prompt "قارن SQLite وRoom"
python3 tools/free_ai_router/router.py chat --mode rag      --prompt "آية الصبر والصلاة"
python3 tools/free_ai_router/router.py chat --mode self-consistency --prompt "FTS5 ولا embeddings؟"
python3 tools/free_ai_router/router.py chat --no-cloudflare --prompt "..."   # لو حصة Cloudflare خلصت
python3 tools/free_ai_router/router.py chat --mode vision --prompt "استخرج النص" --json
```

`--json` بيرجع `{ok, mode, provider, upstream, attempts, fallbacks, latency_ms, gate, text}`.
مفيش مفتاح في الريبو: Cloudflare من `CF_API_TOKEN` أو `~/.config/free_ai_router/cf_token`.
مسارات احتياطية جاهزة بدون Cloudflare: `chat_no_cloudflare` · `tashkeel_no_cloudflare` · `vision_no_cloudflare`
(Kilo + BlockRun + OVH + pollinations).

## حدود معروفة

- الـRAG شغال على كوربس القرآن المشحون. أي باك تاني (hisn · fatawa) ينزل في
  `data/rag_corpus.jsonl` بنفس الشكل (`book` · `ref` · `text`) ويشتغل فورًا.
- فهرسة ٦٢٣٦ فقرة بالـAPI مكلفة، فالاسترجاع على مرحلتين: ترشيح محلي سريع ثم
  bge-m3 يعيد ترتيب أفضل ٤٠. لو الـembedding فشل، بيرجع للترشيح المحلي ويسجّلها.
- بوابة التحقق بتقبل الاختلاف في التشكيل والرسم الإملائي (بسم الله الرحمن الرحيم) وبتعلّمه
  كتحذير، وبترفض أي فرق في الحروف أو أي نص مش موجود في الكوربس. `_strict_diacritics: true`
  في الطلب يخليها ترفض فرق التشكيل كمان.
- النص العثماني من Tanzil (tanzil.net) — استخدام غير تجاري مع ذكر المصدر.

## الحدود بتتحسب **محليًا** — اقرا ده قبل أول نداء

`state.json` ملف **محلي لكل نسخة**. الـcooldown والعدّادات مش مشتركة بين الوكلاء: لو خمسة وكلاء شغالين
على نفس المزوّد، كل واحد فيهم فاكر إنه لوحده. **الحصة الحقيقية عند المزوّد واحدة**، فالعدّ المحلي بيقلّل
النداءات الفاشلة، **ما بيمنعش تجاوز الحصة**.

القاعدة الملزمة: **ابدأ بـ٢٠٪ من الحد المعلن للمزوّد**، وزوّد بعد ما تقيس الردود الفعلية
(`429` · `5xx` · مهلة) مش بعد ما تقرا الحد. الحد المعلن في `providers.json` هو سقف تفاوضي، مش وعد.
أي وكيل بيبدأ بالحد الكامل بيحرق حصة إخوانه ويحوّل مسار احتياطي سليم إلى مسار ميت.

- العدّاد بيترجع لصفر لما `state.json` يتمسح — يعني مسح الملف مش بيعيد الحصة.
- لو شفت `cooldown` على كل المزوّدين، المشكلة في الحصة مش في الكود: استنى ولا تزوّد `--workers`.
- الـfallback بيمشي على `chat_no_cloudflare` لما `CF_API_TOKEN` غايب، مش بيفشل.
