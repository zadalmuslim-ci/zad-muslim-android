#!/usr/bin/env python3
# -*- coding: utf-8 -*-
"""بوابة الوسوم: كل `{{` في نص كتاب مشحون لازم يكون معروفًا ومعدودًا، وأي زيادة = فشل.

ثلاث حالات فشل:
  1) وسم خارج خريطة التفكيك (وسم جديد لم يقرره أحد).
  2) عدّاد وسم زاد عن خط الأساس (`tools/marker_baseline.txt`) — وسم قديم انتشر في كتاب جديد.
  3) مواضع «عليه السلام» (الكلمة السابقة اسم نبي غير محمد) زادت عن ٣ — القاعدة بدأت تغلط.

السبب: الوسم اللي بيوصل للمستخدم عيب ظاهر (اتشاف أول مرة ١٢ ديسمبر ٢٠٢٦ بعد شهور من الشحن).
القرار (المالك): الوسم بيتفك وقت العرض مش بيتشال من البيانات؛ والبوابة تفشل، ما تحذّرش.

  python3 tools/gate_markers.py            # بوابة البناء
  python3 tools/gate_markers.py --canary   # كاناري: يزرع وسمًا مجهولًا + يزوّد عدّادًا، ولازم يفشل
"""
import os, re, sys, glob, lzma

ROOT = os.environ.get("ZAD_ROOT") or os.path.dirname(os.path.dirname(os.path.abspath(__file__)))
A = os.path.join(ROOT, "app/src/main/assets")
BASE = os.path.join(ROOT, "tools/marker_baseline.txt")

# خريطة التفكيك: الوسم -> النص اللي بيتعرض وقت القراءة. أي وسم مش هنا = فشل.
MARKER_MAP = {
    "صل": "صلى الله عليه وسلم",
    "بسملة": "بسم الله الرحمن الرحيم",
    "نثر": "",
}

# أسماء الأنبياء: لو الكلمة اللي قبل `{{صل}}` واحدة منهم، التفكيك «عليه السلام» مش «صلى الله عليه وسلم».
# «قال» و«قوله» و«النبي» و«رسول الله» مش في القايمة بقصد: دول بيتكلموا عن محمد ﷺ.
PROPHETS = {"موسى", "عيسى", "إبراهيم", "نوح", "يوسف", "داود", "داوود", "سليمان", "هارون", "يحيى",
            "زكريا", "يعقوب", "إسحاق", "اسحاق", "إسماعيل", "اسماعيل", "أيوب", "ايوب", "يونس", "لوط",
            "صالح", "هود", "شعيب", "آدم", "ادم", "إلياس", "الياس", "اليسع", "ذو", "الكفل", "إدريس", "ادريس"}
SALAM_LIMIT = 3

TPL = re.compile(r"\{\{([^{}]{0,80})\}\}")

def files():
    out = []
    for pat in ("*.js", "*.json", "vol/data/*.js", "vol/data/**/*.js"):
        out += glob.glob(os.path.join(A, pat), recursive=True)
    out += glob.glob(os.path.join(A, "vol/data/oi_lz/*.lzma"))
    return sorted(set(out))

def text_of(p):
    if p.endswith(".lzma"):
        try:
            return lzma.open(p, "rb").read().decode("utf-8", "ignore")
        except Exception:
            return ""
    return open(p, encoding="utf-8", errors="ignore").read()

def baseline():
    if not os.path.isfile(BASE):
        return None
    out = {}
    for line in open(BASE, encoding="utf-8"):
        line = line.strip()
        if not line or line.startswith("#"):
            continue
        name, n = line.split()
        out[name] = int(n)
    return out

def scan(canary=False):
    per, per_file, raw_total, matched, salam = {}, {}, 0, 0, []
    for p in files():
        t = text_of(p)
        if not t:
            continue
        rel = os.path.relpath(p, A)
        if canary and rel == "vol/data/qis.js":
            t = t + "\n{{تصنيف}}\n{{صل}}"
        raw_total += t.count("{{")
        for m in TPL.finditer(t):
            k = re.sub(r"\s+", " ", m.group(1)).strip()
            per[k] = per.get(k, 0) + 1
            per_file.setdefault(k, set()).add(rel)
            matched += 1
            if k == "صل":
                before = t[max(0, m.start() - 60):m.start()]
                toks = re.findall(r"[\u0621-\u064A]+", before)
                if toks and toks[-1] in PROPHETS:
                    salam.append((rel, " ".join(toks[-5:]), t[m.end():m.end() + 40].replace("\n", " ")))
    return per, per_file, raw_total, matched, salam

def main():
    canary = "--canary" in sys.argv
    per, per_file, raw_total, matched, salam = scan(canary)
    base = baseline()
    print("بوابة الوسوم" + ("  [CANARY]" if canary else ""))
    print("  " + " · ".join(f"{k}: {per[k]}" for k in sorted(per, key=lambda x: -per[x])))
    fails = []
    if raw_total != matched:
        fails.append(f"عدّ '{{{{' الخام {raw_total} لا يساوي الوسوم المقروءة {matched} (وسم غير مقروء)")
    unknown = [k for k in per if k not in MARKER_MAP]
    if unknown:
        fails.append("وسم خارج خريطة التفكيك: " + " · ".join(f"{{{k}}} ×{per[k]} في {', '.join(sorted(per_file[k]))}" for k in unknown))
    if base is None:
        fails.append(f"ملف خط الأساس مش موجود: {BASE}")
    else:
        for k in per:
            b = base.get(k)
            if b is None:
                fails.append(f"وسم مش في خط الأساس: {{{{{k}}}}} ×{per[k]} في {', '.join(sorted(per_file[k]))}")
            elif per[k] > b:
                fails.append(f"عدّاد {{{{{k}}}}} زاد: {b} → {per[k]} في {', '.join(sorted(per_file[k]))}")
            elif per[k] < b:
                print(f"  ملاحظة: {{{{{k}}}}} قلّ {b} → {per[k]} (نقص مش فشل — بس سجّله)")
        for k in base:
            if k not in per:
                print(f"  ملاحظة: {{{{{k}}}}} اختفى تمامًا (كان {base[k]})")
    print(f"  مواضع «عليه السلام» بالقاعدة: {len(salam)} من حد {SALAM_LIMIT}")
    for rel, before, after in salam:
        print(f"    · {rel}: …{before} [[صل]] {after}…")
    if len(salam) > SALAM_LIMIT:
        fails.append(f"قاعدة «عليه السلام» اشتغلت {len(salam)} مرة (الحد {SALAM_LIMIT}) — القاعدة بتغلط، محتاج مراجعة بشرية")
    if fails:
        for f in fails:
            print("FAIL: " + f)
        return 1
    print("PASS: كل وسم معروف ومعدود، والعدّادات مطابقة لخط الأساس، وقاعدة الأنبياء في حدها.")
    return 0

if __name__ == "__main__":
    sys.exit(main())
