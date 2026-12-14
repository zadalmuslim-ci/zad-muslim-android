#!/usr/bin/env python3
# -*- coding: utf-8 -*-
"""بوابة الاقتباس — خط أساس (baseline) لكل ملف، مش فحص شجرة واحدة.

ليه (١٤ ديسمبر ٢٠٢٦): أول نسخة من البوابة كانت بتحمرّ على النسخة السليمة كمان، لأنها كانت
بتسأل «فيه صيغة بره القناع؟» وده سؤال مش من خصائص التصحيح. الصح إننا نقيس **التغيّر**:
عدد مواضع كل صيغة **جوّه** اقتباس لكل ملف، متسجّل مرة واحدة في خط الأساس، والبوابة تفشل
لو الرقم ده اتحرّك في أي ملف.

الملف اللي قناع السكربت وقناع التصحيح بيختلفوا فيه بيتحجب ويطلع في `WITHHELD` — بس الحجب
مش فشل، لأنه إجراء محافظ. الفشل هو إن رقم جوّه الاقتباس يتغيّر.

  python3 tools/gate/gate_spell_inside_quotes.py <tree> [--baseline PATH]
كود الخروج: ٠ = مفيش تغيّر · ١ = رقم جوّه الاقتباس اتغيّر (أو ملف جديد مش في الخط) · ٢ = مفيش ملفات/N/A.
"""
import argparse
import glob
import json
import os
import sys

HERE = os.path.dirname(os.path.abspath(__file__))
TOOLS = os.path.dirname(HERE)
sys.path.insert(0, TOOLS)
sys.path.insert(0, os.path.join(TOOLS, 'spell'))

NAME = "الإملاء: صفر تغيّر في مواضع الصيغ جوّه الاقتباس (خط أساس لكل ملف)"
DIRS = ("app/src/main/assets/vol/data/oi_lz",)
BOOKS = "app/src/main/assets/oi_books.json"
DEFAULT_BASELINE = "tools/spell/ortho_inside_quotes.baseline.tsv"
RULES = ["فى", "الذى", "إبن", "الى", "الاخرة", "هذة", "مسئلة", "الصلوة"]


def _cats(root):
    try:
        books = json.load(open(os.path.join(root, BOOKS), encoding="utf-8")).get("books", [])
    except Exception:
        return {}
    return {(b.get("key") or ""): (b.get("cat") or "") for b in books}


def _cat_of(name, cats):
    for k in sorted(cats, key=len, reverse=True):
        if k and (name == k or name.startswith(k)):
            return cats[k]
    return ""


def _load_baseline(path):
    base = {}
    if not os.path.isfile(path):
        return base
    with open(path, encoding="utf-8") as fh:
        head = fh.readline().rstrip("\n").split("\t")
        for line in fh:
            parts = line.rstrip("\n").split("\t")
            if not parts or not parts[0]:
                continue
            row = dict(zip(head, parts))
            base[parts[0]] = {w: int(row.get(w) or 0) for w in RULES}
    return base


def run(root, baseline_path=None):
    try:
        from check_quote_spans import load, joined, span_mask
    except Exception as e:  # noqa: BLE001
        return None, ("N/A: check_quote_spans.py مش على الشجرة (%s) — البوابة متقدرش تقيس، "
                      "ومتقولش PASS." % e)
    files = []
    for d in DIRS:
        files += sorted(glob.glob(os.path.join(root, d, "*.lzma")))
    if not files:
        return None, "مفيش ملفات كتب — مفيش حاجة تتقاس (N/A مش PASS)"
    base = _load_baseline(baseline_path or os.path.join(root, DEFAULT_BASELINE))
    if not base:
        return None, "N/A: خط الأساس مش موجود (%s)" % DEFAULT_BASELINE
    cats = _cats(root)
    bad = []
    unseen = []
    scanned = 0
    for p in files:
        name = os.path.basename(p)[:-5]
        if _cat_of(name, cats) == "sunna":
            continue
        if name not in base:
            unseen.append(name)
            continue
        key, arr, err = load(p)
        if arr is None:
            bad.append("%s غير مقروء: %s" % (name, err))
            continue
        text, _, _ = joined(arr)
        mask = span_mask(text)
        scanned += 1
        for w in RULES:
            c = 0
            i = text.find(w)
            while i >= 0:
                left = i == 0 or not ("\u0621" <= text[i - 1] <= "\u064a")
                right = i + len(w) >= len(text) or not ("\u0621" <= text[i + len(w)] <= "\u064a")
                if left and right and mask[i]:
                    c += 1
                i = text.find(w, i + 1)
            if c != base[name].get(w, 0):
                bad.append("%s: «%s» جوّه اقتباس %d → %d" % (name, w, base[name].get(w, 0), c))
    if unseen:
        bad.append("ملفات مش في خط الأساس = %d: %s" % (len(unseen), " · ".join(unseen[:5])))
    if bad:
        return False, "تغيّر جوّه الاقتباس = %d — %s" % (len(bad), " · ".join(bad[:6]))
    return True, "ملفات مفحوصة=%d · صفر تغيّر جوّه الاقتباس" % scanned


def gate_spell_inside_quotes(root):
    return run(root)


def main():
    ap = argparse.ArgumentParser()
    ap.add_argument("tree", nargs="?", default=os.getcwd())
    ap.add_argument("--baseline", default=None)
    a = ap.parse_args()
    ok, msg = run(a.tree, a.baseline)
    print(msg)
    sys.exit(0 if ok else (2 if ok is None else 1))


if __name__ == "__main__":
    main()
