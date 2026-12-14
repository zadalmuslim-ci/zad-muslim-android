#!/usr/bin/env python3
# -*- coding: utf-8 -*-
"""يولّد `tools/PACK_KEYS.txt` من الكتالوج نفسه — مش من قايمة مكتوبة بيد.

القاعدة: المفتاح بيدخل لو **نصه في الشجرة** (ملف جزء في `vol/data/oi_lz` أو ملف في `files`)،
والمجموعة هي `cat` اللي الكتالوج بيحملها — نفس اللي القارئ بيعرض بيها. الترتيب: المجموعات
أبجديًا، والمفاتيح جوّه كل مجموعة أبجديًا، فالناتج حتمي وما بيتغيّرش بين تشغيلين.

    python3 tools/gen_pack_keys.py            # يكتب tools/PACK_KEYS.txt
    python3 tools/gen_pack_keys.py --check    # يفشل لو الملف على القرص مش مطابق للكتالوج
    python3 tools/gen_pack_keys.py --print    # يطبع بلا كتابة
"""
import argparse
import json
import os
import sys

ROOT = os.path.dirname(os.path.dirname(os.path.abspath(__file__)))
CAT = os.path.join(ROOT, "app", "src", "main", "assets", "oi_books.json")
VOL = os.path.join(ROOT, "app", "src", "main", "assets", "vol")
ASSETS = os.path.join(ROOT, "app", "src", "main", "assets")
LZ = os.path.join(VOL, "data", "oi_lz")
OUT = os.path.join(ROOT, "tools", "PACK_KEYS.txt")


def has_text(book):
    key = book.get("key") or ""
    if not key:
        return False
    for suf in ("01.lzma", ".lzma"):
        if os.path.isfile(os.path.join(LZ, key + suf)):
            return True
    for f in (book.get("files") or []):
        for base in (VOL, ASSETS):
            if os.path.isfile(os.path.join(base, f)):
                return True
    return False


def build():
    books = json.load(open(CAT, encoding="utf-8")).get("books") or []
    groups = {}
    for b in books:
        if not has_text(b):
            continue
        g = (b.get("cat") or "other").strip() or "other"
        groups.setdefault(g, set()).add(b["key"])
    lines = ["# keys generated from the catalogue app/src/main/assets/oi_books.json - "
             "%d keys in %d groups. Never hand-written; run tools/gen_pack_keys.py." %
             (sum(len(v) for v in groups.values()), len(groups))]
    for g in sorted(groups):
        lines.append("[%s]" % g)
        lines.extend(sorted(groups[g]))
    return "\n".join(lines) + "\n", groups


def main():
    ap = argparse.ArgumentParser()
    ap.add_argument("--check", action="store_true", help="يفشل لو الملف على القرص مش مطابق")
    ap.add_argument("--print", dest="show", action="store_true", help="يطبع بلا كتابة")
    a = ap.parse_args()
    text, groups = build()
    n = sum(len(v) for v in groups.values())
    if a.show:
        sys.stdout.write(text)
        return 0
    if a.check:
        if not os.path.isfile(OUT):
            print("PACK_KEYS.txt مش موجود — ولّده بـtools/gen_pack_keys.py")
            return 1
        cur = open(OUT, encoding="utf-8").read()
        if cur == text:
            print("PACK_KEYS.txt مطابق للكتالوج — %d مفتاحًا في %d مجموعة" % (n, len(groups)))
            return 0
        curk = {l.strip() for l in cur.splitlines() if l.strip() and not l.startswith(("#", "["))}
        newk = {l for v in groups.values() for l in v}
        miss = sorted(newk - curk)
        extra = sorted(curk - newk)
        print("PACK_KEYS.txt مش مطابق: ناقص %d · زايد %d" % (len(miss), len(extra)))
        if miss:
            print("  ناقص: " + " · ".join(miss[:12]))
        if extra:
            print("  زايد: " + " · ".join(extra[:12]))
        return 1
    open(OUT, "w", encoding="utf-8").write(text)
    print("اتكتب PACK_KEYS.txt — %d مفتاحًا في %d مجموعة" % (n, len(groups)))
    for g in sorted(groups):
        print("   [%s] %d" % (g, len(groups[g])))
    return 0


if __name__ == "__main__":
    sys.exit(main())
