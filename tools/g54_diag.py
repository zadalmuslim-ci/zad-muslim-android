#!/usr/bin/env python3
# -*- coding: utf-8 -*-
"""g54_diag — تشخيص G54 على شجرة حقيقية: هل الكوربس ناقص فعلًا، ولا البوابة بتقارن غلط؟

الفرق اللي بيفرق بين الاتنين:
  · «مقفول»    = الملف اسمه في فهرس باك، بس الباك مقفول (مفتاحه مش في keys.bin)  ⇒ عيب مفاتيح/بناء
  · «امتداد»   = الكتالوج بيطلب data/x.js والباك فيه data/x.lzma (أو العكس)        ⇒ عيب تسمية/مسار
  · «مفقود»    = مش في الشجرة ولا في أي باك ولا في المانيفست                        ⇒ الكوربس ناقص فعلًا

الاستعمال:
    python3 tools/g54_diag.py .                 # الشجرة الحالية
    python3 tools/g54_diag.py . --tsv out.tsv   # نفس التقرير + كل ملف ناقص في TSV

مش بيعمل أي كتابة على الشجرة. بيقرا فقط.
"""
import argparse
import glob
import json
import os
import sys

HERE = os.path.dirname(os.path.abspath(__file__))
sys.path.insert(0, HERE)
import corpus_lz as C  # noqa: E402


def _manifest(root):
    """tools/MANIFEST_ALL.tsv: pack<TAB>path<TAB>bytes<TAB>sha256 — الحقيقة اللي الباكات المفروض فيها."""
    out = {}
    for p in glob.glob(os.path.join(root, "tools", "MANIFEST_ALL.tsv")) + \
             glob.glob(os.path.join(root, "**", "MANIFEST_ALL.tsv"), recursive=True):
        if "/build/" in p or not os.path.isfile(p):
            continue
        for ln in open(p, encoding="utf-8", errors="replace"):
            if ln.startswith("#") or not ln.strip():
                continue
            f = ln.rstrip("\n").split("\t")
            if len(f) >= 2:
                out.setdefault(f[1], []).append(f[0])
        break
    return out


def main():
    ap = argparse.ArgumentParser()
    ap.add_argument("root", nargs="?", default=".")
    ap.add_argument("--tsv", default=None)
    a = ap.parse_args()
    root = os.path.abspath(a.root)

    print("== الشجرة: %s" % root)
    src = C.Source(root)
    deks, dek_err = C.load_deks(root)
    print("== المفاتيح: %d في keys.bin%s" % (len(deks), (" — " + dek_err) if dek_err else ""))

    print("== الباكات (%d)" % len(src.packs))
    locked = []
    for z in src.packs:
        key = z.dek and "مفتوح" or ("مقفول: " + str(z.locked))
        print("  %-28s ver=%d مدخلات=%-5d %s" % (z.name, z.ver, len(z.files), key))
        if z.locked:
            locked.append(z)

    cat = C._cat_path(root)
    if not cat:
        print("!! مفيش oi_books.json — G54 غير مقيسة أصلًا")
        return 2
    books = [b for b in json.load(open(cat, encoding="utf-8")).get("books", []) if b.get("files")]
    total = sum(len(b["files"]) for b in books)
    print("== الكتالوج: %s · كتب بملفات=%d · ملفات=%d" % (os.path.relpath(cat, root), len(books), total))

    man = _manifest(root)
    print("== MANIFEST_ALL.tsv: %d مسار%s" % (len(man), "" if man else " (مش موجود — المقارنة اتخطّت)"))

    kinds = {}
    missing, dead = [], []
    for b in books:
        mk = C.marker_for(b.get("shape", ""), b.get("glob", ""))
        for f in b["files"]:
            txt, why = src.text(f)
            if txt is None:
                k = C._kind(why)
                kinds[k] = kinds.get(k, 0) + 1
                missing.append({"key": b["key"], "file": f, "kind": k, "why": why,
                                "in_manifest": ",".join(man.get(f, []))})
                continue
            if mk not in txt:
                dead.append({"key": b["key"], "file": f, "marker": mk, "head": txt[:80].replace("\n", " ")})

    print("== تصنيف الملفات الناقصة: " + (" · ".join("%s=%d" % (k, v) for k, v in sorted(kinds.items())) or "مفيش"))
    by_book = {}
    for m in missing:
        by_book.setdefault(m["key"], set()).add(m["kind"])
    print("== كتب ناقصة: %d" % len(by_book))
    for k in sorted(by_book)[:15]:
        print("   %-12s %s" % (k, "/".join(sorted(by_book[k]))))

    if man:
        inman = sum(1 for m in missing if m["in_manifest"])
        print("== من الناقص: اسمه في MANIFEST_ALL=%d · مش في المانيفست=%d" % (inman, len(missing) - inman))
        shown = 0
        for m in missing:
            if m["in_manifest"] and shown < 8:
                print("   %s -> %s" % (m["file"], m["in_manifest"]))
                shown += 1

    print("== ميت (ماركر مش موجود): %d" % len(dead))
    for d in dead[:12]:
        print("   %-10s %-34s ماركر=%s | أول ٨٠: %s" % (d["key"], d["file"], d["marker"], d["head"]))

    if locked:
        print("== باكات مقفولة: " + " · ".join("%s(%d مدخل)" % (z.name, len(z.files)) for z in locked))
        print("   أي مدخل جوّه باك مقفول بيطلع «غير متاح» حتى لو الملف موجود فعلًا — ده عيب مفاتيح مش كوربس.")

    if a.tsv:
        with open(a.tsv, "w", encoding="utf-8") as f:
            f.write("key\tfile\tkind\tin_manifest\twhy\n")
            for m in missing:
                f.write("%s\t%s\t%s\t%s\t%s\n" % (m["key"], m["file"], m["kind"], m["in_manifest"], m["why"]))
        print("== كتبت %d سطر في %s" % (len(missing), a.tsv))

    verdict = "ناقص فعلًا" if kinds.get("مفقود") else "مش ناقص — السبب مفاتيح/امتداد"
    print("== الحكم: %s (مفقود=%d · مقفول=%d · امتداد=%d)" % (
        verdict, kinds.get("مفقود", 0), kinds.get("مقفول", 0), kinds.get("امتداد", 0)))
    return 0


if __name__ == "__main__":
    sys.exit(main())
