#!/usr/bin/env python3
# © زاد المسلم · 2026
"""G482/G483: الرقم لازم يمشي بشجرته ومقامه، والباتش لازم يعلن قاعدته.

**ليه (G482):** قواعد القياس (tools/MEASUREMENT_RULES.md) القاعدة ١ و٢: أي رقم بيتقرا مع
الكوميت اللي اتقاس عليه، وجنبه العدّاد اللي اتفحص. النهاردة رقم اتقال على فرع واتفهم على فرع
تاني (٦٢ موضع على main مقابل ٩٣ على فرع التكامل) — الرقم نفسه كان صح، والشجرة كانت غلط.
البوابة دي بتمنع الرقم بلا شجرة أو بلا مقام من إنه يتولّد أصلًا: العدّاد بيرفض يطبع رقم
من غير `sha=` ومن غير `المفحوص=`، وتصنيف المواضع بيتأكد إن مجموع الأصناف = عدد المواضع.

**ليه (G483):** باتش بيتولّد على رأس، والرأس بيتحرك تحته (٥ نسخ في يوم واحد). الباتش لازم
يعلن `# base-sha:` والكوميت يكون موجود، والباتش يعدّي `git apply --check` على قاعدة نظيفة.

usage:
  python3 tools/gate/gate_measurement.py <tree>                 # G482
  python3 tools/gate/gate_measurement.py --patch <file> <tree>   # G483
  python3 tools/gate/gate_measurement.py --selftest
"""
import glob
import os
import re
import shutil
import subprocess
import sys
import tempfile

NAME = "الرقم بشجرته ومقامه (sha + المفحوص + مجموع الأصناف)"
NAME_PATCH = "الباتش بيعلن base-sha والكوميت موجود والباتش بيركب على قاعدته"
DIRS = ("app/src/test", "app/src/androidTest", "core/src/test", "zpk/src/test",
        "content/src/test", "rig")
HELPER = "app/src/testShared/java/com/zadmuslim/app2/UiWait.kt"
CALL = "scrollToAndAssert"


def _code_only(t):
    t = re.sub(r'/\*.*?\*/', '', t, flags=re.S)
    return "\n".join(re.sub(r'//.*$', '', l) for l in t.splitlines())


def _sha(root):
    try:
        r = subprocess.run(["git", "-C", root, "rev-parse", "--short", "HEAD"],
                           capture_output=True, text=True)
        return r.stdout.strip() or None
    except Exception:
        return None


def measure(root):
    """(نص القياس, ok) — بيرفض يرجّع رقم من غير شجرة أو مقام."""
    sha = _sha(root)
    sites, files_with, scanned = [], set(), 0
    for rel in DIRS:
        d = os.path.join(root, rel)
        if not os.path.isdir(d):
            continue
        for p in sorted(glob.glob(os.path.join(d, "**", "*.kt"), recursive=True)):
            if "/build/" in p.replace("\\", "/"):
                continue
            scanned += 1
            relp = os.path.relpath(p, root).replace(os.sep, "/")
            if relp.endswith("UiWaitCanaryTest.kt"):
                continue
            for i, line in enumerate(_code_only(open(p, encoding="utf-8", errors="replace").read()).splitlines(), 1):
                if CALL in line:
                    sites.append((relp, i, line))
                    files_with.add(relp)
    if not sha:
        return ("MISSING: مفيش sha للشجرة — رقم بلا شجرة مرفوض (قاعدة ١)", False)
    if scanned == 0:
        return ("MISSING: صفر ملفات مفحوصة — صفر مدخلات مش نجاح (قاعدة ٥)", False)
    # التصنيف: كل موضع في صنف واحد بالظبط، والمجموع لازم يساوي العدد
    buckets = {"شاشات الرئيسية": 0, "صفوف بيانات": 0, "مشروط بالبيانات المشحونة": 0, "جوه شاشة": 0}
    for relp, i, line in sites:
        if 'hasTestTag("home_' in line:
            buckets["شاشات الرئيسية"] += 1
        elif "calendars_hol" in line or 'hasTestTag("sec_' in line:
            buckets["مشروط بالبيانات المشحونة"] += 1
        elif any(x in line for x in ("hasText(", "_row_", "oi_legacy", "hasTestTag(tag)")):
            buckets["صفوف بيانات"] += 1
        else:
            buckets["جوه شاشة"] += 1
    total = sum(buckets.values())
    parts = " · ".join("%s=%d" % (k, v) for k, v in buckets.items())
    txt = ("المواضع=%d · الملفات=%d · المفحوص=%d ملف · sha=%s · %s · مجموع_الأصناف=%d"
           % (len(sites), len(files_with), scanned, sha, parts, total))
    if total != len(sites):
        return (txt + " ⇒ مجموع الأصناف مش مطابق (قاعدة ٢)", False)
    return (txt, True)


