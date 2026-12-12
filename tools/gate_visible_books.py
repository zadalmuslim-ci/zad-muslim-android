#!/usr/bin/env python3
# -*- coding: utf-8 -*-
"""G139: صف كتاب ظاهر لازم يفتح — له محتوى على القرص فعلًا.

العيب اللي البوابة دي اتولدت منه (2026-12-12): `bagh` (تفسير البغوي) صفّه ظاهر في
`oi_books.json` و`files` بتاعه فاضي و`src="direct"`، و`OiLib.needsPack` بترجّع false لما
`paths` فاضية — فالكتاب بيبان في المكتبة ويفتح فاضي، ومجلده `bagh01.lzma` مشحون ومش مربوط.

الناموس: لكل صف **ظاهر** لازم مسار محتوى واحد على الأقل **موجود على القرص**:
  * `src == "direct"` ⇒ كل مدخل في `files` لازم يكون موجود تحت assets (و`files` مش فاضية).
  * غير كده ⇒ لازم يكون فيه `data/oi_lz/<key>*.lzma` على القرص.
الإجماليات (عدد الصفوف، عدد المخفي) **تقرير**، مش شرط فشل — قاعدة القياس.

الاستخدام: python3 tools/gate_visible_books.py <tree>
"""
import glob
import json
import os
import sys

BOOKS = os.path.join("app", "src", "main", "assets", "oi_books.json")
LZ = os.path.join("app", "src", "main", "assets", "vol", "data", "oi_lz")
EXEMPT = os.path.join("tools", "VISIBLE_BOOKS_EXEMPT.tsv")


def load_exempt(root):
    p = os.path.join(root, EXEMPT)
    out = {}
    if os.path.isfile(p):
        for i, l in enumerate(open(p, encoding="utf-8")):
            if i == 0 or l.startswith("#") or not l.strip():
                continue
            parts = l.rstrip("\n").split("\t")
            if parts and parts[0]:
                out[parts[0]] = parts[1] if len(parts) > 1 else ""
    return out


def run(root):
    bp = os.path.join(root, BOOKS)
    if not os.path.isfile(bp):
        return False, "oi_books.json مش موجود — البوابة مش قادرة تقيس"
    try:
        data = json.load(open(bp, encoding="utf-8"))
    except Exception as e:  # noqa: BLE001
        return False, "oi_books.json مش مقروء: %s" % e
    books = data.get("books") if isinstance(data, dict) else None
    if not isinstance(books, list) or not books:
        return False, "مفيش صفوف كتب — صفر مقيس"
    lz = sorted(os.path.basename(p)[:-5] for p in glob.glob(os.path.join(root, LZ, "*.lzma")))
    exempt = load_exempt(root)
    assets = os.path.join(root, "app", "src", "main", "assets")
    visible = [b for b in books if not b.get("hidden")]
    bad = []
    for b in visible:
        key = b.get("key") or "?"
        if key in exempt:
            continue
        files = b.get("files") or []
        if b.get("src") == "direct":
            if not files:
                bad.append("%s (direct بلا files)" % key)
                continue
            missing = [f for f in files if not os.path.isfile(os.path.join(assets, f))]
            if missing:
                bad.append("%s (ملف مش موجود: %s)" % (key, missing[0]))
        elif not any(f.startswith(key) for f in lz):
            bad.append("%s (مفيش %s*.lzma)" % (key, key))
    head = "صفوف=%d (تقرير) · ظاهر=%d (تقرير) · مستثنى=%d (تقرير) · ظاهر_بلا_محتوى=%d" % (
        len(books), len(visible), len(exempt), len(bad))
    if bad:
        return False, head + " || " + " · ".join(bad[:8]) + (" · ...+%d" % (len(bad) - 8) if len(bad) > 8 else "")
    return True, head


if __name__ == "__main__":
    root = sys.argv[1] if len(sys.argv) > 1 else "."
    ok, msg = run(root)
    print("%s %s" % ("PASS" if ok else "FAIL", msg))
    sys.exit(0 if ok else 1)
