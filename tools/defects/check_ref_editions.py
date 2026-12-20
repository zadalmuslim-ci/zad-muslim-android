#!/usr/bin/env python3
# -*- coding: utf-8 -*-
"""يفحص إن كل صف محسوم في VOLUME_ADJUDICATED عنده نسخة مرجعية طابقت 100%.

القاعدة (main 2026-12-12): الحسم يستند للنسخة المرجعية اللي طابقت 100%، مش للـid المعلن.
Exit: 0 = كله متحقق · 1 = فيه صفوف مستنية · 2 = الملف مش موجود (غير مقيس)
"""
import io
import sys

P = "tools/defects/VOLUME_ADJUDICATED.tsv"


def main():
    try:
        rows = [l.rstrip("\n").split("\t") for l in io.open(P, encoding="utf-8")
                if l.strip() and not l.startswith("#")]
    except IOError:
        print("N/A - الملف مش موجود: %s" % P)
        return 2
    head = rows[0]
    i = {c: n for n, c in enumerate(head)}
    body = rows[1:]
    ok = [r for r in body if r[i["ref_status"]] == "مطابق-100%"]
    part = [r for r in body if r[i["ref_status"]] == "جزئي"]
    pend = [r for r in body if r[i["ref_status"]] not in ("مطابق-100%", "جزئي")]
    print("صفوف محسومة=%d · مطابق-100%%=%d · جزئي=%d · مستني=%d"
          % (len(body), len(ok), len(part), len(pend)))
    for r in pend:
        print("  مستني: %s %s" % (r[i["book_key"]], r[i["file"]]))
    return 0 if not pend and not part else 1


if __name__ == "__main__":
    sys.exit(main())
