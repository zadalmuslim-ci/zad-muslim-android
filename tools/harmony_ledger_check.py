#!/usr/bin/env python3
# -*- coding: utf-8 -*-
"""يفحص ledger التناغم ويشغّل منطق G46 عليه — قبل ما الجهاز يبعت الملف.

الاستخدام:
    python3 harmony_ledger_check.py --ledger RESULTS/harmony_ledger.json --tree .

بيقيس حاجتين:
  ١. الشكل: كل مفتاح موجود بنوعه الصح، وكل شاشة/موديول فيه رقمه.
  ٢. الحكم: بيستدعي G46 نفسها من gates.py على الشجرة دي بالـledger ده، ويطبع نتيجتها بالحرف.

مهم: السكربت ده **مش** بيقيس أي زمن. لو الـledger فيه صفر شاشة أو رقم ناقص، بيقول
«غير مقيس» وبس — ومبيخترعش رقم.
"""
import argparse
import importlib.util
import json
import os
import sys


def load_gates(tree):
    p = os.path.join(tree, "src", "tools", "gates.py")
    if not os.path.isfile(p):
        p = os.path.join(tree, "tools", "gates.py")
    if not os.path.isfile(p):
        raise SystemExit("مفيش gates.py في الشجرة: " + tree)
    spec = importlib.util.spec_from_file_location("gates_mod", p)
    m = importlib.util.module_from_spec(spec)
    spec.loader.exec_module(m)
    return m


def shape_problems(led):
    bad = []
    if not isinstance(led, dict):
        return ["الملف مش JSON object"]
    screens = led.get("screens")
    if not isinstance(screens, list) or not screens:
        bad.append("screens فاضية أو مش قائمة")
    else:
        for s in screens:
            if not isinstance(s, dict):
                bad.append("شاشة مش object: %r" % (s,))
                continue
            if not s.get("id"):
                bad.append("شاشة بلا id")
            v = s.get("first_frame_ms")
            if not isinstance(v, (int, float)):
                bad.append("شاشة %s: first_frame_ms مش رقم (%r)" % (s.get("id"), v))
    mods = led.get("modules")
    if not isinstance(mods, list) or not mods:
        bad.append("modules فاضية أو مش قائمة")
    else:
        for m in mods:
            for k in ("id", "standalone_ms", "in_app_ms"):
                if m.get(k) is None:
                    bad.append("موديول %r: ناقص %s" % (m.get("id"), k))
                elif k != "id" and not isinstance(m.get(k), (int, float)):
                    bad.append("موديول %s: %s مش رقم" % (m.get("id"), k))
    inj = led.get("injection")
    if not isinstance(inj, dict):
        bad.append("injection ناقص — مفيش PASS بلا إثبات إن البوابة بتميّز الزمن")
    else:
        if not isinstance(inj.get("screens"), list) or not inj.get("screens"):
            bad.append("injection.screens فاضية")
        if not inj.get("what"):
            bad.append("injection.what ناقص (وصف الحقنة)")
    declared = led.get("screens_declared")
    if declared is not None and not isinstance(declared, int):
        bad.append("screens_declared مش عدد صحيح")
    return bad


def main():
    ap = argparse.ArgumentParser()
    ap.add_argument("--ledger", required=True)
    ap.add_argument("--tree", default=".")
    a = ap.parse_args()

    if not os.path.isfile(a.ledger):
        print("مفيش ledger: " + a.ledger)
        return 2
    led = json.load(open(a.ledger, encoding="utf-8"))

    probs = shape_problems(led)
    if probs:
        print("الشكل فيه مشاكل:")
        for p in probs:
            print("  - " + p)
        return 1
    print("الشكل سليم: شاشات=%d موديولات=%d حقنة=%s" % (
        len(led["screens"]), len(led["modules"]), led["injection"].get("what", "")[:60]))

    # شغّل G46 على نسخة مؤقتة من الشجرة وفيها الـledger في مكانه
    import shutil
    import tempfile
    tmp = tempfile.mkdtemp(prefix="harmony-")
    try:
        dst = os.path.join(tmp, "RESULTS")
        os.makedirs(dst)
        shutil.copy(a.ledger, os.path.join(dst, "harmony_ledger.json"))
        m = load_gates(a.tree)
        # G46 بتقرا الشاشات المسجلة من المصدر؛ نمرّر الشجرة الأصلية بس بنستبدل مسار الـledger
        old = m.HARMONY_LEDGER
        m.HARMONY_LEDGER = os.path.join(dst, "harmony_ledger.json")
        ok, detail = m.G46(a.tree)
        m.HARMONY_LEDGER = old
        print("G46 %s — %s" % ("PASS" if ok else "FAIL", detail))
        return 0 if ok else 1
    finally:
        shutil.rmtree(tmp, ignore_errors=True)


if __name__ == "__main__":
    sys.exit(main())
