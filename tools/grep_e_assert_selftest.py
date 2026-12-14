#!/usr/bin/env python3
# -*- coding: utf-8 -*-
"""كاناري صنف (ج): «التأكيد لازم يقول سببه».

2026-12-14 (أمر main): موضعين غياب المطابقة فيهم **فشل حقيقي**، فمش صح نأمّنهم بـ`|| true`
ونسيبهم يعدّوا. الصح إن الفشل يفضل فشل، ويطلع **بسبب مسمّى** بدل `exit 1` عريان:
  · emulator-matrix.yml — التطبيق مش في قايمة الحزم بعد التسطيب.
  · smoke.yml — فلتر أخطاء السويب ما طابقش.

الكاناري بيثبت: الحاضر يعدّي · الغايب يفشل · والفشل بيقول سببه.
"""
import os
import subprocess
import sys

ROOT = os.path.abspath(os.path.join(os.path.dirname(__file__), ".."))
WF = os.path.join(ROOT, ".github", "workflows")
APP_ID = "com.zadmuslim.app2"
SNIPPET = ('printf "%s\\n" "$PM_OUT" | grep "$APP_ID" || '
           '{ echo "::error::APP_NOT_INSTALLED app=$APP_ID — التطبيق مش في قايمة الحزم بعد التسطيب"; exit 1; }')


def run(pm_out):
    env = dict(os.environ, PM_OUT=pm_out, APP_ID=APP_ID)
    p = subprocess.run(["bash", "-eo", "pipefail", "-c", SNIPPET], env=env,
                       capture_output=True, text=True)
    return p.returncode, (p.stdout or "") + (p.stderr or "")


def main():
    bad = 0
    rc, out = run("package:android\npackage:%s" % APP_ID)
    ok = rc == 0
    print(("PASS" if ok else "FAIL") + " installed_passes rc=%d" % rc)
    bad += 0 if ok else 1

    rc, out = run("package:android\npackage:com.other")
    ok = rc == 1 and "APP_NOT_INSTALLED" in out
    print(("PASS" if ok else "FAIL") + " missing_fails_with_a_named_reason rc=%d" % rc)
    bad += 0 if ok else 1

    checks = [("emulator-matrix.yml", 'adb shell pm list packages | grep "$APP_ID"', "APP_NOT_INSTALLED"),
              ("smoke.yml", "grep -E 'AssertionError|Error in |Tests run' sweep.txt | head -5", "مفيش سطر مطابق")]
    for fn, marker, want in checks:
        text = open(os.path.join(WF, fn), encoding="utf-8").read().split("\n")
        hits = [l for l in text if l.strip().startswith(marker)]
        ok = bool(hits) and "||" in hits[0] and want in hits[0]
        print(("PASS" if ok else "FAIL") + " guarded_with_reason %s" % fn)
        bad += 0 if ok else 1

    print("GREP_E_ASSERT_SELFTEST %s (%d فشل)" % ("ok" if bad == 0 else "FAILED", bad))
    return 0 if bad == 0 else 1


if __name__ == "__main__":
    sys.exit(main())
