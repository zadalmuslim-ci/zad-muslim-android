#!/usr/bin/env python3
# -*- coding: utf-8 -*-
"""quran_brackets — بوابة عرض مقتطفات القرآن في تفسير الجلالين.

**بتقيس البيانات، مش بترسم.** الرسم في كوتلن ومقيس بتست هناك؛ هنا بنقيس القرار:
أي قوس المفروض يتعرض بـ﴿﴾ وأي قوس لأ، وأي مقتطف ناقصه «…»، وأي قوس ناقصه أداة النفي.

الاستخدام:
    python3 tools/quran_brackets.py --print       # الأرقام الأربعة بس
    python3 tools/quran_brackets.py --check       # الأرقام + الحكم (كود خروج 1 لو القاعدة مخروقة)
    python3 tools/quran_brackets.py --selftest    # كاناري مزروع: قوس غلط ⇒ لازم تفشل

القاعدة (قرار الوكيل 2026-12-12 · أقرّه main 2026-12-21 — **مش قرار مالك**: مفيش رسالة من محمد
بتقولها، والبحث في رسائله ١–٢٢ ديسمبر على «قوس/أقواس» رجع صفر):
  ١) القوس اللي **كلماته كلمات المصحف** يتعرض بـ﴿ ﴾. فرق الهجاء (ى/ا · واو) مش سبب لشيل القوس.
  ٢) القوس اللي مش كلمات المصحف يتعرض **بلا قوسين** — قايمة `tools/JALALAYN_DISPLAY_NO_BRACKETS.tsv`.
  ٣) أي مقتطف (جزء من آية، مش آية كاملة) يتعرض بعلامة «…» عند مكان القطع.
  ٤) القوس اللي قبله أداة نفي/استفهام والأداة **بره** الآية ⇒ الأداة تتضمّن جوّه القوس.
  ٥) صفر تعديل نص: الأصل المشحون ما بيتغيّرش. القرار في العرض.
"""
import argparse
import io
import json
import os
import re
import sys

QURAN = "app/src/main/assets/quran.js"
TAFSIR = "app/src/main/assets/vol/data/tafsir_jalalayn.js"
NO_BRACKETS = "tools/JALALAYN_DISPLAY_NO_BRACKETS.tsv"

OPEN, CLOSE = "\uFD3F", "\uFD3E"
ELLIPSIS = "\u2026"

# التشكيل وعلامات المصحف: بتتشال قبل المقارنة (مش من النص المعروض).
_MARKS = re.compile("[\u0610-\u061A\u064B-\u065F\u0670\u06D6-\u06ED\u0640\u08D3-\u08FF\u0653-\u0655]")
_MAP = {"\u0671": "\u0627", "\u0649": "\u064A", "\u0623": "\u0627", "\u0625": "\u0627",
        "\u0622": "\u0627", "\u0624": "\u0648", "\u0626": "\u064A", "\u0629": "\u0647"}

# أدوات النفي والاستفهام (بعد شيل التشكيل وتوحيد الهمزات).
NEG = {"ما", "لا", "لم", "لن", "هل", "ا", "كيف", "اين", "وما", "فما", "الا", "الم", "افلا", "اولم", "لما"}


def _bare(t):
    t = _MARKS.sub("", t)
    return "".join(_MAP.get(c, c) for c in t)


# بصمة «الحروف الصحيحة»: بنشيل حروف العلّة (ا و ي) والهمزة على السطر بعد توحيد الهمزات.
# السبب مقيس 2026-12-12: المصحف بيرسم «الصلاة» بـواو («الصلوٰة») و«هدى» بألف مقصورة،
# فمقارنة الحروف بلا توحيد بتقول «مختلف» على نفس الكلمة. الرقم اللي طلع من التوحيد ده: 152 مش 253.
_WEAK = set("\u0627\u0648\u064A\u0621")


def words(t):
    out = []
    for w in re.split(r"[^\u0621-\u064A]+", _bare(t)):
        if not w:
            continue
        out.append("".join(c for c in w if c not in _WEAK))
    return out


