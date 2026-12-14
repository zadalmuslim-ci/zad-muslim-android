#!/usr/bin/env python3
# -*- coding: utf-8 -*-
"""G709 — كل بصمة في Integrity.kt تطابق بايتات الملف على القرص (sha256 + الحجم).

2026-12-14 (أمر main): بوابة مستقلة بدل الاعتماد على G194 وحدها.
- تقرا FILES + VOL_FILES + HADITH_FILES من Integrity.kt.
- تحسب sha256 والحجم لكل ملف على الشجرة، وتفشل **بالاسم** لأي اختلاف.
- صفر مدخل مقروء = MISSING مش PASS.
- الملفات المولَّدة في البناء (BUILD_GENERATED) مش بتتخطّى: بتتسجّل **UNMEASURED** في نفس السطر،
  والبوابة ترجع N/A بالعدّ. بوابة بتعدّي على UNMEASURED بلا أثر = PASS بعدّاد مش صفر.
- تطبع `SCANNED=<مقيس> مدخل من <الكل>` في كل تشغيل.
"""
import hashlib
import os
import re
import sys

NAME = "بصمات Integrity.kt تطابق البايتات والحجم · المولَّد UNMEASURED بالاسم · SCANNED في كل رن"
INTEGRITY_REL = os.path.join("app", "src", "main", "java", "com", "zadmuslim", "app2", "Integrity.kt")
ASSETS = os.path.join("app", "src", "main", "assets")
BLOCKS = ("FILES", "VOL_FILES", "HADITH_FILES")
ENTRY = re.compile(r'"([^"]+)"\s+to\s+Pair\(\s*"([0-9a-f]{64})"\s*,\s*(\d+)L?\s*\)')
# 2026-12-14 (مقاس على e5873f0): `git ls-tree -r HEAD | grep oi_search` بيرجّع `oi_search.stamp` بس.
# الفهرس بيتولّد في البناء (tools/search_index_build.py، apk-only.yml:171-174) وبصمته بتتكتب بعده.
BUILD_GENERATED = {"oi_search.idx.gz"}


def _entries(text):
    out = []
    for blk in BLOCKS:
        m = re.search(blk + r'[^=]*=\s*mapOf\((.*?)\n\s*\)', text, re.S)
        if not m:
            continue
        for rel, sha, size in ENTRY.findall(m.group(1)):
            out.append((rel, sha, int(size)))
    return out


def check(root="."):
    ip = os.path.join(root, INTEGRITY_REL)
    if not os.path.isfile(ip):
        return None, "MISSING %s — مش مقيسة" % INTEGRITY_REL
    entries = _entries(open(ip, encoding="utf-8", errors="replace").read())
    if not entries:
        return None, "MISSING — صفر بصمة مقروءة من Integrity.kt (صفر مدخل مش PASS)"
    bad, generated = [], []
    for rel, sha, size in entries:
        fp = os.path.join(root, ASSETS, rel)
        if not os.path.isfile(fp):
            if rel in BUILD_GENERATED:
                generated.append(rel)
            else:
                bad.append(rel + " (مش موجود)")
            continue
        data = open(fp, "rb").read()
        if hashlib.sha256(data).hexdigest() == sha and len(data) == size:
            continue
        bad.append("%s (بصمة/حجم: %d مقابل %d)" % (rel, len(data), size))
    total = len(entries)
    head = "SCANNED=%d مدخل من %d" % (total - len(bad) - len(generated), total)
    if bad:
        return False, ("%s — %d بصمة مش مطابقة: %s" % (head, len(bad), " · ".join(bad[:6])))
    if generated:
        # UNMEASURED مسجّل بالاسم في نفس السطر — مش متخطّى ومش PASS.
        return None, ("UNMEASURED %s (مولَّد في البناء) · %s مطابق"
                      % (" · ".join(generated), head))
    return True, "%s — كلها مطابقة بالبصمة والحجم" % head


def main(argv=None):
    root = (argv or sys.argv[1:] or ["."])[0]
    ok, msg = check(root)
    print(("PASS " if ok is True else ("FAIL " if ok is False else "N/A ")) + msg)
    return 0 if ok is True else (1 if ok is False else 2)


if __name__ == "__main__":
    sys.exit(main())
