#!/usr/bin/env python3
# -*- coding: utf-8 -*-
"""جرد كتالوج المكتبة — رقم مقيس من الشجرة نفسها، بلا كوربس وبلا تخمين.

المصدر الوحيد: `app/src/main/assets/oi_books.json` (الكتالوج المشحون). بيطلع:
  · عدد الكتب والتصنيفات والأجزاء **المعلنة** لكل كتاب (`n`).
  · `tools/OI_CATALOGUE_BASELINE.tsv` — الأساس اللي بوابة الأقسام بتقارن بيه.

**اللي مش بيقيسه:** عدد الأقسام ومتنها — دي جوّه كوربس مش في الشجرة (قرار main 2026-12-14:
«مش مقيس» تتطبع، والبناء يمشي).

الاستخدام: python3 tools/oi_catalogue_inventory.py [ROOT] [--write-baseline]
"""
import io
import json
import os
import sys

BOOKS = "app/src/main/assets/oi_books.json"
BASELINE = "tools/OI_CATALOGUE_BASELINE.tsv"


def load(root):
    with io.open(os.path.join(root, BOOKS), encoding="utf-8") as f:
        d = json.load(f)
    books = d["books"] if isinstance(d, dict) and "books" in d else d
    out = []
    for b in books:
        key = (b.get("key") or "").strip()
        if not key:
            continue
        out.append({
            "key": key,
            "cat": (b.get("cat") or "").strip(),
            "name": (b.get("name") or "").strip(),
            "volumes": int(b.get("n") or 0),
            "src": (b.get("src") or "").strip(),
            "flag": (b.get("flag") or "").strip(),
        })
    out.sort(key=lambda x: x["key"])
    return out


def main(argv):
    root = "."
    write_baseline = "--write-baseline" in argv
    for a in argv[1:]:
        if not a.startswith("-"):
            root = a
    books = load(root)
    cats = {}
    for b in books:
        cats[b["cat"]] = cats.get(b["cat"], 0) + 1
    vols = sum(b["volumes"] for b in books)
    multi = sum(1 for b in books if b["volumes"] > 1)
    print("OI CATALOGUE: %d books · %d categories · %d declared volumes · %d multi-volume"
          % (len(books), len(cats), vols, multi))
    for c, n in sorted(cats.items(), key=lambda kv: (-kv[1], kv[0])):
        print("  %-10s %d" % (c, n))
    print("SECTIONS: NOT MEASURED — the corpus pack is not in the tree (see tools/gate_oi_sections.py)")

    if write_baseline:
        p = os.path.join(root, BASELINE)
        with io.open(p, "w", encoding="utf-8") as f:
            f.write("# book\tcategory\tdeclared_volumes\tsource\n")
            f.write("# measured from %s — %d books · %d declared volumes\n" % (BOOKS, len(books), vols))
            for b in books:
                f.write("%s\t%s\t%d\t%s\n" % (b["key"], b["cat"], b["volumes"], b["src"]))
        print("WROTE " + p)
    return 0


if __name__ == "__main__":
    sys.exit(main(sys.argv))