def mushaf(root):
    """(كل آية كبصمة كلمات، الكل ملزوق بفاصل، خريطة البصمة → (سورة، آية))."""
    with io.open(os.path.join(root, QURAN), encoding="utf-8") as f:
        raw = f.read()
    at = raw.find("DB.quran=")
    if at < 0:
        raise SystemExit("quran.js: مفيش DB.quran=")
    obj, _ = json.JSONDecoder().raw_decode(raw[at + len("DB.quran="):])
    joined, where = [], {}
    for s in obj:
        for k, v in enumerate(s["v"], 1):
            j = "\u0001".join(words(v))
            joined.append(j)
            where.setdefault(j, (s["n"], k))
    return joined, "\u0002".join(joined), where


def spans(root):
    with io.open(os.path.join(root, TAFSIR), encoding="utf-8", errors="replace") as f:
        raw = f.read()
    return raw, [m.group(1) for m in re.finditer(OPEN + "([^" + CLOSE + "]{0,400}?)" + CLOSE, raw)]


def listed(root):
    path = os.path.join(root, NO_BRACKETS)
    out = []
    if not os.path.isfile(path):
        return out
    with io.open(path, encoding="utf-8") as f:
        for line in f:
            if line.startswith("#") or not line.strip():
                continue
            p = line.rstrip("\n").split("\t")
            if p and p[0] == "n":
                continue
            # السجل الجديد عمودين (n\tspan)، والقديم تلاتة (n\tkind\tspan)
            if len(p) >= 3:
                out.append((p[1], p[2]))
            elif len(p) == 2:
                out.append(("computed", p[1]))
    return out


def classify(root):
    """(أرقام، مخالفات) — القاعدة مطبّقة على البيانات كما هي مشحونة."""
    joined, blob, where = mushaf(root)
    raw, all_spans = spans(root)
    whole, portion, absent = 0, 0, 0
    for sp in all_spans:
        j = "\u0001".join(words(sp))
        if not j:
            absent += 1
        elif j in where:
            whole += 1
        elif j in blob:
            portion += 1
        else:
            absent += 1

    listed_set = set(sp for _, sp in listed(root))

    # (٢) تقسيم علامة القطع: مقطوع من الأول / من الآخر / من الاتنين — بنفس منطق الكوتلن
    segs = [j.split("\u0001") for j in joined]
    starts, acc = [], 0
    for j in joined:
        starts.append(acc); acc += len(j) + 1

    def ayah_at(pos):
        lo, hi = 0, len(starts) - 1
        while lo < hi:
            mid = (lo + hi + 1) // 2
            if starts[mid] <= pos: lo = mid
            else: hi = mid - 1
        return lo

    cut_start = cut_end = cut_both = 0
    for sp in all_spans:
        j = "\u0001".join(words(sp))
        if not j:
            continue
        if j in listed_set:
            continue
        pos = blob.find(j)
        if pos < 0:
            continue
        aw = segs[ayah_at(pos)]
        w = j.split("\u0001")
        if w == aw:
            continue
        n, m = len(w), len(aw)
        suffix = m > n and aw[m - n:] == w
        prefix = m > n and aw[:n] == w
        if suffix and not prefix: cut_start += 1
        elif prefix and not suffix: cut_end += 1
        else: cut_both += 1

    bad = []
    if raw.count(OPEN) != raw.count(CLOSE):
        bad.append("أقواس مش متوازنة: %d فاتح · %d قافل" % (raw.count(OPEN), raw.count(CLOSE)))

    # (٣) علامة القطع بتتحط في **العرض** مش في المحتوى: أي «…» جوّه قوس في الأصل المشحون
    #     معناه إن حد عدّل النص — وده ممنوع. الرقم ده لازم يفضل صفر.
    with_ell = sum(1 for sp in all_spans if ELLIPSIS in sp)
    excerpts = portion + absent
    if with_ell > 0:
        bad.append("الأصل المشحون اتعدّل: %d قوس فيه «…» جوّه المحتوى (القاعدة في العرض بس)" % with_ell)

    # (٢) القايمة: كل صف فيها لازم يكون **مش** كلمات المصحف، وإلا بنشيل قوس عن آية صحيحة
    rows = listed(root)
    for kind, sp in rows:
        j = "\u0001".join(words(sp))
        if j and j in blob:
            bad.append("القايمة بتشيل قوس عن نص موجود في المصحف: " + sp[:40])
    if len(rows) == 0:
        bad.append("قايمة الأقواس فاضية أو مش موجودة")

    # (١) القايمة المضمّنة في الكوتلن لازم تساوي الحساب بالحرف
    kl = kotlin_list(root)
    if kl is None:
        bad.append("QuranQuoteDisplay.kt مش موجود")
    else:
        want = computed_set(root)
        if kl != want:
            only_k = [x for x in kl if x not in want][:3]
            only_c = [x for x in want if x not in kl][:3]
            bad.append("قايمة الكوتلن مش مطابقة للحساب: في الكوتلن %d · الحساب %d · زيادة في الكوتلن %s · ناقص %s"
                       % (len(kl), len(want), only_k, only_c))

    # (٤) أدوات النفي
    neg = 0
    for m in re.finditer(OPEN, raw):
        pre = _bare(raw[max(0, m.start() - 60):m.start()])
        mm = re.search(r"([\u0621-\u064A]+)\s*$", pre)
        if mm and "".join(_MAP.get(c, c) for c in mm.group(1)) in NEG:
            neg += 1

    numbers = {"pairs": len(all_spans), "whole_ayah": whole, "portion": portion,
               "cut_start_only": cut_start, "cut_end_only": cut_end, "cut_both": cut_both,
               "needs_ellipsis": cut_start + cut_end + cut_both,
               "not_in_mushaf": absent, "excerpts": excerpts,
               "excerpts_with_ellipsis": with_ell, "negation": neg, "listed": len(rows)}
    return numbers, bad