def gate_measurement(root):
    """(ok, detail) — G482."""
    txt, ok = measure(root)
    return ok, txt


def patch_base(patch_path):
    """(base_sha أو None) — الباتش لازم يعلن قاعدته."""
    try:
        head = open(patch_path, encoding="utf-8", errors="replace").read(4000)
    except OSError:
        return None
    m = re.search(r'^#\s*base-sha:\s*([0-9a-f]{7,40})', head, re.M)
    return m.group(1) if m else None


def gate_patch_base(root, patch_path):
    """(ok, detail) — G483: قاعدة معلنة + الكوميت موجود + `git apply --check` على قاعدة نظيفة."""
    base = patch_base(patch_path)
    if not base:
        return False, "الباتش مش بيعلن `# base-sha:` — باتش بلا قاعدة مرفوض (قاعدة ١)"
    r = subprocess.run(["git", "-C", root, "cat-file", "-e", base + "^{commit}"],
                       capture_output=True, text=True)
    if r.returncode != 0:
        return False, "الكوميت %s مش موجود في الشجرة — القاعدة مش متحققة" % base
    tmp = tempfile.mkdtemp()
    try:
        wt = os.path.join(tmp, "wt")
        r = subprocess.run(["git", "-C", root, "worktree", "add", "--detach", wt, base],
                           capture_output=True, text=True)
        if r.returncode != 0:
            return False, "مش قادر أعمل worktree على %s: %s" % (base, r.stderr.strip()[:120])
        r = subprocess.run(["git", "-C", wt, "apply", "--check", os.path.abspath(patch_path)],
                           capture_output=True, text=True)
        if r.returncode != 0:
            return False, "الباتش مش بيركب على %s: %s" % (base, (r.stderr or r.stdout).strip()[:160])
        return True, "القاعدة=%s · الكوميت موجود · git apply --check نضيف" % base
    finally:
        subprocess.run(["git", "-C", root, "worktree", "remove", "--force",
                        os.path.join(tmp, "wt")], capture_output=True, text=True)
        shutil.rmtree(tmp, ignore_errors=True)


