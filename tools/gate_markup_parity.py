#!/usr/bin/env python3
# -*- coding: utf-8 -*-
"""G366 — صفر أثر ترميز في المتن المشحون: الوسم يتشال والكلمة ما تتلمسش.

**السبب المقيس (2026-12-13، أمر main):** `x033` (النكت والعيون للماوردي) كان فيه قسم عنوانه «الفتح»
وفيه `<div dir="rtl" id="book-container">` جوّه المتن و`{{` حوالين آية. المصدر نفسه فيه ٤٬٤٣٩ سطر
بالوسم ده — تفريغ ويكي مصدر بيسيب وسوم HTML وأقواس قوالب. الوسم مش نص كتاب، ومكانه مش في المتن.

**القاعدة:** أي إعادة بناء بالباني لازم تعدّي بوابة التسوية: النص بعد شيل الوسوم = النص قبلها حرف
بحرف (الكلمة ما تتلمسش)، والمتن المشحون ما فيهوش أثر ترميز. البوابة دي بتقيس الشق التاني (الأثر في
المشحون)، والشق الأول بيتقاس وقت إعادة البناء (`tools/markup_parity.py --old X --new Y`).

  python3 tools/gate_markup_parity.py <tree>
  python3 tools/gate_markup_parity.py --canary
"""
import glob
import json
import lzma
import os
import sys

GID = "G366"
NAME = "صفر أثر ترميز في المتن المشحون"
A = os.path.join("app", "src", "main", "assets", "vol", "data", "oi_lz")
# أثر الترميز كما بيطلع من المصادر (مش أي `<` في نص عربي عادي)
MARKS = [b"<div", b"</div", b"<span", b"</span", b"{{", b"}}", b"#META#", b"PageV"]


def _volumes(root):
    # ملفات _idx.lzma فهارس مولّدة (مراجع صفحات ومصطلحات) مش متن كتاب، فـPageV فيها مرجع مش أثر ترميز.
    return sorted(p for p in glob.glob(os.path.join(root, A, "*.lzma")) if not p.endswith("_idx.lzma"))


def scan_file(path):
    """يرجّع قائمة (وسم, عدد) للأثر اللي في الملف — قراءة بايتات، مش JSON."""
    data = lzma.open(path, "rb").read()
    hits = []
    for m in MARKS:
        c = data.count(m)
        if c:
            hits.append((m.decode("ascii"), c))
    return hits


def gate_markup_parity(root="."):
    vols = _volumes(root)
    if not vols:
        return False, "مفيش مجلدات مشحونة في %s" % A
    bad = []
    for p in vols:
        try:
            hits = scan_file(p)
        except Exception as e:
            bad.append("%s: مش مقروء (%s)" % (os.path.basename(p), e.__class__.__name__))
            continue
        if hits:
            bad.append("%s: %s" % (os.path.basename(p), " · ".join("%s×%d" % (m, c) for m, c in hits)))
    if bad:
        return False, ("%d ملف فيه أثر ترميز من %d: %s"
                       % (len(bad), len(vols), " · ".join(bad[:6])))
    return True, "مجلدات=%d · صفر أثر ترميز (%s)" % (len(vols), " · ".join(m.decode() for m in MARKS))


def canary():
    """كاناري: ملف نضيف يعدّي، وملف فيه وسم لازم يفشل."""
    import tempfile
    d = tempfile.mkdtemp()
    os.makedirs(os.path.join(d, A), exist_ok=True)
    clean = b'DB.oi=window.DB.oi||{};DB.oi["k1"]=[["\xd8\xa8\xd8\xa7\xd8\xa8", "\xd9\x86\xd8\xb5"]];'
    dirty = clean[:-2] + b'<div dir="rtl"> \xd9\x86\xd8\xb5 {{ </div>]];'
    ok1 = ok2 = None
    p1 = os.path.join(d, A, "clean01.lzma")
    open(p1, "wb").write(lzma.compress(clean, format=lzma.FORMAT_ALONE))
    ok1, msg1 = gate_markup_parity(d)
    open(p1, "wb").write(lzma.compress(dirty, format=lzma.FORMAT_ALONE))
    ok2, msg2 = gate_markup_parity(d)
    print("canary clean: %s — %s" % ("PASS" if ok1 else "FAIL", msg1[:90]))
    print("canary dirty: %s — %s" % ("PASS" if ok2 else "FAIL", msg2[:90]))
    good = ok1 is True and ok2 is False
    print("CANARY %s" % ("OK" if good else "BROKEN"))
    return 0 if good else 1


def main(argv):
    if "--canary" in argv:
        return canary()
    root = [a for a in argv[1:] if not a.startswith("-")]
    ok, msg = gate_markup_parity(root[0] if root else ".")
    print("%s %s %s — %s" % (GID, "PASS" if ok else "FAIL", NAME, msg))
    return 0 if ok else 1


if __name__ == "__main__":
    sys.exit(main(sys.argv))