ASSET = "app/src/main/assets/quran_quote_no_brackets.tsv"
RECORD = "tools/JALALAYN_DISPLAY_NO_BRACKETS.tsv"


def emit(root):
    """يكتب القايمة من الحساب (مش العكس): الأصل المشحون + السجل في tools/."""
    joined, blob, where = mushaf(root)
    raw, all_spans = spans(root)
    seen = []
    for sp in all_spans:
        j = "\u0001".join(words(sp))
        if j and j in blob:
            continue
        if sp not in [x[1] for x in seen]:
            seen.append((len(seen) + 1, sp))
    head = ("# الأقواس اللي تتعرض بلا \uFD3F \uFD3E \u2014 مولَّدة بحساب tools/quran_brackets.py، متعدّلش فيها بالإيد.\n"
            "# المعيار: كلمات القوس مش كلمات المصحف (بصمة الحروف الصحيحة: شيل التشكيل + توحيد الهمزات/التاء + شيل ا و ي ء).\n"
            "# إعادة التوليد: python3 tools/quran_brackets.py --emit\n"
            "# n\tspan\n")
    for rel in (ASSET, RECORD):
        path = os.path.join(root, rel)
        os.makedirs(os.path.dirname(path), exist_ok=True)
        with io.open(path, "w", encoding="utf-8") as f:
            f.write(head)
            for n, sp in seen:
                f.write("%d\t%s\n" % (n, sp))
    return len(seen)


KOTLIN = "app/src/main/java/com/zadmuslim/app2/QuranQuoteDisplay.kt"


def kotlin_list(root):
    """القايمة المضمّنة في الكوتلن — بتتقار بالحساب مش العكس."""
    path = os.path.join(root, KOTLIN)
    if not os.path.isfile(path):
        return None
    out, inside = [], False
    for line in io.open(path, encoding="utf-8"):
        if "val NO_BRACKETS: Set<String> = setOf(" in line:
            inside = True
            continue
        if inside:
            t = line.strip()
            if t.startswith(")"):
                break
            if t.startswith('"') and t.endswith('",'):
                v = t[1:-2]
                v = v.replace("\\u005C", "\\").replace("\\u0022", '"').replace("\\u0024", "$")
                out.append(v)
    return out