def _selftest():
    checks = []
    base = tempfile.mkdtemp()
    try:
        # شجرة مصنوعة داخل git: ملف تست واحد + helper
        t = os.path.join(base, "t")
        os.makedirs(os.path.join(t, "app/src/test/java/pkg"))
        os.makedirs(os.path.dirname(os.path.join(t, HELPER)))
        open(os.path.join(t, HELPER), "w", encoding="utf-8").write("const val MAX_SCROLL_ATTEMPTS = 10\n")
        open(os.path.join(t, "app/src/test/java/pkg/OkTest.kt"), "w", encoding="utf-8").write(
            'package pkg\n\nclass OkTest { fun f(c: Any) { c.scrollToAndAssert(hasTestTag("a")) } }\n')
        for cmd in (["git", "init", "-q", "."], ["git", "add", "-A"],
                    ["git", "-c", "user.email=a@b", "-c", "user.name=a", "commit", "-qm", "x"]):
            subprocess.run(cmd, cwd=t, capture_output=True, text=True)
        sha = _sha(t)

        # ١) موجب: شجرة git + موضع واحد ⇒ الرقم بيطلع بـsha والمفحوص ومجموع مطابق
        ok, d = gate_measurement(t)
        checks.append(("موجب · رقم بـsha ومقام ومجموع مطابق",
                       ok and ("sha=" + str(sha)) in d and "المفحوص=" in d and "مجموع_الأصناف=1" in d, d))

        # ٢) سالب: نفس الشجرة بلا git ⇒ MISSING مش رقم
        nogit = os.path.join(base, "nogit")
        shutil.copytree(t, nogit, ignore=shutil.ignore_patterns(".git"))
        ok, d = gate_measurement(nogit)
        checks.append(("سالب · شجرة بلا git ⇒ MISSING مش رقم", (not ok) and "MISSING" in d, d))

        # ٣) سالب: شجرة بلا مجلدات تست ⇒ MISSING
        empty = os.path.join(base, "empty")
        os.makedirs(os.path.dirname(os.path.join(empty, HELPER)))
        open(os.path.join(empty, HELPER), "w", encoding="utf-8").write("x\n")
        subprocess.run(["git", "init", "-q", "."], cwd=empty, capture_output=True, text=True)
        subprocess.run(["git", "add", "-A"], cwd=empty, capture_output=True, text=True)
        subprocess.run(["git", "-c", "user.email=a@b", "-c", "user.name=a", "commit", "-qm", "x"],
                       cwd=empty, capture_output=True, text=True)
        ok, d = gate_measurement(empty)
        checks.append(("سالب · صفر ملفات مفحوصة ⇒ MISSING", (not ok) and "MISSING" in d, d))

        # ٤) سالب · باتش بلا base-sha ⇒ مرفوض
        p1 = os.path.join(base, "nobase.patch")
        open(p1, "w", encoding="utf-8").write("--- a/x\n+++ b/x\n@@ -1 +1 @@\n-a\n+b\n")
        ok, d = gate_patch_base(t, p1)
        checks.append(("سالب · باتش بلا base-sha ⇒ مرفوض", (not ok) and "base-sha" in d, d))

        # ٥) سالب · base-sha مش موجود ⇒ مرفوض
        p2 = os.path.join(base, "badbase.patch")
        open(p2, "w", encoding="utf-8").write("# base-sha: deadbeef\n--- a/x\n+++ b/x\n@@ -1 +1 @@\n-a\n+b\n")
        ok, d = gate_patch_base(t, p2)
        checks.append(("سالب · base-sha وهمي ⇒ مرفوض", (not ok) and "مش موجود" in d, d))

        # ٦) موجب · باتش معلن على الـHEAD وبيركب ⇒ مقبول
        open(os.path.join(t, "app/src/test/java/pkg/New.kt"), "w", encoding="utf-8").write("class New\n")
        subprocess.run(["git", "add", "-N", "app/src/test/java/pkg/New.kt"], cwd=t, capture_output=True, text=True)
        diff = subprocess.run(["git", "diff"], cwd=t, capture_output=True, text=True).stdout
        p3 = os.path.join(base, "good.patch")
        open(p3, "w", encoding="utf-8").write("# base-sha: %s\n" % sha + diff)
        ok, d = gate_patch_base(t, p3)
        checks.append(("موجب · باتش معلن بيركب على قاعدته", ok, d))
    finally:
        shutil.rmtree(base, ignore_errors=True)

    allok = True
    for name, passed, detail in checks:
        print(("%s  %s — %s" % ("PASS" if passed else "FAIL", name, str(detail)[:120])))
        allok &= passed
    print("# SELFTEST %s (%d/%d)" % ("PASS" if allok else "FAIL",
                                     sum(1 for c in checks if c[1]), len(checks)))
    return 0 if allok else 1


if __name__ == "__main__":
    a = sys.argv[1:]
    if "--selftest" in a:
        sys.exit(_selftest())
    if "--patch" in a:
        i = a.index("--patch")
        patch = a[i + 1]
        tree = a[i + 2] if len(a) > i + 2 else "."
        ok, d = gate_patch_base(tree, patch)
        print(("PASS " if ok else "FAIL ") + NAME_PATCH + " — " + d)
        sys.exit(0 if ok else 1)
    if not a:
        print(__doc__)
        sys.exit(2)
    ok, d = gate_measurement(a[0])
    print(("PASS " if ok else "FAIL ") + NAME + " — " + d)
    sys.exit(0 if ok else 1)
