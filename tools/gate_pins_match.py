#!/usr/bin/env python3
# -*- coding: utf-8 -*-
"""أداة CI (مش بوابة) — كل ملف في Integrity.FILES لازم يطابق بصمته وحجمه **على القرص**.

**الرقم اتشال من الراس (قرار main 2026-12-12):** الراس كان بيعلن G140، وG140 مش مسجّلة في GATES.
الأداة بتتشغّل من `.github/workflows/ci.yml` و`ci-apk.yml` كسكربت مستقل، مش من رن البوابات.

العيب اللي البوابة دي اتولدت منه (2026-12-12): APK مشحون كان بيعرض «تعذّر إصلاح ١ ملف
بيانات… أعد تثبيت التطبيق» كل إقلاع. المسار:
    DataStore.init → restoreStreaming(name, want, size)
      → لو الأصل جوه الـAPK مش مطابق للـpin: `return 2`
      → report.unrecoverable → شاشة الفشل.
وإعادة التثبيت مابتحلّهاش، لأن **الـAPK نفسه** هو اللي فيه الأصل الغلط. يعني المصلح كان
بيحاول يعيد بناء ملف من أصل معطوب — حلقة مستحيلة.

فالناموس: البصمة في الكود = البصمة على القرص، لكل مدخل. لو اتكسر، ده عيب **بناء**،
ومكانه هنا مش في المصلح.

الاستخدام: python3 tools/gate_pins_match.py <tree>
"""
import hashlib
import apk_names
import os
import re
import sys

INTEGRITY = os.path.join("app", "src", "main", "java", "com", "zadmuslim", "app2", "Integrity.kt")
ASSETS = os.path.join("app", "src", "main", "assets")


def pins(root):
    p = os.path.join(root, INTEGRITY)
    if not os.path.isfile(p):
        return None, "Integrity.kt مش موجود — البوابة مش قادرة تقيس"
    lines = open(p, encoding="utf-8").read().splitlines()
    try:
        start = next(i for i, l in enumerate(lines) if "val FILES" in l)
    except StopIteration:
        return None, "مفيش val FILES في Integrity.kt"
    out = []
    for l in lines[start:]:
        m = re.search(r'"([^"]+)"\s+to\s+Pair\("([0-9a-f]{64})",\s*(\d+)L?\)', l)
        if m:
            out.append(m.groups())
        if l.strip() == ")" and out:
            break
    return out, None


def run(root):
    ps, err = pins(root)
    if ps is None:
        return False, err
    if not ps:
        return False, "صفر مدخل في FILES — مش مقيس"
    base = os.path.join(root, ASSETS)
    missing, bad = [], []
    for name, want, size in ps:
        f = apk_names.resolve(base, name)
        if f is None:
            missing.append(name)
            continue
        b = open(f, "rb").read()
        if len(b) != int(size) or hashlib.sha256(b).hexdigest() != want:
            bad.append("%s (حجم %d مقابل %s)" % (name, len(b), size))
    head = "مدخلات=%d · مطابقة=%d · ناقصة=%d · مختلفة=%d" % (
        len(ps), len(ps) - len(missing) - len(bad), len(missing), len(bad))
    if missing or bad:
        return False, head + " || " + " · ".join((missing + bad)[:6])
    return True, head


if __name__ == "__main__":
    r = sys.argv[1] if len(sys.argv) > 1 else "."
    ok, msg = run(r)
    print("%s %s" % ("PASS" if ok else "FAIL", msg))
    sys.exit(0 if ok else 1)
