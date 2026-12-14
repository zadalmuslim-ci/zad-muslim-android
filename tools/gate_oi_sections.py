#!/usr/bin/env python3
# -*- coding: utf-8 -*-
"""بوابة أقسام الكتب بلا متن — ratchet جاهزة للمدخل.

الرقم اللي بتحرسه: عدد الأقسام اللي متنها فاضي، لكل كتاب وجزء. المصدر الوحيد ليه هو **أرتيفاكت
الكوربس** (٢٩١ م.ب) اللي مش في الشجرة — قرار main 2026-12-14: **«مش مقيس» تتطبع، والبناء يمشي**.
بوابة تفشل على غياب المدخل = كل CI أحمر = نفس غلطة `G238`.

المدخلات:
  · `--inventory PATH`  TSV: book · volume · sections · empty   (بيطلع من أرتيفاكت الكوربس)
  · `--baseline PATH`   TSV بنفس الشكل، الأساس المثبَّت (ده اللي بيتقارن بيه)
الافتراضي: `tools/OI_SECTIONS_INVENTORY.tsv` و`tools/OI_SECTIONS_BASELINE.tsv`.

الحكم:
  · المدخل غايب ⇒ `NOT MEASURED` + خروج 0.
  · موجود ⇒ أي (كتاب، جزء) عدّاد الفاضي بتاعه **زاد** عن الأساس، أو اختفى من المدخل، = FAIL بالاسم.
  · صف جديد مش في الأساس = `NEW` بيتطبع، ومش بيفشل (كتاب جديد مش تراجع).

`--selftest` بيبني مدخل وأساس صناعيين في مجلد مؤقت وبيزرع الزيادة، ويتأكد إن البوابة سمّت الصف.
"""
import io
import os
import sys
import tempfile

INV = "tools/OI_SECTIONS_INVENTORY.tsv"
BASE = "tools/OI_SECTIONS_BASELINE.tsv"


def read_tsv(path):
    rows = {}
    order = []
    with io.open(path, encoding="utf-8") as f:
        for raw in f:
            if not raw.strip() or raw.lstrip().startswith("#"):
                continue
            p = raw.rstrip("\n").split("\t")
            if len(p) < 4:
                raise SystemExit("BAD ROW (need 4 tab-separated columns): " + raw[:80])
            key = (p[0].strip(), p[1].strip())
            rows[key] = {"sections": int(p[2]), "empty": int(p[3])}
            order.append(key)
    return rows, order


def compare(base, inv, inv_order):
    """بيرجّع (regressions, new_rows, gone_rows, totals)."""
    reg, new, gone = [], [], []
    for k in inv_order:
        if k not in base:
            new.append(k)
            continue
        if inv[k]["empty"] > base[k]["empty"]:
            reg.append((k, base[k]["empty"], inv[k]["empty"]))
    for k in base:
        if k not in inv:
            gone.append(k)
    totals = {
        "base_empty": sum(v["empty"] for v in base.values()),
        "inv_empty": sum(v["empty"] for v in inv.values()),
        "base_sections": sum(v["sections"] for v in base.values()),
        "inv_sections": sum(v["sections"] for v in inv.values()),
    }
    return reg, new, gone, totals


def run(inv_path, base_path, out=sys.stdout):
    # 2026-12-14: التلات حالات بس — قاس ونضيف ⇒ 0 · مش قادر يقيس ⇒ غير صفر · قاس ولقى عيب ⇒ غير صفر.
    # «مش قادر أقيس» + «نجاح» كانت حالة موجودة هنا (return 0) وكانت بتخضر البوابة وهي مش بتقيس.
    if not os.path.isfile(inv_path):
        out.write("OI SECTIONS: UNMEASURED — %s مش موجود (حزمة الكوربس مش في الشجرة) · صفر قياس\n" % inv_path)
        return 2
    if not os.path.isfile(base_path):
        out.write("OI SECTIONS: UNMEASURED — %s مش موجود؛ فيه جرد ومفيش خط أساس ⇒ صفر قياس\n" % base_path)
        return 2
    inv, inv_order = read_tsv(inv_path)
    base, _ = read_tsv(base_path)
    reg, new, gone, t = compare(base, inv, inv_order)
    out.write("OI SECTIONS: %d parts measured · %d sections · %d empty (baseline %d empty)\n"
              % (len(inv), t["inv_sections"], t["inv_empty"], t["base_empty"]))
    for k, before, after in reg:
        out.write("REGRESSED\t%s\t%s\t%d -> %d\n" % (k[0], k[1], before, after))
    for k in gone:
        out.write("GONE\t%s\t%s\tpart disappeared from the inventory\n" % (k[0], k[1]))
    for k in new:
        out.write("NEW\t%s\t%s\tnothing to compare against\n" % (k[0], k[1]))
    ok = not reg and not gone
    out.write("OI SECTIONS: %s\n" % ("PASS" if ok else "FAIL"))
    return 0 if ok else 1


