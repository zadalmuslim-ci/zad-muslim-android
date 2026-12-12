#!/usr/bin/env python3
# -*- coding: utf-8 -*-
"""قياس تساهل مطابقة عناوين الأقسام بمصدرها — ٣ مستويات على عيّنة ٢٠٠ عنوان.

السؤال: كم عنوان «اتطابق غلط» (إيجاب كاذب) وكم «فات» (سلبي كاذب) في كل مستوى تساهل؟
الطريقة:
  · عيّنة عشوائية ثابتة (seed=20261212) من عناوين الأقسام في الكتب المشحونة اللي مصدرها معروف.
  · حَكَم مستقل (oracle) لا يستعمل أي مستوى من المستويات: العنوان موجود في المصدر لو صورته
    المطبَّعة (بلا تشكيل، أ/إ/آ→ا، ى→ي، ة→ه، بلا أرقام وترقيم) **جزء من** نص سطر عنوان في المصدر.
  · المستويات:
      L0 صارم: العنوان كما هو = سطر العنوان كما هو (بعد strip فقط).
      L1 تطبيع: تساوي بعد التطبيع.
      L2 تطبيع + بادئة فريدة (نفس منطق `gen_titles_provenance.py` المشحون: طول > ١٢ حرفًا، مرشح واحد).
      L3 (قياس إضافي، مش مرشَّح): تشابه كلمات ≥ ٠٫٨ بغض النظر عن الترتيب.
  · إيجاب كاذب = المستوى طابق والحَكَم يقول «مش في المصدر».
    سلبي كاذب = المستوى مافطابقش والحَكَم يقول «في المصدر».

  python3 verify/title_tolerance.py [--n 200] [--json /tmp/out.json]
"""
import json, os, random, re, sys

ROOT = "/downloads/zad"
sys.path.insert(0, os.path.join(ROOT, "tools"))
import gen_titles_provenance as G  # norm(), source_headings(), SID, volume_files(), sections()

ASSETS = os.path.join(ROOT, "app/src/main/assets")


def raw_headings(path):
    """سطور العنوان الخام في المصدر — للمستوى الصارم L0."""
    fn = os.path.basename(path)
    local = os.path.join("/downloads/oi_cache", path.replace("/", "__"))
    txt = None
    if os.path.isfile(local):
        txt = open(local, encoding="utf-8", errors="ignore").read()
    else:
        import subprocess
        r = subprocess.run(["git", "-C", "/downloads/oi", "cat-file", "-p",
                            "refs/remotes/origin/HEAD:" + path], capture_output=True)
        if r.returncode == 0:
            txt = r.stdout.decode("utf-8", "ignore")
    if not txt:
        return None
    out = []
    for ln in txt.split("\n"):
        s = ln.strip()
        if not s.startswith("#") or s.startswith("#META#") or s.startswith("######"):
            continue
        if "|" not in s and not s.startswith("###"):
            continue
        out.append(s)
    return out


def src_path_for(key, cat):
    lic = (cat.get(key) or {}).get("lic") or ""
    m = G.SID.search(lic)
    if not m:
        return ""
    sid = m.group(1)
    return "data/%s/%s/%s" % (sid.split(".")[0], ".".join(sid.split(".")[:2]), sid)


def oracle_in_source(norm_title, heads_norm):
    return any(norm_title and norm_title in h for h in heads_norm)


def jaccard(a, b):
    A, B = set(a.split()), set(b.split())
    if not A or not B:
        return 0.0
    return len(A & B) / len(A | B)


