#!/usr/bin/env python3
# -*- coding: utf-8 -*-
"""يشغّل `tools/gates.py --selftest` ويطبع الأرقام الأربعة اللي بنقرر بيها:
عدد البوابات الحقيقي · عدد الكاناري · اللي فاتوا بالاسم · اللي «غير مقيس» بالاسم.

ليه ملف مستقل: الرقم لازم يطلع من الشجرة نفسها (استيراد `GATES` و`CANARY`) ومن تشغيل فعلي،
مش من ذاكرة حد ولا من عدّ يدوي. وبوابة مش متحقَّقة = بوابة مش موجودة.

الاستخدام:
  python3 tools/gate_selftest_report.py [root]           # تشغيل فعلي
  python3 tools/gate_selftest_report.py [root] --canary  # كاناري: سجلات مصنوعة، لازم الحكم يمسكها
كود الخروج: 0 بس لو مفيش فوتة ومفيش غير مقيس والـselftest نفسه عدّى.
"""
import importlib.util
import os
import re
import subprocess
import sys

HERE = os.path.dirname(os.path.abspath(__file__))
sys.path.insert(0, HERE)


def structural_counts(root):
    path = os.path.join(root, "tools", "gates.py")
    spec = importlib.util.spec_from_file_location("gates_for_count", path)
    mod = importlib.util.module_from_spec(spec)
    spec.loader.exec_module(mod)
    return len(mod.GATES), len(getattr(mod, "CANARY", {}))


def summarize(out, gates, canaries):
    """(rc, سطر) من مخرَج السيلفتست — نفس الحكم اللي بيطبعه الملف، بلا تشغيل.

    2026-12-21: الحكم اتفصل عن التشغيل عشان يبقى ليه كاناري: كان الملف بيشغّل gates.py
    ومابيتحققش من نفسه أصلًا، فأي عطب في القراءة كان بيعدّي زي ما هو.
    """
    missed = sorted(set(re.findall(r"(G\d+)\s+فوتت", out)))
    unmeasured = sorted(set(re.findall(r"(G\d+)\s+غير مقيس", out)))
    line = ("GATES=%d CANARIES=%d MISSED=%d %s UNMEASURED=%d %s"
            % (gates, canaries, len(missed), missed, len(unmeasured), unmeasured))
    rc = 0 if (not missed and not unmeasured) else 1
    return rc, line


def canary(root="."):
    from canary_harness import run
    clean = ("G1 أمسكت x.kt\nG2 أمسكت y.kt\nG3 أمسكت z.kt\n")
    missed = clean + "G4 فوتت w.kt\n"
    unmeasured = clean + "G5 غير مقيسة — محتاجة بيانات حقيقية\n"

    def case(log):
        rc, line = summarize(log, 5, 5)
        return (rc == 0), line

    return run("SELFTEST_REPORT", [
        ("سجل نظيف ⇒ PASS", True, lambda: case(clean)),
        ("سجل فيه «فوتت» ⇒ FAIL", False, lambda: case(missed)),
        ("سجل فيه «غير مقيسة» ⇒ FAIL", False, lambda: case(unmeasured)),
    ])


def main(argv):
    args = [a for a in argv if not a.startswith("--")]
    root = args[0] if args else "."
    if "--canary" in argv:
        print("== كاناري gate_selftest_report")
        return canary(root)
    gates, canaries = structural_counts(root)
    p = subprocess.run([sys.executable, os.path.join(root, "tools", "gates.py"), "--selftest"],
                       capture_output=True, text=True)
    out = (p.stdout or "") + (p.stderr or "")
    with open("gate_selftest.log", "w", encoding="utf-8") as f:
        f.write(out)
    rc, line = summarize(out, gates, canaries)
    print(line + " EXIT=%d" % p.returncode)
    if p.returncode != 0 or rc != 0:
        print("::error::selftest ناقص — المطلوب %d/%d بلا فوتة وبلا غير مقيس" % (gates, gates))
        return 1
    return 0


if __name__ == "__main__":
    sys.exit(main(sys.argv[1:]))
