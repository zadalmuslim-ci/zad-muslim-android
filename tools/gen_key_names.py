#!/usr/bin/env python3
# -*- coding: utf-8 -*-
"""gen_key_names.py — جدول key → اسم الكتاب، ومصدر كل اسم، وأي تعارض بين المصادر.

ليه: المفاتيح مش أسماء. `sirk` اتسمّى «السيرة النبوية لابن كثير» في `CATALOGUE_354.tsv`
و«البداية والنهاية» في `oi_books.json` — ونصه الفعلي البداية والنهاية كاملة (١٢٬٨٥٤٬٨٥٧ حرفًا،
مقدمة ابن كثير). التعارض ده اللي خلّى قرار حذف يمس كتاب تاني. الجدول بيعرض التعارض بدل ما يخفيه.

المصادر: `app/src/main/assets/oi_books.json` (اللي التطبيق بيقراه) و`tools/CATALOGUE_354.tsv`.
عمود `conflict` = المصدرين مختلفين. عمود `content` = tree (ملف في الشجرة) · pack (جوّه حزمة) · absent.

    python3 tools/gen_key_names.py [--tree .] [--out tools/KEY_NAMES.tsv]
"""
import argparse
import glob
import json
import os
import re
import sys


def main():
    ap = argparse.ArgumentParser()
    ap.add_argument("--tree", default=".")
    ap.add_argument("--out", default="tools/KEY_NAMES.tsv")
    a = ap.parse_args()
    tree = os.path.abspath(a.tree)

    books, cat = {}, {}
    bp = os.path.join(tree, "app/src/main/assets/oi_books.json")
    if os.path.isfile(bp):
        data = json.load(open(bp, encoding="utf-8"))

        def walk(o):
            if isinstance(o, dict):
                if "key" in o and "name" in o:
                    books.setdefault(o["key"], o["name"])
                for v in o.values():
                    walk(v)
            elif isinstance(o, list):
                for v in o:
                    walk(v)
        walk(data)

    cp = os.path.join(tree, "tools/CATALOGUE_354.tsv")
    if os.path.isfile(cp):
        for line in open(cp, encoding="utf-8"):
            if not line.strip() or line.startswith("#") or line.startswith("id\t"):
                continue
            p = line.split("\t")
            if len(p) >= 2:
                cat.setdefault(p[0].strip(), p[1].strip())

    known = sorted(set(books) | set(cat), key=len, reverse=True)

    def key_of(basename):
        """أطول مفتاح معروف هو بادئة لاسم الملف — المفاتيح معروفة من الكتالوج، مش تخمين بـregex.
        `bk11001.lzma` ⇒ `bk110` + مجلد 01، و`bid01.js` ⇒ `bid` + 01."""
        stem = re.sub(r"\.(lzma|js|json)$", "", basename)
        stem = re.sub(r"_idx$", "", stem)
        for k in known:
            if stem == k or stem.startswith(k):
                return k
        return None

    shipped = set()
    for p in glob.glob(os.path.join(tree, "app/src/main/assets/vol/data/**/*"), recursive=True):
        k = key_of(os.path.basename(p))
        if k:
            shipped.add(k)

    packs = {}
    sys.path.insert(0, os.path.join(tree, "tools"))
    try:
        from zpk_unpack import Zpk
        for p in sorted(glob.glob(os.path.join(tree, "app/src/main/assets/*.pack"))):
            try:
                for name in Zpk(p).files:
                    k = key_of(os.path.basename(name))
                    if k:
                        packs.setdefault(k, os.path.basename(p))
            except Exception:
                continue
    except Exception:
        pass

    keys = sorted(set(books) | set(cat))
    out = os.path.join(tree, a.out)
    conflicts = 0
    with open(out, "w", encoding="utf-8") as fh:
        fh.write("# key\tname\tname_source\tname_other\tother_source\tconflict\tcontent\tshipped_in\n")
        fh.write("# مولَّد بـtools/gen_key_names.py — متعدّلش بالإيد. name = الاسم اللي التطبيق بيقراه (oi_books) لو موجود.\n")
        fh.write("# conflict=YES يعني المصدرين بيسموا نفس المفتاح اسمين مختلفين — القرار وقتها للنص مش للاسم.\n")
        for k in keys:
            n1, n2 = books.get(k), cat.get(k)
            if n1 and n2:
                name, src, other, osrc = n1, "oi_books.json", n2, "CATALOGUE_354.tsv"
                conflict = "YES" if n1.strip() != n2.strip() else ""
            elif n1:
                name, src, other, osrc, conflict = n1, "oi_books.json", "", "", ""
            else:
                name, src, other, osrc, conflict = n2, "CATALOGUE_354.tsv", "", "", ""
            if conflict:
                conflicts += 1
            if k in shipped:
                content, where = "tree", "app/src/main/assets/vol/data"
            elif k in packs:
                content, where = "pack", packs[k]
            else:
                content, where = "absent", "-"
            fh.write("\t".join([k, name.replace("\t", " "), src, other.replace("\t", " "), osrc,
                                conflict, content, where]) + "\n")
    print("WROTE %s (%d keys · %d conflicts)" % (out, len(keys), conflicts))


if __name__ == "__main__":
    main()
