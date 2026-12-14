#!/usr/bin/env python3
# -*- coding: utf-8 -*-
"""كاناري صنف (أ): «الفشل لازم يطلع بسببه».

2026-12-14 (أمر main): في ٩ مواضع في الوركفلوات، سطر زي
    L=$(grep -E "^e: |error:" compile.log | head -20 | sed ':a;N;$!ba;s/\n/%0A/g')
بيشتغل جوّه فرع فشل. `grep` بيرجع 1 لما مفيش سطر مطابق، والرَنَر بيشغّل `bash -e`،
فالخطوة كانت بتموت **قبل** الأنوتيشن: الجوب أحمر ومفيش سبب.

الك اناري ده بيثبت الحاجتين:
  ١) الشكل القديم بيموت فعلًا على لوج فشل بلا سطر `e:` (وده اللي اتصلح).
  ٢) الشكل الجديد (|| true + بديل مسمّى) بيعدّي وبيطلع سبب، على لوج فشل **وعلى** لوج نضيف.
أي واحدة تفشل ⇒ الملف يخرج 1.
"""
import os
import subprocess
import sys
import tempfile

OLD = ('L=$(grep -E "^e: |error:" compile.log | head -20 | sed \':a;N;$!ba;s/\\n/%0A/g\'); '
       'echo "ANNOT=$L"')
NEW = ('L=$(grep -E "^e: |error:" compile.log | head -20 | sed \':a;N;$!ba;s/\\n/%0A/g\' || true); '
       '[ -n "$L" ] || L="مفيش سطر يطابق فلتر الأخطاء في اللوج — السبب في آخر ٤٠ سطر تحت"; '
       'echo "ANNOT=$L"')

FAIL_LOG = [
    "> Task :app:compileDebugKotlin FAILED",
    "FAILURE: Build failed with an exception.",
    "* What went wrong:",
    "Execution failed for task ':app:compileDebugKotlin'.",
    "> Command line is too long.",
]
CLEAN_LOG = ["BUILD SUCCESSFUL in 41s", "37 actionable tasks: 37 executed"]


def run(snippet, log_lines):
    d = tempfile.mkdtemp(prefix="creason-")
    with open(os.path.join(d, "compile.log"), "w", encoding="utf-8") as f:
        f.write("\n".join(log_lines) + "\n")
    p = subprocess.run(["bash", "-eo", "pipefail", "-c", snippet],
                       cwd=d, capture_output=True, text=True)
    return p.returncode, (p.stdout or "") + (p.stderr or "")


def main():
    bad = 0
    rc, out = run(OLD, FAIL_LOG)
    ok = rc != 0 and "ANNOT=" not in out
    print(("PASS" if ok else "FAIL") + " old_snippet_dies_on_failure_without_e_line rc=%d" % rc)
    bad += 0 if ok else 1

    rc, out = run(NEW, FAIL_LOG)
    reason = out.split("ANNOT=", 1)[1].strip() if "ANNOT=" in out else ""
    ok = rc == 0 and reason != ""
    print(("PASS" if ok else "FAIL") + " new_snippet_keeps_a_reason rc=%d reason_len=%d" % (rc, len(reason)))
    bad += 0 if ok else 1

    rc, out = run(NEW, CLEAN_LOG)
    ok = rc == 0 and "ANNOT=" in out
    print(("PASS" if ok else "FAIL") + " new_snippet_survives_a_clean_log rc=%d" % rc)
    bad += 0 if ok else 1

    print("COMPILE_REASON_SELFTEST %s (%d فشل)" % ("ok" if bad == 0 else "FAILED", bad))
    return 0 if bad == 0 else 1


if __name__ == "__main__":
    sys.exit(main())
