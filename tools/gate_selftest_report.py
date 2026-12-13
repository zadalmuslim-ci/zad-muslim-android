#!/usr/bin/env python3
# -*- coding: utf-8 -*-
"""يشغّل `tools/gates.py --selftest` ويطبع الأرقام الأربعة اللي بنقرر بيها:
عدد البوابات الحقيقي · عدد الكاناري · اللي فاتوا بالاسم · اللي «غير مقيس» بالاسم.

ليه ملف مستقل: الرقم لازم يطلع من الشجرة نفسها (استيراد `GATES` و`CANARY`) ومن تشغيل فعلي،
مش من ذاكرة حد ولا من عدّ يدوي. وبوابة مش متحقَّقة = بوابة مش موجودة.

الاستخدام: python3 tools/gate_selftest_report.py [root]   (الافتراضي .)
كود الخروج: 0 بس لو مفيش فوتة ومفيش غير مقيس والـselftest نفسه عدّى.
"""
import importlib.util
import os
import re
import subprocess
import sys

def structural_counts(root):
    path = os.path.join(root, "tools", "gates.py")
    spec = importlib.util.spec_from_file_location("gates_for_count", path)
    mod = importlib.util.module_from_spec(spec)
    spec.loader.exec_module(mod)
    return len(mod.GATES), len(getattr(mod, "CANARY", {}))

def main():
    root = sys.argv[1] if len(sys.argv) > 1 else "."
    gates, canaries = structural_counts(root)
    p = subprocess.run([sys.executable, os.path.join(root, "tools", "gates.py"), "--selftest"],
                       capture_output=True, text=True)
    out = (p.stdout or "") + (p.stderr or "")
    with open("gate_selftest.log", "w", encoding="utf-8") as f:
        f.write(out)
    missed = sorted(set(re.findall(r"(G\d+)\s+فوتت", out)))
    unmeasured = sorted(set(re.findall(r"(G\d+)\s+غير مقيس", out)))
    print("GATES=%d CANARIES=%d MISSED=%d %s UNMEASURED=%d %s EXIT=%d"
          % (gates, canaries, len(missed), missed, len(unmeasured), unmeasured, p.returncode))
    if p.returncode != 0 or missed or unmeasured:
        print("::error::selftest ناقص — المطلوب %d/%d بلا فوتة وبلا غير مقيس" % (gates, gates))
        return 1
    return 0

if __name__ == "__main__":
    sys.exit(main())