def selftest(root):
    d = tempfile.mkdtemp(prefix="oi-sections-")
    base = os.path.join(d, "base.tsv")
    inv = os.path.join(d, "inv.tsv")
    io.open(base, "w", encoding="utf-8").write("k1\t1\t100\t5\nk1\t2\t90\t0\n")
    bad = 0
    # (أ) نفس المدخل ⇒ PASS
    io.open(inv, "w", encoding="utf-8").write("k1\t1\t100\t5\nk1\t2\t90\t0\n")
    if run(inv, base, io.StringIO()) != 0:
        print("MISSED\tsame inventory must PASS"); bad += 1
    else:
        print("CAUGHT\tsame inventory passes")
    # (ب) زيادة في الفاضي ⇒ FAIL ويسمّي الصف
    io.open(inv, "w", encoding="utf-8").write("k1\t1\t100\t6\nk1\t2\t90\t0\n")
    buf = io.StringIO()
    rc = run(inv, base, buf)
    txt = buf.getvalue()
    if rc != 0 and "REGRESSED\tk1\t1\t5 -> 6" in txt:
        print("CAUGHT\tempty went up on k1/1 and the gate named it")
    else:
        print("MISSED\tempty went up and the gate did not name it"); bad += 1
    # (ج) جزء اختفى ⇒ FAIL
    io.open(inv, "w", encoding="utf-8").write("k1\t1\t100\t5\n")
    buf = io.StringIO()
    rc = run(inv, base, buf)
    if rc != 0 and "GONE\tk1\t2" in buf.getvalue():
        print("CAUGHT\ta part disappeared and the gate named it")
    else:
        print("MISSED\ta part disappeared and the gate did not name it"); bad += 1
    # (د) المدخل غايب ⇒ UNMEASURED وخروج غير صفر.
    # السلوك القديم كان «NOT MEASURED + خروج 0»، والفحص ده بيثبت إن العيب كان موجود.
    buf = io.StringIO()
    rc = run(os.path.join(d, "nope.tsv"), base, buf)
    if rc == 2 and "UNMEASURED" in buf.getvalue() and "صفر قياس" in buf.getvalue():
        print("CAUGHT\tmissing inventory ⇒ UNMEASURED + غير صفر (كان قبل كده PASS)")
    else:
        print("MISSED\tmissing inventory did not fail: rc=%d" % rc); bad += 1
    # (هـ) جرد موجود وخط أساس غايب ⇒ UNMEASURED، مش PASS
    io.open(inv, "w", encoding="utf-8").write("k1\t1\t100\t5\n")
    buf = io.StringIO()
    rc = run(inv, os.path.join(d, "nobase.tsv"), buf)
    if rc == 2 and "UNMEASURED" in buf.getvalue():
        print("CAUGHT\tmissing baseline ⇒ UNMEASURED + غير صفر (كان قبل كده PASS)")
    else:
        print("MISSED\tmissing baseline did not fail: rc=%d" % rc); bad += 1
    print("SELFTEST: 5 cases · %d missed · %s" % (bad, "PASS" if bad == 0 else "FAIL"))
    return 0 if bad == 0 else 1


def main(argv):
    root = "."
    inv = None
    base = None
    sel = "--selftest" in argv
    i = 1
    while i < len(argv):
        a = argv[i]
        if a == "--inventory":
            i += 1; inv = argv[i]
        elif a == "--baseline":
            i += 1; base = argv[i]
        elif not a.startswith("-"):
            root = a
        i += 1
    if sel:
        return selftest(root)
    return run(inv or os.path.join(root, INV), base or os.path.join(root, BASE))


if __name__ == "__main__":
    sys.exit(main(sys.argv))
