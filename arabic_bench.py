#!/usr/bin/env python3
"""arabic_bench.py — قياس موديل GGUF عربي على CPU بنفس منهجية Qwen2.5-7B.

التشغيل:
  pip install llama-cpp-python
  python3 arabic_bench.py --model /path/model-Q4_K_M.gguf --label ALLaM-7B --out allam.json

يقيس: زمن التحميل · زمن الإقلاع (أول توكن) · توكن/ثانية · الرام القصوى
ويحفظ الردود ويحسب: ردود إنجليزية · كلمات مشوّهة · أثر صفحة ويب · تغطية التشكيل
ودقة التشكيل مقابل مرجع ذهبي (٪ حروف مطابقة).
"""
import argparse, json, os, re, resource, sys, time, unicodedata

AR = re.compile(r"[\u0600-\u06FF]")
LATIN = re.compile(r"[A-Za-z]")
DIAC = "\u064B\u064C\u064D\u064E\u064F\u0650\u0651\u0652\u0653\u0654\u0655\u0670"
DIAC_SET = set(DIAC)

PROMPTS = [
    "ما هي أركان الإسلام الخمسة؟ اذكرها بإيجاز.",
    "اشرح الفرق بين الحج والعمرة في ثلاث نقاط.",
    "اكتب تعريفًا قصيرًا لكلمة «التقوى» في اللغة.",
    "ما حكم صلاة الجماعة في الإسلام؟ اذكر المذاهب بإيجاز.",
    "أعطِ مثالًا على أسلوب الاستعارة في اللغة العربية.",
    "لخّص في جملتين فوائد قراءة القرآن بتدبر.",
    "صحّح هذا الخطأ الإملائي: «إنشاء الله».",
    "ما هي عاصمة المملكة العربية السعودية؟",
    "اكتب بيتًا من الشعر العربي عن الكرم.",
    "اذكر ثلاث آداب للحديث مع الناس.",
]

TASHKEEL = [
    ("كتب الطالب الدرس في الصباح.", "كَتَبَ الطَّالِبُ الدَّرْسَ فِي الصَّبَاحِ."),
    ("ذهب الاولاد الى المدرسة مبكرا.", "ذَهَبَ الأَوْلَادُ إِلَى المَدْرَسَةِ مُبَكِّرًا."),
    ("قرا الامام سورة الفاتحة في الصلاة.", "قَرَأَ الإِمَامُ سُورَةَ الفَاتِحَةِ فِي الصَّلَاةِ."),
    ("قال النبي عليه الصلاة والسلام.", "قَالَ النَّبِيُّ عَلَيْهِ الصَّلَاةُ وَالسَّلَامُ."),
    ("المسلم يصلي خمس صلوات في اليوم.", "المُسْلِمُ يُصَلِّي خَمْسَ صَلَوَاتٍ فِي اليَوْمِ."),
]

WEB_ARTIFACT = re.compile(r"(https?://|www\.|\[|<!--|\.html|\.pdf|\.com|المصدر:|جاري التحميل|شارك|اقرأ المزيد)")


def analyze(text):
    letters = [c for c in text if AR.match(c) or c in DIAC_SET]
    arabic = sum(1 for c in text if AR.match(c))
    latin = len(LATIN.findall(text))
    words = [w for w in re.split(r"\s+", text.strip()) if w]
    mangled = 0
    for w in words:
        if "\ufffd" in w:
            mangled += 1
            continue
        bad = [c for c in w if ord(c) > 127 and not AR.match(c) and c not in DIAC_SET and not unicodedata.category(c).startswith("P")]
        if bad:
            mangled += 1
    return dict(arabic_chars=arabic, latin_chars=latin, words=len(words),
                english_reply=(latin > 0 and latin > arabic * 0.5),
                mangled_words=mangled, web_artifact=bool(WEB_ARTIFACT.search(text)),
                diacritic_coverage=(sum(1 for c in letters if c in DIAC_SET) / max(1, arabic)))


