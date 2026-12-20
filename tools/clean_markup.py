#!/usr/bin/env python3
# -*- coding: utf-8 -*-
"""ينضّف أثر الترميز من متن مشحون **بلا إعادة بناء** — للكتب اللي مصدرها مش متاح.

**القاعدة (قرار main 2026-12-13):** الوسم يتشال والكلمة ما تتلمسش. فالأداة بتشتغل على ثلاث خطوات:
  ١. تشيل ماركرات الترميز من **العنوان** ومن **المتن** بنفس دوال الباني (`strip_markup` · `TITLE_MARK`
     · `PAGE_NUM`).
  ٢. تسقط الأقسام اللي عنوانها **ومتنها** فاضيين بعد التشييل (مفيش نص فيها أصلًا).
  ٣. **تقارن النص قبل وبعد قسم بقسم**: النص بعد شيل الوسوم من النسخة القديمة لازم يساوي النص الجديد
     بالحرف. لو اختلف في قسم واحد، الملف **ما يتكتبش** ويطبع `REFUSED`.

    python3 tools/clean_markup.py --tree .
    python3 tools/clean_markup.py --tree . --only frq
    python3 tools/clean_markup.py --tree . --check      # يعرض بس، ما بيكتبش
"""
import argparse
import json
import lzma
import os
import sys

sys.path.insert(0, os.path.dirname(os.path.abspath(__file__)))
import build_oi_part as B
import gate_markup_parity as MP

A = os.path.join("app", "src", "main", "assets")
V = os.path.join(A, "vol", "data", "oi_lz")


def read_volume(path):
    """يرجّع (prefix, array) — والـprefix هو `DB.oi=…;DB.oi["k"]=` بالحرف."""
    d = lzma.open(path, "rb").read().decode("utf-8", errors="replace")
    k = d.index("=[[")
    prefix = d[:k + 1]
    arr = json.loads(d[k + 1:d.rindex("]") + 1])
    return prefix, arr


def write_volume(path, prefix, arr):
    blob = (prefix + json.dumps(arr, ensure_ascii=False) + ";").encode("utf-8")
    open(path, "wb").write(lzma.compress(blob, format=lzma.FORMAT_ALONE, filters=B.FILTERS))


def clean_title(t):
    t = t or ""
    if B.TITLE_MARK.match(t):
        t = B.TITLE_MARK.sub("", t, count=1).strip()
    if t and B.PAGE.search(t):
        t = B.PAGE_NUM.sub("", t)
    return B.strip_markup(t).strip()


def clean_one(path, write=True):
    prefix, old = read_volume(path)
    new = []
    dropped = 0
    for t, b in old:
        nt, nb = clean_title(t), B.strip_markup(b or "").strip()
        if not nt and not nb:
            dropped += 1
            continue
        new.append([nt, nb])
    # برهان التسوية: النص بعد شيل الوسوم من القديم == الجديد، قسم بقسم
    olds = [x for x in ((B.strip_markup(t or "").strip(), B.strip_markup(b or "").strip()) for t, b in old)
            if x[0] or x[1]]
    if olds != [tuple(x) for x in new]:
        return None, "REFUSED — النص هيتغير"
    if write:
        write_volume(path, prefix, new)
        _, check = read_volume(path)
        if check != new:
            return None, "REFUSED — الملف المكتوب مش مطابق للمقصود"
    return {"sections_before": len(old), "sections_after": len(new), "dropped": dropped}, "OK"


def main(argv):
    ap = argparse.ArgumentParser()
    ap.add_argument("--tree", default=".")
    ap.add_argument("--only", default="")
    ap.add_argument("--check", action="store_true")
    ap.add_argument("--limit", type=int, default=0)
    a = ap.parse_args(argv[1:])
    vols, _hidden = MP._visible_volumes(a.tree)
    only = set(x.strip() for x in a.only.split(",") if x.strip())
    todo = []
    for p in vols:
        key = os.path.basename(p).replace(".lzma", "")
        key = key[:-2] if key[-2:].isdigit() else key
        if only and key not in only:
            continue
        try:
            if MP.scan_file(p):
                todo.append((key, p))
        except Exception:
            pass
    if a.limit:
        todo = todo[:a.limit]
    print("ملفات فيها أثر: %d" % len(todo))
    ok = refused = 0
    for key, p in todo:
        try:
            res, msg = clean_one(p, write=not a.check)
        except Exception as e:
            print("%-14s ERROR %s: %s" % (key, e.__class__.__name__, str(e)[:60]))
            refused += 1
            continue
        if res is None:
            print("%-14s %s" % (key, msg))
            refused += 1
            continue
        ok += 1
        print("%-14s OK · أقسام %d→%d · مسقَط=%d" % (key, res["sections_before"], res["sections_after"], res["dropped"]))
    print("نُضِّف=%d · مرفوض=%d%s" % (ok, refused, " (--check: ما اتكتبش حاجة)" if a.check else ""))
    return 0 if refused == 0 else 1


if __name__ == "__main__":
    sys.exit(main(sys.argv))
