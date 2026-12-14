#!/usr/bin/env python3
# -*- coding: utf-8 -*-
"""G165 — صفر عنوان قسم رقم صفحة فوق الأساس المسجّل.

السبب المقيس (2026-12-12): x058 (التوحيد لابن خزيمة) 595 عنوانًا من 734 هي «ص: 44]».
والشجرة كلها: 7,179 عنوانًا في 9 كتب ظاهرة، في شكلين:
  form_a «ص: N]»  6,819 في 6 كتب   ·  form_b «[ص: N]»  360 في 3 كتب (ojv 356 · ojc 3 · bagh 1)
التعبير النمطي على النص بيسيب شكل وياخد التاني، فالعدّ هنا بتحليل JSON للأقسام.

القاعدة: العدّاد على المجلدات الظاهرة بس، وبينزل على PAGE_TITLES_BASELINE.tsv:
  · كتاب مش في الأساس وعدّاده > 0 ⇒ FAIL (عيب جديد).
  · كتاب عدّاده أكتر من أساسه ⇒ FAIL (العيب زاد).
  · أقل أو غايب ⇒ PASS (تحسين، ويُحدَّث الأساس بأمر صريح).

    python3 tools/gate_page_titles.py <tree>                    # فحص
    python3 tools/gate_page_titles.py <tree>    # البوابة بتقرا الأساس المتتبَّع؛ مفيش مفتاح بيكتبه

الأساس بيتولّد مش بيتكتب بالإيد. --write-baseline بيرفض يكتب لو أي كتاب زاد عدّاده
الأساس ملف متتبَّع في git، بيتغيّر بكوميت مراجَع — مفيش مفتاح بيكتبه من جوه البوابة.
"""
import json
import lzma
import os
import re
import sys

GID = "G165"
NAME = "صفر عنوان قسم رقم صفحة فوق الأساس المسجّل"
A = os.path.join("app", "src", "main", "assets")
OI = os.path.join(A, "vol", "data", "oi_lz")
CAT = os.path.join(A, "oi_books.json")
BASE = os.path.join("tools", "defects", "PAGE_TITLES_BASELINE.tsv")

FORM_A = re.compile(r"^ص:\s*\d+\]?$")
FORM_B = re.compile(r"^\[\s*ص\s*:\s*\d+\s*\]$")
FORM_C = [re.compile(r"^PageV\d+P\d+$"), re.compile(r"^p\.?\s*\d+$"),
          re.compile(r"^—\s*\d+\s*—$")]


def _files(b):
    n = int(b.get("n") or 0)
    parts = b.get("parts") or []
    if b.get("src") == "direct":
        return []
    if parts:
        return ["%s01.lzma" % p.split("|")[0].strip() for p in parts]
    return ["%s%s.lzma" % (b.get("key"), "0%d" % i if i < 10 else str(i))
            for i in range(1, max(n, 1) + 1)]


def _payload(path):
    """مصفوفة الأقسام كـJSON — نفس ما بيقراه التطبيق، مش تعبير نمطي على النص."""
    try:
        raw = lzma.open(path, "rt", encoding="utf-8", errors="replace").read()
    except Exception:
        return None
    i = raw.find("=[")
    j = raw.rfind("]")
    if i < 0 or j <= i:
        return None
    try:
        return json.loads(raw[i + 1:j + 1])
    except ValueError:
        return None


def _baseline(root):
    out = {}
    p = os.path.join(root, BASE)
    if not os.path.isfile(p):
        return out
    for line in open(p, encoding="utf-8"):
        if not line.strip() or line.startswith("#") or line.startswith("book_key"):
            continue
        c = line.rstrip("\n").split("\t")
        if len(c) >= 2:
            try:
                out[c[0]] = int(c[1])
            except ValueError:
                pass
    return out


