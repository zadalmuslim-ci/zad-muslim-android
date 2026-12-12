#!/usr/bin/env python3
# -*- coding: utf-8 -*-
"""G135 — الصفوف المخفية مسجّلة ومفسّرة: كل صف `hidden` في `oi_books.json` له سطر في
`tools/HIDDEN.tsv` بسببه، ومفيش صف مخفي بمحتوى مشحون ومالوش سبب مكتوب.

**السبب المقيس (قرار main 2026-12-12):** كوميت `1e3b072` خفى ٢٢٦ صف بقاعدة بتشوف دليل
محتوى واحد (`vol/data/oi_lz`) وتسيب التاني (`vol/data/*.js`) — فنصوص شغالة اتخفيت،
والرقم فضل «٢٢٦ مخفي» بلا أسماء. القاعدة المعتمدة:
**أي بوابة بتقرر «فيه محتوى ولا لأ» لازم تبص على كل مسارات المحتوى.**

**القاعدة:**
  · كل صف `hidden` في الكتالوج لازم يظهر في `HIDDEN.tsv` بنفس المفتاح — الناقص = FAIL.
  · صف مخفي `content=yes` وسببه `no-reason` = FAIL: محتوى مشحون ومش معروض وبلا سبب.
  · `rule-1e3b072` سبب مسمّى مقبول (دين معروف بكوميته)، والبوابة بتطبعه بعدّاده لحد ما يتقفل.
  · `second-copy` مقبول لو `content=yes` (نصه هو نص التوأم).
  · `tools/HIDDEN.tsv` ملف مولّد: يتجدّد بـ`tools/gen_hidden.py`، ومفيش تعديل بالإيد.

    python3 tools/gate_hidden.py <tree>
"""
import os
import sys

GID = "G135"
NAME = "الصفوف المخفية مسجّلة ومفسّرة — صفر محتوى مشحون مخفي بلا سبب"
F = os.path.join("tools", "HIDDEN.tsv")
CAT = os.path.join("app", "src", "main", "assets", "oi_books.json")


def gate_hidden(root):
    import json
    cat = os.path.join(root, CAT)
    reg = os.path.join(root, F)
    if not os.path.isfile(cat):
        return False, "الكتالوج مش موجود: %s" % CAT
    if not os.path.isfile(reg):
        return False, "%s مش موجود — مفيش سجل للصفوف المخفية (شغّل tools/gen_hidden.py)" % F
    books = json.load(open(cat, encoding="utf-8"))["books"]
    hidden = [b for b in books
              if b.get("hidden") is True or str(b.get("hidden")) == "true"]
    rows = {}
    for line in open(reg, encoding="utf-8"):
        if not line.strip() or line.startswith("#"):
            continue
        c = line.rstrip("\n").split("\t")
        if len(c) < 5 or c[0] == "key":
            continue
        rows[c[0]] = {"reason": c[2], "content": c[4]}
    unregistered = [b.get("key", "") for b in hidden if b.get("key", "") not in rows]
    lost = [k for k, v in rows.items()
            if v["content"] == "yes" and v["reason"] == "no-reason"]
    stale = [k for k in rows if k not in {b.get("key", "") for b in hidden}]
    if unregistered:
        return False, "%d صف مخفي مش مسجّل في %s: %s" % (len(unregistered), F, " · ".join(unregistered[:6]))
    if lost:
        return False, ("%d صف مخفي بمحتوى مشحون وبلا سبب مكتوب: %s — "
                       "محتوى مشحون ومش معروض مش حالة مسموحة" % (len(lost), " · ".join(lost[:6])))
    if stale:
        return False, "%d سطر في %s لصف مش مخفي (السجل بايت): %s" % (len(stale), F, " · ".join(stale[:6]))
    withc = sum(1 for v in rows.values() if v["content"] == "yes")
    rule = sum(1 for v in rows.values() if v["reason"] == "rule-1e3b072")
    return True, "مخفي=%d · مسجّل=%d · بمحتوى=%d · rule-1e3b072=%d · صفر بلا سبب" % (
        len(hidden), len(rows), withc, rule)


def main(root="."):
    ok, msg = gate_hidden(root)
    print("%s %s %s — %s" % (GID, "PASS" if ok else "FAIL", NAME, msg))
    return 0 if ok else 1


if __name__ == "__main__":
    sys.exit(main(sys.argv[1] if len(sys.argv) > 1 else "."))
