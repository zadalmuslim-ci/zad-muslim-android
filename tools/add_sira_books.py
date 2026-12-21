#!/usr/bin/env python3
# -*- coding: utf-8 -*-
"""يضيف كتب السير الشعبية الكاملة إلى كتالوج المكتبة app/src/main/assets/oi_books.json.

الكتاب الجديد «folk_sira» مجموعة (shape=group): كل جزء له مفتاحه وملفه
(data/oi_lz/<part>01.lzma) و DB.oi["<part>1"] — نفس شكل folk_epics الذي يثبته
FolkEpicsResolverTest. الكتاب منفصل عن folk_epics حتى لا تختلط النصوص الكاملة
بالتعريفات المكتوبة الموجودة فيه.

idempotent: تشغيله مرتين لا يضيف شيئًا. يطبع ملخصًا قبل/بعد، ويفشل إن كان
الكتاب موجودًا بشكل مختلف.

    python3 tools/add_sira_books.py [--tree DIR] [--check]
"""
import argparse
import json
import os
import sys

PARTS = [
    ("oir_hilal", "سيرة بني هلال"),
    ("oir_tabacina", "سيرة الملوك التَّبَاعِنَة"),
]
KEY = "folk_sira"
BOOK = {
    "key": KEY,
    "cat": "sira",
    "name": "السير الشعبية — النصوص الكاملة",
    "note": "سيرتان كاملتان بترخيص مفتوح (شوقي عبد الحكيم، طبعة هنداوي، عبر OpenITI/RELEASE@cfc4157a — لا يوجد بيان رخصة في المصدر)",
    "n": len(PARTS),
    "src": "oi",
    "shape": "group",
    "lic": "NO_SOURCE_LICENSE",
    "parts": ["%s|%s" % (k, n) for k, n in PARTS],
    "aka": ["السيرة الهلالية", "تغريبة بني هلال", "سيرة الملوك التباعنة", "التباعنة"],
}


def main(argv):
    ap = argparse.ArgumentParser()
    ap.add_argument("--tree", default=os.path.dirname(os.path.dirname(os.path.abspath(__file__))))
    ap.add_argument("--check", action="store_true", help="only report, write nothing")
    a = ap.parse_args(argv)
    path = os.path.join(a.tree, "app", "src", "main", "assets", "oi_books.json")
    with open(path, encoding="utf-8") as f:
        cat = json.load(f)
    books = cat["books"]
    have = [b for b in books if b.get("key") == KEY]
    print("books before:", len(books))
    if have:
        if have[0] == BOOK:
            print("already added, nothing to do")
            return 0
        print("ERROR: a different entry already uses key %r: %r" % (KEY, have[0]))
        return 1
    if a.check:
        print("would add:", KEY, "with", len(PARTS), "parts")
        return 0
    books.append(BOOK)
    tmp = path + ".tmp"
    with open(tmp, "w", encoding="utf-8") as f:
        json.dump(cat, f, ensure_ascii=False, separators=(",", ":"))
    os.replace(tmp, path)
    print("books after:", len(books))
    print("added:", KEY, [p for p in BOOK["parts"]])
    return 0


if __name__ == "__main__":
    sys.exit(main(sys.argv[1:]))
