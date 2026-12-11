#!/usr/bin/env python3
# -*- coding: utf-8 -*-
"""G126 — مانيفست حزمة المصحف المشحونة = ناتج توليدها من بايتاتها.

**ليه بوابة (قرار المالك 2026-12-12 عبر main):** المانيفست هو مرجع التحقق. مرجع مش مطابق للواقع =
كل استيراد سليم يترفض، أو — الأسوأ — تلف حقيقي بيعدّي. الملف اللي مش مطابق هو الغلط، مش الحزمة.
من غير البوابة دي المشكلة ترجع تاني بعد أسبوع.

**القاعدة:** السطور `mushaf/…` في `content_manifest.txt` لازم تكون **حرفيًا** ناتج
`tools/mushaf_manifest.py` من `mushaf_pages.pack` المشحونة: نفس عدد المدخلات، ونفس المسارات،
ونفس البصمات. أي بصمة مختلفة أو سطر زايد أو ناقص = FAIL.

    python3 tools/gate_mushaf_manifest.py <tree>
"""
import os
import sys

sys.path.insert(0, os.path.dirname(os.path.abspath(__file__)))
import mushaf_manifest as mm

GID = "G126"
NAME = "مانيفست حزمة المصحف = ناتج توليدها من بايتاتها (صفر انحراف)"

def gate_manifest(root):
    pack = os.path.join(root, mm.PACK)
    man = os.path.join(root, mm.MANIFEST)
    if not os.path.isfile(pack) or not os.path.isfile(man):
        return False, "الحزمة أو المانيفست مش موجودين — البوابة مش شايفة حاجة (FAIL مش PASS)"
    try:
        shas = mm.entry_shas(mm.parse_pack(pack))
    except Exception as e:
        return False, "الحزمة نفسها مش بتتفك (%s) — المانيفست مش مقاس" % (e.__class__.__name__,)
    want = {k: v for k, v in shas.items() if k.startswith(mm.PREFIX)}
    have = {}
    for l in mm.read_manifest(man):
        if len(l) > 66 and l[65:].startswith(mm.PREFIX):
            have[l[65:]] = l[:64]
    changed = sorted(k for k in want if k in have and have[k] != want[k])
    added = sorted(k for k in want if k not in have)
    removed = sorted(k for k in have if k not in want)
    same = len(want) - len(changed) - len(added)
    bad = changed + added + removed
    detail = ("مدخلات=%d · مطابق=%d · بصمة_اتغيّرت=%d · زايد=%d · ناقص=%d"
              % (len(want), same, len(changed), len(removed), len(added)))
    if bad:
        return False, detail + " · أول انحراف: " + " · ".join(bad[:3])
    if not want:
        return False, "صفر مدخل في المانيفست — عدّاد صفر مش PASS"
    return True, detail + " · المانيفست مولَّد من الحزمة نفسها"


GATES = [(GID, NAME, gate_manifest)]


def main(argv):
    if len(argv) < 2:
        print("usage: python3 tools/gate_mushaf_manifest.py <tree>")
        return 2
    ok, msg = gate_manifest(argv[1])
    print(("PASS " if ok else "FAIL ") + GID + " " + NAME + " — " + msg)
    return 0 if ok else 1


if __name__ == "__main__":
    sys.exit(main(sys.argv))