def diacritic_accuracy(hyp, gold):
    """٪ الحروف العربية التي حملت نفس الحركة الموجودة في المرجع."""
    hyp_map, gold_map = {}, {}
    for s, m in ((hyp, hyp_map), (gold, gold_map)):
        idx, i = 0, 0
        while i < len(s):
            ch = s[i]
            d = ""
            if i + 1 < len(s) and s[i + 1] in DIAC_SET:
                d = s[i + 1]
                i += 1
            if AR.match(ch):
                m[idx] = (ch, d)
                idx += 1
            i += 1
    total = min(len(gold_map), len(hyp_map))
    if total == 0:
        return 0.0
    ok = sum(1 for k in range(total) if hyp_map[k] == gold_map[k])
    return ok / total


def main():
    ap = argparse.ArgumentParser()
    ap.add_argument("--model", required=True)
    ap.add_argument("--label", default="model")
    ap.add_argument("--ctx", type=int, default=2048)
    ap.add_argument("--threads", type=int, default=os.cpu_count() or 4)
    ap.add_argument("--max-tokens", type=int, default=200)
    ap.add_argument("--out", default="result.json")
    a = ap.parse_args()

    from llama_cpp import Llama

    t0 = time.time()
    llm = Llama(model_path=a.model, n_ctx=a.ctx, n_threads=a.threads, verbose=False)
    load_s = round(time.time() - t0, 2)

    def ask(prompt, max_tokens):
        t = time.time()
        out = llm.create_chat_completion(messages=[{"role": "user", "content": prompt}],
                                        max_tokens=max_tokens, temperature=0.2)
        total = time.time() - t
        txt = out["choices"][0]["message"]["content"]
        usage = out.get("usage", {})
        return txt, total, usage.get("completion_tokens", 0)

    # الإقلاع: أول رد قصير، نقيس زمن أول توكن تقريبيًا = الزمن الكلي لمخرج توكن واحد
    first, ttft, n0 = ask("قل: جاهز", 4)

    rows, toks, secs = [], 0, 0.0
    for i, p in enumerate(PROMPTS, 1):
        txt, dt, n = ask(p, a.max_tokens)
        toks += n
        secs += dt
        rows.append(dict(i=i, prompt=p, reply=txt, seconds=round(dt, 2), tokens=n, **analyze(txt)))

    tash = []
    for sent, gold in TASHKEEL:
        txt, dt, n = ask(f"شكّل هذه الجملة شكلاً كاملاً وأعد الجملة فقط بدون شرح:\n{sent}", 120)
        tash.append(dict(input=sent, gold=gold, reply=txt,
                         exact_accuracy=round(diacritic_accuracy(txt, gold), 4),
                         coverage=round(analyze(txt)["diacritic_coverage"], 4)))

    res = dict(
        label=a.label, model=os.path.basename(a.model),
        model_bytes=os.path.getsize(a.model), threads=a.threads, ctx=a.ctx,
        cpu=open("/proc/cpuinfo").read().split("model name")[1].split("\n")[0].strip(" :\t") if os.path.exists("/proc/cpuinfo") else "?",
        load_seconds=load_s, startup_seconds=round(ttft, 2), startup_reply=first,
        tokens_per_second=round(toks / secs, 2) if secs else 0,
        total_tokens=toks, total_seconds=round(secs, 1),
        peak_rss_mb=round(resource.getrusage(resource.RUSAGE_SELF).ru_maxrss / 1024, 1),
        quality=dict(
            english_replies=sum(r["english_reply"] for r in rows),
            mangled_words=sum(r["mangled_words"] for r in rows),
            web_artifacts=sum(r["web_artifact"] for r in rows),
            answered=len(rows),
        ),
        tashkeel=dict(mean_exact_accuracy=round(sum(t["exact_accuracy"] for t in tash) / len(tash), 4),
                      mean_coverage=round(sum(t["coverage"] for t in tash) / len(tash), 4)),
        rows=rows, tashkeel_rows=tash,
    )
    json.dump(res, open(a.out, "w"), ensure_ascii=False, indent=1)
    print(json.dumps({k: v for k, v in res.items() if k not in ("rows", "tashkeel_rows")}, ensure_ascii=False, indent=1))


if __name__ == "__main__":
    main()
