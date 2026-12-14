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
    p = os.path.join(root, "app", "src", "test", "java", "com", "zadmuslim", "app2", "OiBooksAssetTest.kt")
    if not os.path.isfile(p):
        return None, "OiBooksAssetTest.kt مش موجود"
    txt = open(p, encoding="utf-8").read()
    m = re.search(r'assertEquals\("catalogue rows in the file",\s*(\d+)\s*,', txt)
    if not m:
        return None, "مفيش سطر assertEquals للثابت في OiBooksAssetTest.kt"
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

    # 2026-12-14: صفر مدخل مش نجاح (نفس قاعدة G200). كتالوج فاضي + ثابت 0 كان بيعدّي PASS.
    if rows == 0:
        print("%s FAIL %s — صفر صف في oi_books.json: البوابة مش بتقيس حاجة" % (GID, NAME))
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


def _plant(root, books, const, with_test=True):
    """شجرة مصنوعة: كتالوج + ثابت في OiBooksAssetTest.kt."""
    os.makedirs(os.path.join(root, "app", "src", "main", "assets"), exist_ok=True)
    with open(os.path.join(root, "app", "src", "main", "assets", "oi_books.json"),
              "w", encoding="utf-8") as f:
        json.dump({"books": books}, f, ensure_ascii=False)
    if with_test:
        p = os.path.join(root, "app", "src", "test", "java", "com", "zadmuslim", "app2")
        os.makedirs(p, exist_ok=True)
        with open(os.path.join(p, "OiBooksAssetTest.kt"), "w", encoding="utf-8") as f:
            f.write('    assertEquals("catalogue rows in the file", %d, '
                    'Regex("\\"key\\":").findAll(text).count())\n' % const)


def _run(tree):
    """(rc, النص المطبوع) — main() بيطبع، والكاناري بيحكم على الاتنين."""
    import io
    import contextlib
    buf = io.StringIO()
    with contextlib.redirect_stdout(buf):
        rc = main(tree)
    return rc, buf.getvalue()


def selftest():
    """كاناري البوابة: كل حالة بتزرع عطلها، والحكم من main() نفسه مش من الحساب."""
    import shutil
    import tempfile

    clean = {"key": "ok1", "hidden": False, "lic": "CC BY 4.0 — موثّق"}
    hid_unv = {"key": "hid1", "hidden": True, "lic": "UNVERIFIED — مصدر رقمي بلا معرّف"}
    vis_unv = {"key": "unv1", "hidden": False, "lic": "UNVERIFIED — مصدر رقمي بلا معرّف"}
    vis_del = {"key": "del1", "hidden": False, "lic": "X — مش مطابق بالحرف"}
    cases = [
        ("ثابت == صفوف ⇒ PASS", [clean, dict(hid_unv)], 2, 0, "PASS"),
        ("صف زيادة ⇒ FAIL", [clean, dict(clean, key="b2"), dict(clean, key="b3")], 2, 1,
         "الثابت 2 والملف 3 صف"),
        ("صف مخفي غير متحقق مايتحسبش ⇒ PASS", [clean, dict(hid_unv)], 2, 0, "ظاهر بمصدر غير متحقق=0/1"),
        ("غير متحقق زيادة ⇒ FAIL", [dict(vis_unv), dict(vis_unv, key="unv2")], 2, 1,
         "ظاهر بمصدر غير متحقق 2 > المثبّت 1"),
        ("فرق غير مفسّر زيادة ⇒ FAIL", [dict(vis_del), dict(vis_del, key="del2")], 2, 1,
         "ظاهر بفرق غير مفسّر 2 > المثبّت 1"),
        ("صفر صفوف ⇒ FAIL (صفر مدخل مش نجاح)", [], 0, 1, "صفر صف"),
    ]
    good, total = 0, 0
    for label, books, const, want_rc, want_txt in cases:
        total += 1
        tmp = tempfile.mkdtemp(prefix="g367_")
        try:
            _plant(tmp, books, const)
            rc, out = _run(tmp)
            ok = (rc == want_rc and want_txt in out)
            good += 1 if ok else 0
            print(("OK   " if ok else "FAIL ") + label + " · rc=%d (متوقع %d)" % (rc, want_rc)
                  + ("" if ok else " · المطبوع: " + out.strip()[:160]))
        finally:
            shutil.rmtree(tmp, ignore_errors=True)

    for label, kwargs, want_txt in [
        ("الكتالوج مش موجود ⇒ FAIL", {"books": None, "const": 0}, "مفيش"),
        ("OiBooksAssetTest.kt مش موجود ⇒ FAIL", {"books": [clean], "const": 1, "with_test": False},
         "OiBooksAssetTest.kt مش موجود"),
    ]:
        total += 1
        tmp = tempfile.mkdtemp(prefix="g367_")
        try:
            if kwargs["books"] is not None:
                _plant(tmp, kwargs["books"], kwargs["const"],
                       with_test=kwargs.get("with_test", True))
            rc, out = _run(tmp)
            ok = (rc == 1 and want_txt in out)
            good += 1 if ok else 0
            print(("OK   " if ok else "FAIL ") + label + " · rc=%d" % rc
                  + ("" if ok else " · المطبوع: " + out.strip()[:160]))
        finally:
            shutil.rmtree(tmp, ignore_errors=True)

    print("SELFTEST %d/%d" % (good, total))
    return 0 if good == total else 1


if __name__ == "__main__":
    if "--selftest" in sys.argv[1:]:
        sys.exit(selftest())
    sys.exit(main(sys.argv[1] if len(sys.argv) > 1 else "."))
