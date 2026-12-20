#!/usr/bin/env python3
# -*- coding: utf-8 -*-
"""كل صف `coord=parent` لازم يكون معاه `parent_id`.

2026-12-14 (عطل مقيس): `places_content.js` فيه ٣ صفوف `coord:"parent"` بلا `parent_id`
(`bakkah` · `masjid_haram` · `kaaba`). المحلّل بيقرا `parent_id` بس (`ZadKnowledgeMap.kt:1196`،
والـfallback النصي اتشال 2026-12-12)، فـ`resolveOne` بترجّع null ⇒ المكان بياخد `COORD_NONE`
**ويختفي من الخريطة** — مكانان في القرآن بيغيبوا بلا رسالة.

المقاس: من ٢٠ صفًا `coord=parent`، **٣ بلا مفتاح** قبل الإصلاح، **٠** بعده.

الاستخدام: python3 tools/gate/check_places_parents.py [--tree .]
الخروج: 0 = كلهم معاهم مفتاح · 1 = فيه ناقص (بالأسماء) · 2 = غير مقيسة.
"""
import argparse
import glob
import json
import os
import sys


KNOWN_COORD = ("point", "parent", "region", "none")


def check(tree):
    # 2026-12-14 (تصحيح مقيس): الخريطة مابتقراش `places_content.js` ولا `places_hist.js`.
    # `MainActivity.kt:221` بيملا `Assets.places` من `places_all.js`، و`ZadKnowledgeMap.kt:585-591`
    # بيقرا منه بس. فالبوابة بتقيس الملف اللي بيوصل للمستخدم فعلًا.
    files = [os.path.join(tree, "app/src/main/assets/places_all.js")]
    if not os.path.isfile(files[0]):
        return None, "غير مقيسة: مفيش places_all.js"
    total = parents = 0
    missing = []
    unknown = []
    for p in files:
        txt = open(p, encoding="utf-8", errors="replace").read()
        i = txt.find("[")
        if i < 0:
            continue
        try:
            arr = json.loads(txt[i:txt.rindex("]") + 1])
        except ValueError:
            return None, "غير مقيسة: %s مش JSON" % os.path.basename(p)
        for r in arr:
            total += 1
            # 2026-12-14 (شرط المالك): أي قيمة `coord` مش في المجموعة المعروفة = فشل.
            # صف بلا `coord` خالص هو الحالة الأقصى: المحلّل بيدي الافتراضي `point` (دبوس)
            # والصف مالوش إحداثي — يعني بيقول «دبوس» وهو مش على الخريطة.
            cv = r.get("coord")
            if str(cv) not in KNOWN_COORD:
                unknown.append("%s:%s=%r" % (os.path.basename(p), r.get("id"), cv))
            if str(cv) != "parent":
                continue
            parents += 1
            if not str(r.get("parent_id") or "").strip():
                missing.append("%s:%s" % (os.path.basename(p), r.get("id")))
    if parents == 0:
        return None, "غير مقيسة: صفر صف coord=parent — الصفر مش نجاح"
    if missing or unknown:
        parts = []
        if missing:
            parts.append("%d صف coord=parent بلا parent_id من %d" % (len(missing), parents))
        if unknown:
            parts.append("%d صف بقيمة coord مش معروفة من %d (المعروف: %s)"
                         % (len(unknown), total, " · ".join(KNOWN_COORD)))
        return False, ("SCANNED=%d صفوف من %d ملف — %s — %s"
                       % (total, len(files), " · ".join(parts),
                          " · ".join((missing + unknown)[:12])))
    return True, ("SCANNED=%d صفوف من %d ملف — كل صف سليم · منهم %d جوّه مكان · كلهم بقيمة coord معروفة"
                  % (total, len(files), parents))


def main():
    ap = argparse.ArgumentParser()
    ap.add_argument("--tree", default=".")
    a = ap.parse_args()
    ok, msg = check(a.tree)
    print(("PASS " if ok else ("FAIL " if ok is False else "N/A ")) + msg)
    return 0 if ok else (1 if ok is False else 2)


if __name__ == "__main__":
    sys.exit(main())