def main():
    n = int(sys.argv[sys.argv.index("--n") + 1]) if "--n" in sys.argv else 200
    jout = sys.argv[sys.argv.index("--json") + 1] if "--json" in sys.argv else ""
    cat = {b["key"]: b for b in json.load(open(os.path.join(ASSETS, "oi_books.json"), encoding="utf-8"))["books"]}
    files = G.volume_files()
    random.seed(20261212)
    random.shuffle(files)

    # عيّنة طبقية: عنوان واحد من كل كتاب، من كتب مختلفة — مش أول الكتب اللي عناوينها بتطابق
    books = []
    for f in files:
        key = re.sub(r"\d{2}\.lzma$", "", f)
        sp = src_path_for(key, cat)
        if not sp:
            continue
        secs = G.sections(os.path.join(ASSETS, "vol/data/oi_lz", f))
        titles = [t for t, _b in secs if t and G.norm(t)]
        if titles:
            books.append((key, f, sp, titles))
    random.shuffle(books)
    picked = books[:n]
    sample = [(k, f, random.choice(ts)) for k, f, sp, ts in picked]
    sp_of = {f: sp for k, f, sp, ts in picked}

    # ذراع سالبة: عناوين حقيقية اتغيّرت (تبديل ترتيب الكلمات أو تبديل كلمة) — الحَكَم بيتحقق إنها مش في المصدر
    negs = []
    for k, f, sp, ts in picked[:60]:
        t = random.choice(ts)
        w = G.norm(t).split()
        if len(w) < 3:
            continue
        if random.random() < 0.5:
            w2 = [w[-1]] + w[:-1]
        else:
            w2 = list(w)
            w2[random.randrange(len(w2))] = random.choice(["الباب", "فصل", "مسألة", "ذكر", "باب"])
        negs.append((k, f, " ".join(w2)))

    rows = []
    levels = ("L0", "L1", "L2", "L3")
    stat = {lv: {"match": 0, "fp": 0, "fn": 0, "tp": 0, "tn": 0} for lv in levels}
    stat_neg = {lv: {"match": 0} for lv in levels}
    unjudged = 0
    by_file = {}

    def heads_for(sp):
        if sp not in by_file:
            by_file[sp] = (raw_headings(sp), G.source_headings(sp))
        return by_file[sp]

    def judge(title, sp):
        hr, hn = heads_for(sp)
        if hr is None or not hn:
            return None
        nt = G.norm(title)
        truth = oracle_in_source(nt, list(hn.keys()))
        m0 = title.strip() in set(h.strip() for h in hr)
        m1 = nt in hn
        m2 = m1
        if not m2 and nt and len(nt) > 12:
            m2 = len([h for h in hn if h.startswith(nt)]) == 1
        m3 = m1 or any(jaccard(nt, h) >= 0.8 for h in hn)
        return truth, {"L0": m0, "L1": m1, "L2": m2, "L3": m3}, nt

    for key, f, title in sample:
        r = judge(title, sp_of[f])
        if r is None:
            unjudged += 1
            continue
        truth, ms, nt = r
        for lv in levels:
            s = stat[lv]
            if ms[lv]:
                s["match"] += 1
                s["tp" if truth else "fp"] += 1
            else:
                s["fn" if truth else "tn"] += 1
        rows.append({"book": key, "title": title, "truth_in_source": truth, **ms})

    kept_negs = 0
    for key, f, title in negs:
        sp = sp_of[f]
        hr, hn = heads_for(sp)
        if hr is None or not hn:
            continue
        nt = G.norm(title)
        if oracle_in_source(nt, list(hn.keys())):
            continue          # الحَكَم بيقول إنها في المصدر فعلاً — مش صالحة كذراع سالبة
        kept_negs += 1
        m0 = title.strip() in set(h.strip() for h in hr)
        m1 = nt in hn
        m2 = m1 or (len(nt) > 12 and len([h for h in hn if h.startswith(nt)]) == 1)
        m3 = m1 or any(jaccard(nt, h) >= 0.8 for h in hn)
        for lv, m in (("L0", m0), ("L1", m1), ("L2", m2), ("L3", m3)):
            if m:
                stat_neg[lv]["match"] += 1
        rows.append({"book": key, "title": title, "truth_in_source": False, "synthetic": True,
                     "L0": m0, "L1": m1, "L2": m2, "L3": m3})

    print(f"عيّنة: {len(rows)} عنوانًا من {len({r['book'] for r in rows})} كتابًا · غير محكوم (مصدر مش موجود): {unjudged}")
    in_src = sum(1 for r in rows if r["truth_in_source"])
    print(f"الحَكَم: في المصدر {in_src} · مش في المصدر {len(rows)-in_src} (منهم {kept_negs} عنوانًا مصنوعًا بالتحقق)")
    print()
    print(f"{'المستوى':8} {'طابق':>6} {'إيجاب كاذب':>11} {'سلبي كاذب':>10} {'صحيح':>6} {'دقة':>7} {'استدعاء':>8}")
    for lv in levels:
        s = stat[lv]
        prec = s["tp"] / max(1, s["tp"] + s["fp"])
        rec = s["tp"] / max(1, s["tp"] + s["fn"])
        print(f"{lv:8} {s['match']:>6} {s['fp']:>11} {s['fn']:>10} {s['tp']:>6} {prec:>7.2%} {rec:>8.2%}")
    print("\nالذراع السالبة (%d عنوانًا مصنوعًا، الحَكَم واثق إنها مش في المصدر):" % kept_negs)
    for lv in levels:
        print(f"  {lv}: طابق غلط {stat_neg[lv]['match']} من {kept_negs}")
    if jout:
        json.dump({"n": len(rows), "unjudged": unjudged, "in_source": in_src,
                   "levels": stat, "negative_arm": stat_neg, "kept_negatives": kept_negs, "rows": rows}, open(jout, "w", encoding="utf-8"),
                  ensure_ascii=False, indent=1)
        print("\nJSON:", jout)


if __name__ == "__main__":
    main()
