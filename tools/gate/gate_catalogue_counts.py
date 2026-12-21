#!/usr/bin/env python3
# -*- coding: utf-8 -*-
"""G367 — عدّاد الكتالوج: الثابت == عدد الصفوف، وعدّادين مثبّتين ينقصوا بس.

ليه البوابة دي:
  الصف اللي مصدره مش متحقق مش كتاب بايظ — هو كتاب مصدره مش معروف، والمطلوب نقول كده مش نخبّيه.
  (قرار المنسّق ١٤ ديسمبر ٢٠٢٦: «الحذف آخر حل، والزيادة في الرقم ده أسوأ من الفشل».)

اللي بتقيسه:
  ١) عدد صفوف `books` في oi_books.json == الثابت المكتوب في OiBooksAssetTest.kt
     (الثابت اللي بيفشل في الـCI لما يتفرّق عن الملف).
  ٢) `visible_unverified` = صفوف ظاهرة (hidden != true) و`lic` بتاعها بيبدأ بـ UNVERIFIED.
  ٣) `visible_unresolved_delta` = صفوف ظاهرة و`lic` بيقول «مش مطابق بالحرف».

  الاتنين ينقصوا بس. الزيادة عن المثبّت = FAIL. النقص = PASS وبيتكتب في الرسالة.

الاستخدام: python3 tools/gate/gate_catalogue_counts.py .
"""
import json
import os
import re
import sys

GID = "G367"
NAME = "عدّاد الكتالوج: الثابت == الصفوف · غير المتحقق والفرق غير المفسّر ينقصوا بس"

# المثبّتات. تنزل بس، ومتطلعش أبدًا من غير قرار مكتوب في DECISIONS.tsv.
PIN_UNVERIFIED = 1          # oim — «ويكي مصدر» بلا معرّف
PIN_UNRESOLVED_DELTA = 1    # okd — 97 حرف / 56 نافذة مش مفسّرين


def kotlin_constant(root):
    """الثابت بقى مولّد: CataloguePins.kt بيتكتب بـtools/gen_catalogue_pins.py.

    2026-12-21 (main): قبل كده كان بيقرا الرقم من assertEquals جوه OiBooksAssetTest.kt —
    رقم مكتوب بالإيد، فضل 321 والملف بقى 1528. المصدر بقى مولّد، والبوابة بتقارن المولّد بالملف.
    """
    p = os.path.join(root, "app", "src", "test", "java", "com", "zadmuslim", "app2", "CataloguePins.kt")
    if not os.path.isfile(p):
        return None, "CataloguePins.kt مش موجود — شغّل tools/gen_catalogue_pins.py"
    txt = open(p, encoding="utf-8").read()
    m = re.search(r'const val ROWS\s*=\s*(\d+)', txt)
    if not m:
        return None, "مفيش const val ROWS في CataloguePins.kt"
    return int(m.group(1)), None


def main(root="."):
    cat = os.path.join(root, "app", "src", "main", "assets", "oi_books.json")
    if not os.path.isfile(cat):
        print("%s FAIL %s — مفيش %s" % (GID, NAME, cat))
        return 1
    books = json.load(open(cat, encoding="utf-8"))["books"]
    rows = len(books)
    const, err = kotlin_constant(root)
    if err:
        print("%s FAIL %s — %s" % (GID, NAME, err))
        return 1

    visible = [b for b in books if b.get("hidden") is not True]
    unverified = [b["key"] for b in visible if str(b.get("lic") or "").strip().startswith("UNVERIFIED")]
    delta = [b["key"] for b in visible if "مش مطابق بالحرف" in str(b.get("lic") or "")]

    bad = []
    if const != rows:
        bad.append("الثابت %d والملف %d صف" % (const, rows))
    if len(unverified) > PIN_UNVERIFIED:
        bad.append("ظاهر بمصدر غير متحقق %d > المثبّت %d (%s)"
                   % (len(unverified), PIN_UNVERIFIED, ", ".join(unverified)))
    if len(delta) > PIN_UNRESOLVED_DELTA:
        bad.append("ظاهر بفرق غير مفسّر %d > المثبّت %d (%s)"
                   % (len(delta), PIN_UNRESOLVED_DELTA, ", ".join(delta)))

    msg = ("صفوف=%d · الثابت=%d · ظاهر=%d · ظاهر بمصدر غير متحقق=%d/%d%s · ظاهر بفرق غير مفسّر=%d/%d%s"
           % (rows, const, len(visible), len(unverified), PIN_UNVERIFIED,
              (" [" + ", ".join(unverified) + "]") if unverified else "",
              len(delta), PIN_UNRESOLVED_DELTA,
              (" [" + ", ".join(delta) + "]") if delta else ""))
    if bad:
        print("%s FAIL %s — %s — %s" % (GID, NAME, " · ".join(bad), msg))
        return 1
    print("%s PASS %s — %s" % (GID, NAME, msg))
    return 0


if __name__ == "__main__":
    sys.exit(main(sys.argv[1] if len(sys.argv) > 1 else "."))
