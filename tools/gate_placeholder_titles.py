#!/usr/bin/env python3
# -*- coding: utf-8 -*-
"""G161 — عنوان قسم فيه علامة أداة داخلية (CHECK · TODO · FIXME · XXX · WIP · TBD · «مؤقت») ⇒ FAIL.

**السبب (2026-12-12):** `osndn09..17` (سنن النسائي بشرح السيوطي) عنوان **كل قسم** فيهم
«CHECK [سنن النسائي]» حرفيًا — علامة أداة استخراج داخلية وصلت للمستخدم كعنوان باب.
القياس على الشجرة: **٩١٢ عنوانًا في ٣٣ مجلدًا ظاهرًا**، أعلاها `olf13` (١٩٣).

**القاعدة:** أي عنوان قسم في أي مجلد **ظاهر** فيه واحدة من العلامات ⇒ FAIL بالملف والعدد وأول عنوان.
المتن مش بيتقاس: العلامة في **العنوان** هي اللي بتوصل للمستخدم كاسم باب.

    python3 tools/gate_placeholder_titles.py <tree>
"""
import json
import lzma
import os
import re
import sys

GID = "G161"
NAME = "صفر عنوان قسم فيه علامة أداة داخلية (CHECK/TODO/…) في مجلد ظاهر"
A = os.path.join("app", "src", "main", "assets")
OI = os.path.join(A, "vol", "data", "oi_lz")
CAT = os.path.join(A, "oi_books.json")

MARK = re.compile(r"CHECK|TODO|FIXME|XXX|\bWIP\b|\bTBD\b|مؤقت", re.I)


def _payload(path):
    """مصفوفة الأقسام من ملف جزء — lzma أو نص خام (نفس قبول القارئ)."""
    try:
        raw = lzma.open(path).read()
    except Exception:
        try:
            raw = open(path, "rb").read()
        except OSError:
            return None
    try:
        t = raw.decode("utf-8", "replace")
        i = t.index("=[")
        return json.loads(t[i + 1:].strip().rstrip(";"))
    except Exception:
        return None


def gate_placeholder_titles(root):
    cat_path = os.path.join(root, CAT)
    oi = os.path.join(root, OI)
    if not os.path.isfile(cat_path) or not os.path.isdir(oi):
        return False, "الكتالوج أو مجلد الأجزاء مش موجود — البوابة مش قادرة تقيس"
    books = json.load(open(cat_path, encoding="utf-8"))["books"]
    visible = {b["key"] for b in books
               if not b.get("alias") and b.get("hidden") not in (True, "true")}
    scanned = 0
    total = 0
    per = []
    for fn in sorted(os.listdir(oi)):
        if not fn.endswith(".lzma") or fn.endswith("_idx.lzma"):
            continue
        key = re.sub(r"\d+\.lzma$", "", fn)
        if key not in visible:
            continue
        arr = _payload(os.path.join(oi, fn))
        if not arr:
            continue
        scanned += 1
        hits = [str(x[0] or "") for x in arr
                if isinstance(x, list) and len(x) >= 2 and MARK.search(str(x[0] or ""))]
        if hits:
            total += len(hits)
            per.append((fn, len(hits), hits[0][:40]))
    if scanned == 0:
        return False, "صفر مجلد ظاهر مقروء — البوابة مش قادرة تقيس"
    head = "مجلدات=%d · عناوين فيها علامة=%d · مجلدات مصابة=%d" % (scanned, total, len(per))
    if per:
        per.sort(key=lambda x: -x[1])
        ex = " · ".join("%s (%d) «%s»" % (f, c, t) for f, c, t in per[:6])
        return False, head + " || " + ex
    return True, head