def _write_baseline(root, counts, base):
    p = os.path.join(root, BASE)
    with open(p, "w", encoding="utf-8") as w:
        w.write("# أساس G165 — متولّد بـ--write-baseline · مش مكتوب بالإيد\n")
        w.write("# البوابة بتحمر لو ظهر كتاب جديد أو العدد زاد · والنقص تحسين مسموح\n")
        w.write("book_key\tpage_titles\n")
        for k in sorted(counts):
            w.write("%s\t%d\n" % (k, counts[k]))
    return p


def _count_book(root, b):
    n = 0
    for f in _files(b):
        arr = _payload(os.path.join(root, OI, f))
        if not arr:
            continue
        for t in arr:
            if not isinstance(t, list) or not t:
                continue
            s = str(t[0]).strip()
            if FORM_A.match(s) or FORM_B.match(s) or any(rx.match(s) for rx in FORM_C):
                n += 1
    return n


def gate_page_titles(root):
    cat = os.path.join(root, CAT)
    if not os.path.isfile(cat):
        return False, "الكتالوج مش موجود: %s" % CAT
    base = _baseline(root)
    books = json.load(open(cat, encoding="utf-8"))["books"]
    vis = [b for b in books
           if not b.get("alias") and not (b.get("hidden") is True or str(b.get("hidden")) == "true")]
    counts = {}
    read_books = 0
    for b in vis:
        if any(_payload(os.path.join(root, OI, f)) for f in _files(b)):
            read_books += 1
        n = _count_book(root, b)
        if n:
            counts[str(b.get("key", ""))] = n
    if read_books == 0:
        # 2026-12-13 (قرار محمد/main): N/A مش نجاح — غياب المدخل = MISSING = FAIL.
        return False, ("MISSING: مفيش ولا جزء مقروء من %d كتاب في الكتالوج — العناوين مش مقاسة" % len(vis))
    bad = []
    for k, n in sorted(counts.items()):
        if k not in base:
            bad.append("%s: جديد بـ%d عنوان" % (k, n))
        elif n > base[k]:
            bad.append("%s: %d > الأساس %d" % (k, n, base[k]))
    if bad:
        return False, "%d كتاب فوق الأساس: %s" % (len(bad), " · ".join(bad[:6]))
    return True, "كتب فيها عناوين صفحات=%d · مجموع=%d · الأساس=%d · صفر زيادة" % (
        len(counts), sum(counts.values()), sum(base.values()))


def main(argv=None):
    argv = list(argv if argv is not None else sys.argv[1:])
    root = "."
    for a in argv:
        if not a.startswith("-"):
            root = a
            break
    ok, msg = gate_page_titles(root)
    print("%s %s %s — %s" % (GID, "PASS" if ok else "FAIL", NAME, msg))
    # 2026-12-14 (أمر main): `--write-baseline` و`--force` اتشالوا. `--force` كان بيسمح بكتابة الأساس
    # على شجرة **فيها العيب** — أسوأ حالة في العيلة. الأساس ملف متتبَّع في git بيتغيّر بكوميت مراجَع.
    return 0 if ok else 1
    base = _baseline(root)
    counts = {}
    books = json.load(open(os.path.join(root, CAT), encoding="utf-8"))["books"]
    for b in books:
        if b.get("alias") or b.get("hidden") is True or str(b.get("hidden")) == "true":
            continue
        n = _count_book(root, b)
        if n:
            counts[str(b.get("key", ""))] = n
    grew = [(k, base.get(k, 0), n) for k, n in sorted(counts.items()) if n > base.get(k, 0)]
    if grew and "--force" not in argv:
        print("مرفوض: %d كتاب زاد عدّاده — الأساس مش بياخد عيب جديد. استخدم --force لو الزيادة مقصودة" % len(grew))
        for k, o, n in grew:
            print("  %s: %d <- %d" % (k, o, n))
        return 1
    p = _write_baseline(root, counts, base)
    dropped = sorted(set(base) - set(counts))
    print("كتبت الأساس: %d كتاب · مجموع %d · نزل من الأساس: %s"
          % (len(counts), sum(counts.values()), ", ".join(dropped) if dropped else "لا شيء"))
    return 0


if __name__ == "__main__":
    sys.exit(main())
