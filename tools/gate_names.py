#!/usr/bin/env python3
# -*- coding: utf-8 -*-
"""G134 — صفر تعارض أسماء: `tools/WORK_NAMES.tsv` هو المرجع الواحد، وأي CONFLICT = FAIL.

**السبب المقيس:** `sirk` اتسمّى «السيرة النبوية لابن كثير» في `CATALOGUE_354.tsv` و«البداية والنهاية»
في `oi_books.json`، والاسم الغلط ودّى قرار حذف لكتاب تاني (٦d878da). البوابة دي بتمنع الصنف ده:
كل مفتاح له اسم واحد مرجعي، وأي اختلاف جوهري بين المصدرين = أحمر لحد ما حد يقرر.

`status` في `tools/WORK_NAMES.tsv`: single (متفقين) · variant (صيغة/طبعة أطول) · CONFLICT (اسمين مختلفين).
`derived` = الاسم من الكتالوج بس (مفيش صف في oi_books) — مسموح، بس متعلَّم.

    python3 tools/gate_names.py <tree>
"""
import os
import sys

GID = "G134"
NAME = "صفر تعارض أسماء — WORK_NAMES.tsv هو المرجع الواحد"
F = "tools/WORK_NAMES.tsv"


def gate_names(root):
    p = os.path.join(root, F)
    if not os.path.isfile(p):
        return False, "%s مش موجود — مفيش مرجع أسماء" % F
    rows, conflicts, counts = 0, [], {}
    for line in open(p, encoding="utf-8"):
        if not line.strip() or line.startswith("#"):
            continue
        c = line.rstrip("\n").split("\t")
        if len(c) < 6 or c[0] == "key":
            continue
        rows += 1
        st = c[5]
        counts[st] = counts.get(st, 0) + 1
        if st == "CONFLICT":
            conflicts.append("%s (oi_books=%s | catalogue=%s)" % (c[0], c[1][:34], c[4][:34]))
    if not rows:
        return False, "صفر صف في %s — البوابة مش شايفة حاجة" % F
    if conflicts:
        return False, "تعارض أسماء: %d من %d — %s" % (len(conflicts), rows, " | ".join(conflicts[:4]))
    return True, "مفاتيح=%d · متفق=%d · صيغة=%d · من الكتالوج=%d · صفر تعارض" % (
        rows, counts.get("single", 0), counts.get("variant", 0), counts.get("derived", 0))


if __name__ == "__main__":
    root = sys.argv[1] if len(sys.argv) > 1 else "."
    ok, msg = gate_names(root)
    print("%s %s %s — %s" % (GID, "PASS" if ok else "FAIL", NAME, msg))
    sys.exit(0 if ok else 1)
