#!/usr/bin/env python3
# -*- coding: utf-8 -*-
"""مولّد أعداد المحتوى المشحون — الرقم اللي التستات بتقارن بيه، من الملفات نفسها.

    python3 tools/gen_content_counts.py <tree> --write    # يكتب tools/content_counts.tsv
    python3 tools/gen_content_counts.py <tree> --check    # ١ لو الملف متأخر عن المحتوى

**ليه:** التستات كانت بتكتب العدد بالإيد جنب المحتوى (`assertEquals(1063, checked)`)، والمحتوى بيتغيّر
فالرقم يبقى بايت. لو شيلنا الرقم خالص، التست بيبقى أعمى (١٧٠ تنزل لـ٥ ويعدّي). الحل: العدد يتولّد
من المحتوى في الملف ده، والتست بيقارن بـ**مساواة صارمة** على الرقم المولّد. أي تغيير في المحتوى
بيغيّر الملف، وأي تغيير في الملف بيبان في الـdiff — مفيش رقم مكتوب بالإيد في أي مكان.

المفاتيح اللي بتتولّد الآن:
  pack.manifest_entries            عدد مداخل مانيفست الحزمة
  hisn.chapters · hisn.texts       أبواب حصن المسلم ونصوصه (vol/data/hisn106.js)
  surahmap.topics · surahmap.loose موضوعات خرائط السور، ومنها غير المتحقّق تفسيريًا
"""
import json
import os
import re
import sys

REL = os.path.join("tools", "content_counts.tsv")


def pack_manifest(tree):
    p = os.path.join(tree, "tools", "run", "manifest.txt")
    if not os.path.isfile(p):
        for cand in ("tools/manifest.txt", "app/src/main/assets/manifest.txt"):
            q = os.path.join(tree, cand)
            if os.path.isfile(q):
                p = q
                break
        else:
            return None
    lines = [l for l in open(p, encoding="utf-8", errors="replace").read().split("\n") if l]
    if not lines or not lines[0].startswith("ZPKMANIFEST2 "):
        return None
    return len(lines) - 2      # بلا سطر الرأس وبلا سطر النهاية


def hisn(tree):
    p = os.path.join(tree, "app/src/main/assets/vol/data/hisn106.js")
    if not os.path.isfile(p):
        return None, None
    t = open(p, encoding="utf-8", errors="replace").read()
    m = re.search(r'"chapters"\s*:\s*\[', t)
    if not m:
        return None, None
    # عدّ الأبواب = عدد كائنات الباب، والنصوص = عدد عناصر "texts" غير الفارغة
    chapters = len(re.findall(r'"title"\s*:', t))
    texts = len(re.findall(r'"text"\s*:', t))
    return chapters, texts


def surahmap(tree):
    d = os.path.join(tree, "app/src/main/assets/surah_maps")
    if not os.path.isdir(d):
        return None, None
    topics = 0
    loose = 0
    for n in range(1, 115):
        p = os.path.join(d, "surah_map_%03d.json" % n)
        if not os.path.isfile(p):
            continue
        j = json.load(open(p, encoding="utf-8"))
        blocks = j.get("blocks") or []
        for b in blocks:
            for t in (b.get("topics") or []):
                topics += 1
                if t.get("verify") == "loose":
                    loose += 1
    return topics, loose


def surahmap_one(tree, n):
    p = os.path.join(tree, "app/src/main/assets/surah_maps/surah_map_%03d.json" % n)
    if not os.path.isfile(p):
        return None
    j = json.load(open(p, encoding="utf-8"))
    return sum(len(b.get("topics") or []) for b in (j.get("blocks") or []))


def collect(tree):
    rows = []
    n = pack_manifest(tree)
    if n is not None:
        rows.append(("pack.manifest_entries", n))
    c, x = hisn(tree)
    if c is not None:
        rows.append(("hisn.chapters", c))
        # hisn.texts مش بيتولّد: عدّاد الأب في التطبيق (267) مش نفس عدّاد الـregex (345)،
        # ومولّد بيطلّع رقم مختلف عن القارئ أسوأ من مفيش مولّد.
    t, l = surahmap(tree)
    if t is not None:
        rows.append(("surahmap.topics", t))
        rows.append(("surahmap.loose", l))
        s1 = surahmap_one(tree, 1)
        if s1 is not None:
            rows.append(("surahmap.001.topics", s1))
    return rows


def main():
    if len(sys.argv) < 3 or sys.argv[2] not in ("--check", "--write"):
        print(__doc__)
        return 2
    tree, mode = sys.argv[1], sys.argv[2]
    rows = collect(tree)
    if not rows:
        print("MISSING: مفيش ولا مصدر اتقرأ — صفر مدخلات مش نجاح")
        return 1
    out = os.path.join(tree, REL)
    want = "".join("%s\t%d\n" % r for r in rows)
    have = open(out, encoding="utf-8").read() if os.path.isfile(out) else ""
    if mode == "--check":
        if want == have:
            print("مطابق: %d عدّاد" % len(rows))
            return 0
        print("متأخر: الملف مش مطابق للمحتوى")
        for a, b in zip(want.splitlines(), have.splitlines()):
            if a != b:
                print("  مولّد=%s · في الملف=%s" % (a, b))
        return 1
    open(out, "w", encoding="utf-8").write(want)
    print("اتكتب: %d عدّاد" % len(rows))
    for r in rows:
        print("  %s = %d" % r)
    return 0


if __name__ == "__main__":
    sys.exit(main())
