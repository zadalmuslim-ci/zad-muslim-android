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


SUMMARY = re.compile(r"# SELFTEST (PASS|FAIL) \((.*)\)\s*$", re.M)


def reasons(out):
    """(الحكم, [الشروط اللي فشّلت]) من سطر `# SELFTEST` نفسه.

    2026-12-21 (main): كان الملف يطبع «GATES=245 CANARIES=245 MISSED=0 UNMEASURED=0» ويخرج بـ1
    والرسالة تقول «ناقص» بلا سبب — لأن الشرط اللي فشّل (بوابة حمرا على الشجرة النظيفة · كاناري لاغي ·
    زرع_نجح أقل من العدد · اتمسك أقل من المتوقع) مش من الأربعة اللي الملف بيقراهم.
    دلوقتي الشروط بتتقرا من سطر السيلفتست وبتتسمّى في الرسالة.
    """
    m = SUMMARY.search(out)
    if not m:
        return None, []
    fields = dict(re.findall(r"(\S+?)=(\[[^\]]*\]|[^\s)]+)", m.group(2)))
    bad = []
    for k in ("نظيفة_غير_PASS", "BROKEN", "غير_مقيس", "فوتت", "فوتت_مسموح",
              "بوابات_بلا_كاناري", "كاناري_لاغي"):
        v = fields.get(k, "")
        if v.startswith("["):
            if v != "[]":
                bad.append(k + "=" + v)
        elif v.isdigit() and v != "0":
            bad.append(k + "=" + v)
    for k in ("زرع_نجح", "اتمسك"):
        v = fields.get(k, "")
        if "/" in v:
            a, b = v.split("/", 1)
            if a != b:
                bad.append(k + "=" + v)
    return m.group(1), bad


def canary(root="."):
    from canary_harness import run
    clean = ("G1 أمسكت x.kt\nG2 أمسكت y.kt\nG3 أمسكت z.kt\n")
    missed = clean + "G4 فوتت w.kt\n"
    unmeasured = clean + "G5 غير مقيسة — محتاجة بيانات حقيقية\n"

    def case(log):
        rc, line = summarize(log, 5, 5)
        return (rc == 0), line

    # سطر حكم فيه شرط فاشل والأربعة أرقام كلها سليمة — ده اللي كان بيخرج بـ1 بلا سبب.
    blind = ("G1 أمسكت x.kt\n"
             "# SELFTEST FAIL (نظيفة_غير_PASS=[G9] BROKEN=[] غير_مقيس=0 [] اتمسك=5/5 فوتت=[] "
             "فوتت_مسموح=[] بوابات_بلا_كاناري=[] زرع_نجح=5/5 كاناري_لاغي=0)\n")

    def names():
        return reasons(blind)[1] == ["نظيفة_غير_PASS=[G9]"]

    return run("SELFTEST_REPORT", [
        ("سجل نظيف ⇒ PASS", True, lambda: case(clean)),
        ("سجل فيه «فوتت» ⇒ FAIL", False, lambda: case(missed)),
        ("سجل فيه «غير مقيسة» ⇒ FAIL", False, lambda: case(unmeasured)),
        ("سطر الحكم بيسمّي الشرط", True, names),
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
    verdict, bad = reasons(out)
    print(line + " EXIT=%d" % p.returncode)
    if verdict:
        print("SELFTEST_LINE # SELFTEST %s (%s)" % (verdict, " · ".join(bad) if bad else "بلا شرط فاشل"))
    if p.returncode != 0 or rc != 0:
        if bad:
            print("::error::selftest ناقص — الشرط اللي فشّل: " + " · ".join(bad))
        elif verdict:
            print("::error::selftest ناقص — السيلفتست خرج بـ%d وسطر الحكم %s بلا شرط مقروء"
                  % (p.returncode, verdict))
        else:
            print("::error::selftest ناقص — مفيش سطر «# SELFTEST» في المخرَج، فالحكم مش مقروء")
        return 1
    return 0


if __name__ == "__main__":
    sys.exit(main(sys.argv[1:]))
