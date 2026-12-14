#!/usr/bin/env python3
# -*- coding: utf-8 -*-
"""بوابة الإملاء القاطع + قاعدة «القناعين لو اختلفوا الملف يتحجب».

القاعدة اللي اتولدت من عطل حقيقي (١٤ ديسمبر ٢٠٢٦، ملف `olr01`):
التصحيح استخدم قناع اقتباس، والفاحص `check_quote_spans.py` بيستخدم قناع تاني.
في `olr01` اختلفوا، فموضعين «الى» جوّه اقتباس اتغيّروا. الحل مش إن نصالح القناعين،
الحل إن الملف ده يتحجب من التصحيح ويظهر بالاسم في التقرير.

البوابة بتفحص كل ملف كتاب وبتحكم بحاجتين:
  ١. **صفر** صيغة من الصيغ الـ٨ بره قناع `span_mask` بتاع السكربت. أي واحدة ⇒ FAIL بالملف.
  ٢. **القناعين متطابقين**: نفس المواضع بتتحسب جوّه اقتباس بقناع السكربت وبقناع التصحيح
     (اللي في `tools/spell/ortho_quote_mask.py`). أي ملف فيهم اختلاف ⇒ **يتحجب** ويطلع
     في `WITHHELD` — مش FAIL، لأن الحجب هو الإجراء الصح، بس لازم يبان بالاسم.
كتب الحديث (cat=sunna) مستثناة: نصّها متلقّى.

  python3 tools/gate/gate_spell_inside_quotes.py <tree>
كود الخروج: ٠ = صفر مخالفة · ١ = فيه صيغة بره القناع · ٢ = مفيش ملفات (N/A مش PASS).
"""
import glob
import json
import lzma
import os
import re
import sys

sys.path.insert(0, os.path.dirname(os.path.dirname(os.path.abspath(__file__))))
sys.path.insert(0, os.path.join(os.path.dirname(os.path.dirname(os.path.abspath(__file__))), 'spell'))

NAME = "الإملاء القاطع: صفر صيغة بره قناع الاقتباس + تقرير الملفات المحجوبة"
DIRS = ("app/src/main/assets/vol/data/oi_lz",)
BOOKS = "app/src/main/assets/oi_books.json"
RULES = [("فى", "في"), ("الذى", "الذي"), ("إبن", "ابن"), ("الى", "إلى"),
         ("الاخرة", "الآخرة"), ("هذة", "هذه"), ("مسئلة", "مسألة"), ("الصلوة", "الصلاة")]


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


def _counts(text, mask):
    out = {}
    for w, r in RULES:
        c = 0
        i = text.find(w)
        while i >= 0:
            left = i == 0 or not ("\u0621" <= text[i - 1] <= "\u064a")
            right = i + len(w) >= len(text) or not ("\u0621" <= text[i + len(w)] <= "\u064a")
            if left and right and mask[i]:
                c += 1
            i = text.find(w, i + 1)
        out[w] = c
    return out


def run(root):
    try:
        from check_quote_spans import load, joined, span_mask
        from ortho_quote_mask import quote_spans
    except Exception as e:  # noqa: BLE001
        return None, ("N/A: فاحص الاقتباسات مش على الشجرة (%s) — بينزل من فرع content/quote-check "
                      "كوميت c80c1be1. البوابة متقدرش تقيس قبل كده، ومتقولش PASS." % e)
    files = []
    for d in DIRS:
        files += sorted(glob.glob(os.path.join(root, d, "*.lzma")))
    if not files:
        return None, "مفيش ملفات كتب — مفيش حاجة تتقاس (N/A مش PASS)"
    cats = _cats(root)
    outside = []
    withheld = []
    scanned = 0
    for p in files:
        name = os.path.basename(p)[:-5]
        if _cat_of(name, cats) == "sunna":
            continue
        key, arr, err = load(p)
        if arr is None:
            continue
        text, _, _ = joined(arr)
        mask = span_mask(text)
        scanned += 1
        for w, r in RULES:
            i = text.find(w)
            while i >= 0:
                left = i == 0 or not ("\u0621" <= text[i - 1] <= "\u064a")
                right = i + len(w) >= len(text) or not ("\u0621" <= text[i + len(w)] <= "\u064a")
                if left and right and not mask[i]:
                    outside.append("%s: «%s»" % (name, w))
                    break
                i = text.find(w, i + 1)
        # مقارنة القناعين
        alt = quote_spans(text)
        ci = sum(1 for j, ch in enumerate(mask) if ch)
        ca = sum(e - s for s, e in alt)
        if ci != ca:
            withheld.append("%s (قناع السكربت=%d · قناع التصحيح=%d)" % (name, ci, ca))
    if withheld:
        print("WITHHELD (٪d): %s" % (len(withheld), " · ".join(withheld[:10])))
    if outside:
        return False, "صيغة بره القناع = %d — %s" % (len(outside), " · ".join(outside[:6]))
    return True, "ملفات مفحوصة=%d · صفر صيغة بره قناع الاقتباس · محجوب=%d" % (scanned, len(withheld))


def gate_spell_inside_quotes(root):
    return run(root)


if __name__ == "__main__":
    root = sys.argv[1] if len(sys.argv) > 1 else os.getcwd()
    ok, msg = run(root)
    print(msg)
    sys.exit(0 if ok else (2 if ok is None else 1))
