#!/usr/bin/env python3
# © زاد المسلم · 2026
"""بوابة أصل الحواشي: الأصل المشحون لازم يطابق `tools/FOOTNOTE_SPANS.tsv` بالبصمة والعدد والحروف.

بتفشل (مع سبب مكتوب) لو:
  - الـTSV مش موجود أو فاضي،
  - الأصل مش موجود أو سطره الأول مش FNSP1،
  - بصمة المتن في الأصل ≠ بصمة الـTSV،
  - عدد الأسطر مختلف،
  - الأصل أقدم من الـTSV (حد جدّد الـTSV ونسي يولّد).
مفيش تصليح تلقائي: البوابة بتقيس وبتقول، والتصليح `tools/gen_footnote_asset.py`.
"""
import hashlib
import io
import os
import sys

TSV = "tools/FOOTNOTE_SPANS.tsv"
ASSET = "app/src/main/assets/footnote_spans.bin"

sys.path.insert(0, os.path.dirname(os.path.abspath(__file__)))
from gen_footnote_asset import body, rows  # noqa: E402


def gate(root="."):
    tsv = os.path.join(root, TSV)
    asset = os.path.join(root, ASSET)
    if not os.path.isfile(tsv):
        return False, "الـTSV مش موجود: " + TSV
    if not os.path.isfile(asset):
        return False, "الأصل المشحون مش موجود: " + ASSET
    try:
        rs = rows(tsv)
    except SystemExit as e:
        return False, "الـTSV مرفوض: " + str(e)
    if not rs:
        return False, "الـTSV فاضي — أصل فاضي مش أصل"
    want = body(rs)
    want_sha = hashlib.sha256(want.encode("utf-8")).hexdigest()
    with io.open(asset, encoding="utf-8") as f:
        lines = f.read().split("\n")
    if not lines or lines[0].strip() != "FNSP1":
        return False, "الأصل مش FNSP1 — مش من المولّد"
    got_sha = ""
    got_count = -1
    for l in lines[1:3]:
        if l.startswith("sha256="):
            got_sha = l[len("sha256="):].strip()
        if l.startswith("count="):
            got_count = int(l[len("count="):].strip() or "-1")
    got = "\n".join(lines[3:])
    got = got[: len(want)] if got.startswith(want[: min(len(got), 40)]) else got
    if got_sha != want_sha:
        return False, "بصمة الأصل ≠ بصمة الـTSV (asset=%s tsv=%s)" % (got_sha[:12], want_sha[:12])
    if got_count != len(rs):
        return False, "عدد المواضع مختلف: asset=%d tsv=%d" % (got_count, len(rs))
    if got != want:
        return False, "متن الأصل ≠ الـTSV حرفًا بحرف"
    if os.path.getmtime(asset) + 1 < os.path.getmtime(tsv):
        return False, "الأصل أقدم من الـTSV — شغّل tools/gen_footnote_asset.py"
    keys = sorted({r[0] for r in rs})
    return True, "الحواشي: %d موضعًا · %d كتابًا · sha256=%s" % (len(rs), len(keys), want_sha[:12])


if __name__ == "__main__":
    ok, why = gate(sys.argv[1] if len(sys.argv) > 1 else ".")
    print(("PASS " if ok else "FAIL ") + why)
    sys.exit(0 if ok else 1)
