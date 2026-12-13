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


def _visible_volumes(root):
    """المتن اللي المستخدم بيقراه: الملفات المعلنة في صفوف ظاهرة بس.

    2026-12-13 (قرار main): «بوابة على ملف محدش بيشوفه بتعلّم الناس تتجاهل البوابة» — والمخفي
    ما يتنسيش: بيتعدّ ويتطبع كـ`hidden_markup=N` في نفس السطر، مش بيسقّط البوابة ومش بيتخبّى.
    ملفات `_idx.lzma` فهارس مولّدة (مراجع صفحات ومصطلحات) مش متن كتاب.
    """
    cat = os.path.join(root, "app", "src", "main", "assets", "oi_books.json")
    books = json.load(open(cat, encoding="utf-8"))["books"]
    vis, hid = set(), set()
    for b in books:
        if b.get("alias") or (b.get("src") or "oi").lower() == "direct":
            continue
        parts = b.get("parts") or []
        n = int(b.get("n") or 1)
        if parts:
            names = ["%s01.lzma" % p.split("|")[0].strip() for p in parts]
        else:
            names = ["%s%s.lzma" % (b.get("key"), "0%d" % i if i < 10 else str(i)) for i in range(1, n + 1)]
        hidden = b.get("hidden") is True or str(b.get("hidden")) == "true"
        for nm in names:
            p = os.path.join(root, A, nm)
            if os.path.isfile(p):
                (hid if hidden else vis).add(p)
    return sorted(vis), sorted(hid - vis)


def _volumes(root):
    # كل الملفات (للأداة المستقلة) — البوابة تستعمل _visible_volumes.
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
    vols, hidden = _visible_volumes(root)
    if not vols:
        return False, "مفيش مجلدات معلنة في صفوف ظاهرة تحت %s" % A
    bad = []
    for p in vols:
        try:
            hits = scan_file(p)
        except Exception as e:
            bad.append("%s: مش مقروء (%s)" % (os.path.basename(p), e.__class__.__name__))
            continue
        if hits:
            bad.append("%s: %s" % (os.path.basename(p), " · ".join("%s×%d" % (m, c) for m, c in hits)))
    # دَين المخفي: بيتعدّ ويتطبع، مش بيسقّط البوابة ومش بيتنسى.
    hidden_bad = []
    for p in hidden:
        try:
            if scan_file(p):
                hidden_bad.append(os.path.basename(p))
        except Exception:
            pass
    tail = " · hidden_markup=%d من %d" % (len(hidden_bad), len(hidden))
    if hidden_bad:
        tail += " (" + " · ".join(hidden_bad[:5]) + ")"
    if bad:
        return False, ("%d ملف ظاهر فيه أثر ترميز من %d%s: %s"
                       % (len(bad), len(vols), tail, " · ".join(bad[:6])))
    return True, "مجلدات ظاهرة=%d · صفر أثر ترميز (%s)%s" % (
        len(vols), " · ".join(m.decode() for m in MARKS), tail)


def canary():
    """كاناري: ملف نضيف يعدّي، وملف فيه وسم لازم يفشل."""
    import tempfile
    d = tempfile.mkdtemp()
    os.makedirs(os.path.join(d, A), exist_ok=True)
    cat = os.path.join(d, "app", "src", "main", "assets", "oi_books.json")
    json.dump({"books": [{"key": "clean", "cat": "sira", "name": "كاناري", "n": 1, "src": "oi"}]},
              open(cat, "w", encoding="utf-8"), ensure_ascii=False)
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
