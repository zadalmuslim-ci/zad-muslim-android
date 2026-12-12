#!/usr/bin/env python3
# -*- coding: utf-8 -*-
"""يولّد `tools/HIDDEN.tsv`: كل صف مخفي في `oi_books.json` بسببِه المكتوب، ومعاه دليل المحتوى.

**ليه الملف ده:** كوميت `1e3b072` («عرض ٦٢ كتاب فقط — إخفاء كل ما ليس له محتوى في
`vol/data/oi_lz`») خفى ٢٢٦ صف بقاعدة بتشوف **دليل محتوى واحد من دليلين**: النصوص اللي
على شكل `.js` تحت `vol/data/` بره `oi_lz` فاتحسبت «بلا محتوى» واتخفيت وهي مشحونة.
الملف ده بيحوّل «٢٢٦ مخفي» من رقم مجهول إلى صفوف بأسماء وأسباب.

`reason`:
  · `second-copy`   = `note` الصف بيقول «نسخة تانية من نفس الكتاب».
  · `rule-1e3b072`  = محتواه مشحون واتخفي بقاعدة `1e3b072` اللي بتشوف `oi_lz` بس (دين مسمّى).
  · `no-reason`     = مفيش محتوى ومفيش سبب مكتوب (صف فاضي: محتاج قرار أو حذف صف).
  · `alias`         = صف `alias` بيشاور على كتاب ظاهر (مش كتاب مستقل).

`content`: `yes` لو فيه ملف محتوى معلن في الصف موجود فعلًا في الشجرة — `oi_lz` بمجلداته
أو ملف `.js` تحت `vol/data/`. `no` = الصف فاضي فعلًا.

    python3 tools/gen_hidden.py [tree]        # بيكتب tools/HIDDEN.tsv
"""
import glob
import json
import os
import re
import sys

A = os.path.join("app", "src", "main", "assets")
OUT = os.path.join("tools", "HIDDEN.tsv")
SECOND = re.compile("نسخة تانية")


def shipped_volumes(root):
    d = os.path.join(root, A, "vol", "data", "oi_lz")
    return {os.path.basename(p) for p in glob.glob(os.path.join(d, "*.lzma"))
            if not p.endswith("_idx.lzma")}


def declared_content(root, book, shipped):
    """الملفات المعلنة في الصف والموجودة فعلًا. بيشوف الدليلين: `oi_lz` و`vol/data`."""
    assets = os.path.join(root, A)
    got = []
    for f in (book.get("files") or []):
        f = str(f)
        cands = [f, os.path.join("vol", "data", f)]
        if f.startswith("data/"):
            cands.append(os.path.join("vol", "data", f[5:]))
        for c in cands:
            if os.path.isfile(os.path.join(assets, c)):
                got.append(c)
                break
    n = int(book.get("n") or 0)
    parts = book.get("parts") or []
    if parts:
        for p in parts:
            k = p.split("|")[0].strip()
            if "%s01.lzma" % k in shipped:
                got.append(k + "01.lzma")
    else:
        for i in range(1, max(n, 1) + 1):
            k = "%s%02d.lzma" % (book.get("key"), i)
            if k in shipped:
                got.append(k)
    return got


def build(root):
    d = json.load(open(os.path.join(root, A, "oi_books.json"), encoding="utf-8"))
    shipped = shipped_volumes(root)
    rows = []
    for b in d["books"]:
        hidden = b.get("hidden") is True or str(b.get("hidden")) == "true"
        if not hidden:
            continue
        got = [] if b.get("alias") else declared_content(root, b, shipped)
        if b.get("alias"):
            reason, src = "alias", "alias→" + str(b.get("alias"))
        elif SECOND.search(str(b.get("note", ""))):
            reason, src = "second-copy", "note"
        elif got:
            reason, src = "rule-1e3b072", "commit 1e3b072: rule only checks oi_lz"
        else:
            reason, src = "no-reason", ""
        rows.append([str(b.get("key", "")), str(b.get("name", ""))[:70], reason, src,
                     "yes" if got else "no", ";".join(got[:4])])
    return rows


def main(root="."):
    rows = build(root)
    with open(os.path.join(root, OUT), "w", encoding="utf-8") as fh:
        fh.write("# سجل الصفوف المخفية في oi_books.json — يولّده tools/gen_hidden.py، "
                 "وبوابة G135 بتقارنه بالملف.\n")
        fh.write("# key\tname\treason\treason_source\tcontent\tcontent_files\n")
        for r in rows:
            fh.write("\t".join(r).rstrip("\t") + "\n")
    c = {}
    for r in rows:
        c[r[2]] = c.get(r[2], 0) + 1
    withc = sum(1 for r in rows if r[4] == "yes")
    print("HIDDEN.tsv · صفوف=%d · second-copy=%d · rule-1e3b072=%d · no-reason=%d · alias=%d · بمحتوى مشحون=%d"
          % (len(rows), c.get("second-copy", 0), c.get("rule-1e3b072", 0), c.get("no-reason", 0),
             c.get("alias", 0), withc))
    for r in rows:
        if r[4] == "yes":
            print("  محتوى مخفي: %s · %s · %s" % (r[0][:34], r[2], r[5][:60]))
    return rows


if __name__ == "__main__":
    main(sys.argv[1] if len(sys.argv) > 1 else ".")
