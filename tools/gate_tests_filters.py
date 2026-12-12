#!/usr/bin/env python3
# © زاد المسلم · 2026
"""G148 — كل `--tests 'X'` في أي workflow لازم يطابق ملف موجود في `git ls-files`.

العيب اللي اتولدت منه (2026-12-12): Gradle بيرجّع **نجاح** لو `--tests` ما طابقش أي كلاس.
يعني خطوة «شغّل التستات» بتطلع خضرا وهي ما شغّلتش ولا تست. نفس فئة `am instrument` اللي بيرجّع 0
مع فشل في النص: **أداة بتقول «تم» على «صفر».

الحكم: كل نمط `--tests 'PATTERN'` في `.github/workflows/*.yml` بيتحوّل لـregex، ولو ما طابقش
أي ملف متتبَّع في `git ls-files` ⇒ FAIL بالملف والسطر والنمط.

الاستخدام:
    python3 tools/gate_tests_filters.py --selftest
    python3 tools/gate_tests_filters.py --root .

أكواد الخروج: ٠ = كل الفلاتر بتطابق · ١ = فلتر ما بيطابقش · ٢ = مش مقيس (مفيش workflows)
"""

import fnmatch
import os
import re
import subprocess
import sys
import tempfile

PAT = re.compile(r"--tests\s+'([^']+)'|--tests\s+\"([^\"]+)\"")


def _patterns(text):
    out = []
    for m in PAT.finditer(text):
        out.append(m.group(1) or m.group(2))
    return out


def _tracked(root):
    r = subprocess.run(["git", "ls-files", "-z"], cwd=root, capture_output=True, text=True)
    if r.returncode != 0:
        return None
    return [p for p in r.stdout.split("\0") if p.strip()]


def scan(root):
    """يرجّع (fails, checked, files) — fails قائمة (workflow, pattern, why)."""
    wf_dir = os.path.join(root, ".github", "workflows")
    if not os.path.isdir(wf_dir):
        return None, 0, 0
    tracked = _tracked(root)
    if tracked is None:
        return None, 0, 0
    fails, checked, files, dynamic = [], 0, 0, []
    for name in sorted(os.listdir(wf_dir)):
        if not name.endswith((".yml", ".yaml")):
            continue
        files += 1
        text = open(os.path.join(wf_dir, name), encoding="utf-8", errors="replace").read()
        for pat in _patterns(text):
            # فلتر ديناميكي (`${{ … }}`) مش ممكن يتأكد منه ساكنًا. ما بيتحسبش PASS — بيتطبع بالاسم
            # كـ«غير قابل للتحقق»، وكل workflow فيه واحد لازم يكون فيه حارس وقت التشغيل:
            # صفر ملف JUnit ⇒ فشل (زي ما عملنا في ci.yml).
            if "${{" in pat:
                dynamic.append((name, pat))
                continue
            checked += 1
            # Gradle --tests يقبل wildcards؛ نطابق بها على مسار الملف ثم على اسم الكلاس
            glob = "*" + pat.strip("*") + "*"
            hit = [p for p in tracked if fnmatch.fnmatch(os.path.basename(p), glob)]
            if not hit:
                fails.append((name, pat, "مفيش ملف متتبَّع اسمه يطابق %r" % glob))
    return fails, checked, files, dynamic


def gate(root="."):
    r = scan(root)
    if r[0] is None:
        return False, "مفيش .github/workflows أو git ls-files فشل — مش مقيس، مش PASS"
    fails, checked, files, dynamic = r
    if files == 0:
        return False, "صفر ملف workflow — مش مقيس"
    if fails:
        first = " · ".join("%s: %s" % (f[0], f[1]) for f in fails[:5])
        return False, ("فلاتر ما بتطابقش أي ملف=%d من %d [%s]" % (len(fails), checked, first))
    return True, ("كل فلاتر --tests بتطابق ملف متتبَّع · فلاتر=%d · ملفات=%d"
                  % (checked, files)
                  + (" · ديناميكي(مش متحقق ساكنًا)=%d [%s]" % (len(dynamic), " · ".join("%s: %s" % d for d in dynamic)) if dynamic else ""))


def selftest():
    ok = True
    with tempfile.TemporaryDirectory() as td:
        os.makedirs(os.path.join(td, ".github", "workflows"))
        os.makedirs(os.path.join(td, "app/src/test/java/pkg"))
        open(os.path.join(td, "app/src/test/java/pkg/RealTest.kt"), "w").write("class RealTest\n")
        wf = os.path.join(td, ".github", "workflows", "ci.yml")
        # (١) فلتر بيطابق ملف موجود ⇒ صفر
        open(wf, "w").write("run: gradle :app:testDebugUnitTest --tests '*RealTest*'\n")
        subprocess.run(["git", "init", "-q"], cwd=td)
        subprocess.run(["git", "add", "-A"], cwd=td)
        fails, checked, files, _dyn = scan(td)
        if checked == 1 and not fails:
            print("SELFTEST OK: فلتر بيطابق ملف متتبَّع ⇒ صفر مخالفة")
        else:
            print("SELFTEST FAIL: متوقع 0 مخالفة، طلع %s (checked=%d)" % (fails, checked))
            ok = False
        # (٢) فلتر على كلاس مش موجود ⇒ يتمسك بالاسم
        open(wf, "w").write("run: gradle :app:testDebugUnitTest --tests '*GhostTest*'\n")
        fails, checked, _, _dyn = scan(td)
        if len(fails) == 1 and "GhostTest" in fails[0][1]:
            print("SELFTEST OK: فلتر على كلاس مش موجود ⇒ اتمسك بالاسم (ci.yml: *GhostTest*)")
        else:
            print("SELFTEST FAIL: كان المفروض يتمسك بـGhostTest، طلع %s" % (fails,))
            ok = False
        # (٣) مفيش workflows ⇒ مش مقيس، مش PASS
        with tempfile.TemporaryDirectory() as empty:
            r = gate(empty)
            if r[0] is False:
                print("SELFTEST OK: شجرة بلا workflows ⇒ False (مش مقيس، مش PASS)")
            else:
                print("SELFTEST FAIL: شجرة فاضية طلعت %r" % (r,))
                ok = False
    return 0 if ok else 1


def main(argv):
    args = list(argv[1:])
    if "--selftest" in args:
        return selftest()
    root = "."
    if "--root" in args:
        root = args[args.index("--root") + 1]
    elif args:
        root = args[0]
    ok, why = gate(root)
    print(("G148 PASS · " if ok else "G148 FAIL · ") + why)
    return 0 if ok else 1


if __name__ == "__main__":
    sys.exit(main(sys.argv))
