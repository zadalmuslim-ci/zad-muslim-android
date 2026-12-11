#!/usr/bin/env python3
# -*- coding: utf-8 -*-
"""بوابة المدن: كل مدينة لها إحداثي متحقق، ومفيش مدينة بره مصر، والعدد ما ينقصش.

ليه: إحداثي مخمّن في تطبيق صلاة بيدّي وقت غلط، والمدينة الغلط أخطر من المدينة الناقصة.
القياس:
  NOLATLNG  مدينة بلا lat أو lng أو بقيمة مش رقم ⇒ FAIL
  OUTSIDE   مدينة مصرية (tz:'EG') بره نطاق مصر ⇒ FAIL
  SHRANK    عدد المدن المصرية أقل من العدد المثبّت ⇒ FAIL
العدد المثبّت ٩٠: ٧٧ من قايمة الهيئة/OSM المتحققة + ١٣ كانت في التطبيق واتأكدت على Aladhan method 5.
"""
import re, sys

NAME = "المدن: إحداثي متحقق لكل مدينة، ومفيش مدينة بره مصر، والعدد ما ينقصش"
BASELINE_EG = 90
LAT = (22.0, 31.75)
LNG = (24.7, 36.95)

ENTRY = re.compile(r"\{n:'([^']*)'(.*?)\}")


def gate_cities(root):
    import os
    p = os.path.join(root, "app/src/main/assets/cities.js")
    if not os.path.isfile(p):
        return None, "مفيش cities.js — N/A مش PASS"
    src = open(p, encoding="utf-8").read()
    entries = ENTRY.findall(src)
    if not entries:
        return False, "صفر مدينة مقروءة — البوابة عمياء"
    nolat, outside, eg = [], [], 0
    for name, body in entries:
        m_lat = re.search(r"lat:\s*(-?[0-9.]+)", body)
        m_lng = re.search(r"lng:\s*(-?[0-9.]+)", body)
        if not m_lat or not m_lng:
            nolat.append(name)
            continue
        lat = float(m_lat.group(1)); lng = float(m_lng.group(1))
        is_eg = "tz:'EG'" in body
        if is_eg:
            eg += 1
            if not (LAT[0] <= lat <= LAT[1] and LNG[0] <= lng <= LNG[1]):
                outside.append("%s (%.4f,%.4f)" % (name, lat, lng))
    bad = []
    if nolat:
        bad.append("بلا إحداثي=%d (%s)" % (len(nolat), " · ".join(nolat[:3])))
    if outside:
        bad.append("بره مصر=%d (%s)" % (len(outside), " · ".join(outside[:3])))
    if eg < BASELINE_EG:
        bad.append("عدد المدن المصرية نقص: %d < %d" % (eg, BASELINE_EG))
    if bad:
        return False, " · ".join(bad)
    return True, "مدن=%d · مصرية=%d (الحد %d) · بلا إحداثي=0 · بره مصر=0" % (len(entries), eg, BASELINE_EG)


CANARY = {"G129": ("__append__", ("app/src/main/assets/cities.js", "{n:'مدينة بلا إحداثي'},\n"))}

if __name__ == "__main__":
    ok, why = gate_cities(sys.argv[1] if len(sys.argv) > 1 else ".")
    print(("PASS " if ok else "FAIL ") + str(why))
    sys.exit(0 if ok else 1)