def computed_set(root):
    _, blob, _ = mushaf(root)
    _, all_spans = spans(root)
    seen = []
    for sp in all_spans:
        j = "\u0001".join(words(sp))
        if j and j in blob:
            continue
        if sp not in seen:
            seen.append(sp)
    return seen


def _plant(root, name, text):
    """كاناري: نسخة من الشجرة فيها عطل مزروع في ملف واحد."""
    import shutil
    import tempfile
    d = tempfile.mkdtemp(prefix="qb-")
    for rel in (QURAN, TAFSIR, NO_BRACKETS):
        dst = os.path.join(d, rel)
        os.makedirs(os.path.dirname(dst), exist_ok=True)
        shutil.copyfile(os.path.join(root, rel), dst)
    p = os.path.join(d, TAFSIR)
    with io.open(p, encoding="utf-8") as f:
        cur = f.read()
    with io.open(p, "w", encoding="utf-8") as f:
        f.write(text(cur))
    return d


def selftest(root):
    ok = True
    base, bad0 = classify(root)
    print("BASE", base)

    # كاناري ١: قوس مش متوازن
    d = _plant(root, "unbalanced", lambda t: t.replace(CLOSE, "", 1))
    _, bad = classify(d)
    caught = any("متوازنة" in b for b in bad)
    print(("CANARY-OK   " if caught else "CANARY-MISSED ") + "unbalanced")
    ok = ok and caught

    # كاناري ٢: القايمة بتشيل قوس عن نص موجود في المصحف
    d = _plant(root, "strips-real-ayah", lambda t: t)
    with io.open(os.path.join(d, NO_BRACKETS), "a", encoding="utf-8") as f:
        f.write("999\tمزروع\tبِسۡمِ ٱللَّهِ ٱلرَّحۡمَٰنِ ٱلرَّحِيمِ\n")
    _, bad = classify(d)
    caught = any("نص موجود في المصحف" in b for b in bad)
    print(("CANARY-OK   " if caught else "CANARY-MISSED ") + "strips-a-real-ayah")
    ok = ok and caught

    # كاناري ٣: مقتطف أخد «…» جوه القوس نفسه ⇒ العدد بيغيّر، والفحص لازم يلقط فرق التغطية
    d = _plant(root, "ellipsis", lambda t: t.replace(OPEN, OPEN + ELLIPSIS, 1))
    num, bad = classify(d)
    changed = num["excerpts_with_ellipsis"] > base["excerpts_with_ellipsis"]
    print(("CANARY-OK   " if changed else "CANARY-MISSED ") + "ellipsis-detected (count moves %d -> %d)"
          % (base["excerpts_with_ellipsis"], num["excerpts_with_ellipsis"]))
    ok = ok and changed
    return 0 if ok else 4


def main():
    ap = argparse.ArgumentParser()
    ap.add_argument("--tree", default=".")
    ap.add_argument("--print", action="store_true")
    ap.add_argument("--check", action="store_true")
    ap.add_argument("--selftest", action="store_true")
    ap.add_argument("--emit", action="store_true")
    a = ap.parse_args()
    if a.selftest:
        return selftest(a.tree)
    if a.emit:
        n = emit(a.tree)
        print("QURAN_BRACKETS emitted=%d rows -> %s" % (n, ASSET))
        return 0
    if not (a.print or a.check):
        print(__doc__)
        return 3
    num, bad = classify(a.tree)
    for k in ("pairs", "whole_ayah", "portion", "not_in_mushaf",
              "cut_start_only", "cut_end_only", "cut_both", "needs_ellipsis", "excerpts",
              "excerpts_with_ellipsis", "negation", "listed"):
        print("%-22s %d" % (k, num[k]))
    if not a.check:
        return 0
    if bad:
        for b in bad[:8]:
            print("FAIL " + b)
        print("QURAN_BRACKETS FAIL")
        return 1
    print("QURAN_BRACKETS OK")
    return 0


if __name__ == "__main__":
    sys.exit(main())
