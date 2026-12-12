#!/usr/bin/env python3
# © زاد المسلم · 2026
"""بوابة «تكافؤ الـAPK» — 2026-12-12.

السبب: تكافؤ الشرائح على القرص (`Parity`) بيغطى تلف الملف على القرص، لكنه **ما بيغطيش
الأصل نفسه لو تالف جوّه الـAPK**. الحل: `.p8` جوّه الأصول لكل ملف أساسى.

البوابة بتتحقق من تلات حاجات لكل ملف أساسى:
  ١) الأصل موجود فى `assets`.
  ٢) `<name>.p8` موجود فى `assets/parity`.
  ٣) **التكافؤ بيصلّح فعلًا**: بنخرّب شريحة واحدة فى الذاكرة، بنشغّل نفس خوارزمية
     `Parity.healStream`، وبنطلب إن الناتج == الأصل بالبصمة.

والأهم: **البوابة بتحمر لو ملف واحد ناقص**، وبتفشل لو ما فحصتش ولا ملف (صفر عدّاد ≠ PASS).

الاستخدام: python3 tools/gate_apk_parity.py [--assets app/src/main/assets] [--guard app/src/main/java/com/zadmuslim/app2/Guard.kt]
"""
import argparse
import hashlib
import os
import re
import sys

sys.path.insert(0, os.path.dirname(os.path.abspath(__file__)))
from make_apk_parity import CHUNK, GROUP, MAGIC, build, heal  # noqa: E402


def essential_from(guard_path):
    """القائمة من بيتها الوحيد `DataStore.ESSENTIAL` — البوابة ما بتكتبش نسخة تانية."""
    with open(guard_path, encoding="utf-8") as f:
        src = f.read()
    at = src.find("val ESSENTIAL: Set<String> = setOf(")
    if at < 0:
        return None
    i = src.index("(", at)
    depth = 0
    end = -1
    for j in range(i, len(src)):
        if src[j] == "(":
            depth += 1
        elif src[j] == ")":
            depth -= 1
            if depth == 0:
                end = j
                break
    if end < 0:
        return None
    return re.findall(r'"([^"]+)"', src[i:end])


def main():
    ap = argparse.ArgumentParser()
    ap.add_argument("--assets", default="app/src/main/assets")
    ap.add_argument("--guard", default="app/src/main/java/com/zadmuslim/app2/Guard.kt")
    a = ap.parse_args()

    names = essential_from(a.guard)
    if not names:
        print("APK-PARITY: FAIL — ما قدرتش أقرا `DataStore.ESSENTIAL` من " + a.guard)
        return 1
    # قائمة قصيرة = قراءة غلط، مش مجموعة أصغر. البوابة ترفض بدل ما تعدّي على ٧ ملفات.
    if len(names) < 15:
        print("APK-PARITY: FAIL — قائمة الأساسي اتقرت %d اسم بس — القراءة نفسها مش سليمة" % len(names))
        return 1

    checked = 0
    healed = 0
    bad = []
    for name in names:
        src = os.path.join(a.assets, name)
        p8 = os.path.join(a.assets, "parity", name.replace("/", "_") + ".p8")
        if not os.path.isfile(src):
            bad.append((name, "الأصل مش موجود فى الأصول"))
            continue
        if not os.path.isfile(p8):
            bad.append((name, "التكافؤ مش موجود: " + p8))
            continue
        with open(src, "rb") as f:
            data = f.read()
        with open(p8, "rb") as f:
            par = f.read()
        head = par.split(b"\n", 1)[0].decode("ascii", "replace").split(" ")
        if len(head) < 5 or head[0] + " " + head[1] != MAGIC:
            bad.append((name, "رأس تكافؤ تالف"))
            continue
        chunk, size, chunks = int(head[2]), int(head[3]), int(head[4])
        if chunk != min(CHUNK, len(data)) or size != len(data):
            bad.append((name, "التكافؤ مش مطابق للأصل: chunk=%d size=%d والأصل %d" % (chunk, size, len(data))))
            continue
        if chunks != (len(data) + chunk - 1) // chunk:
            bad.append((name, "عدد الشرائح غلط: %d" % chunks))
            continue
        checked += 1
        if len(data) == 0:
            bad.append((name, "أصل فاضى"))
            continue
        corrupt = bytearray(data)
        corrupt[len(data) // 3] ^= 0xFF
        try:
            got = heal(bytes(corrupt), par)
        except Exception as e:  # أى استثناء = تكافؤ تالف، وبيتسمّى
            bad.append((name, "استثناء أثناء الإصلاح: " + type(e).__name__))
            continue
        if got is None:
            bad.append((name, "التكافؤ ما قدرش يصلّح شريحة واحدة"))
            continue
        if hashlib.sha256(got).digest() != hashlib.sha256(data).digest():
            bad.append((name, "الناتج بعد الإصلاح ≠ الأصل"))
            continue
        healed += 1

    if checked == 0:
        print("APK-PARITY: FAIL — صفر ملف اتفحص (صفر عدّاد ≠ PASS)")
        return 1
    if bad:
        print("APK-PARITY: FAIL — %d مشكلة · فحص=%d · إصلاح ناجح=%d" % (len(bad), checked, healed))
        for n, why in bad:
            print("  " + n + " — " + why)
        return 1
    print("APK-PARITY: PASS — أساسى=%d · فحص=%d · إصلاح ناجح=%d · تكافؤ=%d بايت"
          % (len(names), checked, healed, sum(os.path.getsize(os.path.join(a.assets, "parity", n.replace("/", "_") + ".p8")) for n in names)))
    return 0


if __name__ == "__main__":
    sys.exit(main())
