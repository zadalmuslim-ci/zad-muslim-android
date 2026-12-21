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
    python3 tools/gate_tests_filters.py --canary      (نفس --selftest)
    python3 tools/gate_tests_filters.py --root .

أكواد الخروج: ٠ = كل الفلاتر بتطابق · ١ = فلتر ما بيطابقش · ٢ = مش مقيس (مفيش workflows)
"""

import fnmatch
import os
import re
import subprocess
import sys
import tempfile
from gate_common import missing_artifact

PAT = re.compile(r"--tests\s+'([^']+)'|--tests\s+\"([^\"]+)\"")
# حارس وقت التشغيل: صفر ملف JUnit (أو صفر تست) ⇒ فشل. لازم يكون في نفس الـworkflow.
GUARD = re.compile(r'XML[^\n]*?-eq\s*0|APP_TEST_XML|APP_TESTS_RUN')
# 2026-12-12 (قرار main، الحل أ): الفلتر الديناميكي مسموح بشرطين:
#   (١) حارس وقت التشغيل إن صفر XML = فشل (بالشكل القديم أو بعدّ الشظايا).
#   (٢) القايمة مولَّدة من tools/app_test_shards.py، والبوابة بتشغّل المولّد بنفسها وتتأكد إن
#       كل كلاس طلع موجود فعلًا كملف متتبَّع. مش تسامح — تحقّق بديل بنفس القوة.
SHARD_GUARD = re.compile(r'\[\s*"?\$n"?\s*-gt\s*0\s*\]')
SHARD_GEN = re.compile(r'tools/app_test_shards\.py')
# 2026-12-14: الحارس وقت التشغيل بيتبني بأشكال. `judge.yml` خطوة ٤ بتلف على فلترين وتعدّ
# `testcase` اللي بيطابق من `test-results/testDebugUnitTest/*.xml`، وبتطبع `::error::` وتخرج
# بـ`sys.exit(1)` لما `hits==0`. ده نفس الحارس اللي GUARD بيدوّر عليه، بشكل تالت — والبوابة
# كانت بتحمرّ عليه وتقول «فلتر ديناميكي بدون حارس». الشكل الجديد بيتقبل **بشرطين مع بعض**:
# الملف بيقرا XML نتائج فعلًا، وفيه خروج غير صفري على صفر إصابة.
XML_READ = re.compile(r'test-results/[^\s\'"]*\.xml|test-results/testDebugUnitTest')
ZERO_EXIT = re.compile(r'hits\s*==\s*0[\s\S]{0,240}?sys\.exit\(1\)')
XML_ZERO_GUARD = (XML_READ, ZERO_EXIT)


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


def _shard_classes(root):
    """يشغّل مولّد الشظايا على الشجرة ويرجّع الكلاسات اللي طلعت — None لو المولّد مش موجود أو فشل."""
    script = os.path.join(root, 'tools', 'app_test_shards.py')
    if not os.path.isfile(script):
        return None
    with tempfile.TemporaryDirectory() as out:
        r = subprocess.run([sys.executable, script, '--shards', '6', '--out-dir', out],
                           cwd=root, capture_output=True, text=True)
        if r.returncode != 0:
            return None
        classes = []
        for name in sorted(os.listdir(out)):
            if name.startswith('shard-'):
                with open(os.path.join(out, name), encoding='utf-8') as fh:
                    classes += [line.strip() for line in fh if line.strip()]
        return classes


def _untracked_classes(root, tracked):
    """كلاسات الشظايا اللي مالهاش ملف متتبَّع — None لو المولّد مشتغلش."""
    classes = _shard_classes(root)
    if classes is None:
        return None
    missing = []
    for fqcn in classes:
        simple = fqcn.rsplit('.', 1)[-1]
        if not any(os.path.basename(p) == simple + '.kt' for p in tracked):
            missing.append(fqcn)
    return missing


def scan(root):
    """يرجّع (fails, checked, files) — fails قائمة (workflow, pattern, why)."""
    wf_dir = os.path.join(root, ".github", "workflows")
    if not os.path.isdir(wf_dir):
        return None, 0, 0
    tracked = _tracked(root)
    if tracked is None:
        return None, 0, 0
    fails, checked, files, dynamic = [], 0, 0, []
    verified = []
    for name in sorted(os.listdir(wf_dir)):
        if not name.endswith((".yml", ".yaml")):
            continue
        files += 1
        text = open(os.path.join(wf_dir, name), encoding="utf-8", errors="replace").read()
        for pat in _patterns(text):
            # فلتر ديناميكي (`${{ … }}`) مش ممكن يتأكد منه ساكنًا. ما بيتحسبش PASS — بيتطبع بالاسم
            # كـ«غير قابل للتحقق»، وكل workflow فيه واحد لازم يكون فيه حارس وقت التشغيل:
            # صفر ملف JUnit ⇒ فشل (زي ما عملنا في ci.yml).
            # 2026-12-12: الفلتر ممكن يكون **متغير شل** (`"$f"`) مش بس تعبير GitHub (`${{ … }}`).
            # أول نسخة من `verify-patch.yml` بتلف على فلاتر متعددة بـ`--tests "$f"` فالبوابة شافته
            # «فلتر اسمه $f» وحمرت — false positive. بس التساهل مع الديناميكي لازم يبقى **بشرط**:
            # الفلتر الديناميكي مسموح فقط لو نفس الـworkflow فيه **حارس صفر-XML وقت التشغيل**،
            # وإلا يبقى الطريق مفتوح لخطوة تقول «نجحت» وهي شغّلت صفر تست.
            if "${{" in pat or "$" in pat:
                dynamic.append((name, pat))
                if not (GUARD.search(text) or SHARD_GUARD.search(text)
                        or (XML_READ.search(text) and ZERO_EXIT.search(text))):
                    fails.append((name, pat, "فلتر ديناميكي بدون حارس صفر-XML وقت التشغيل"))
                if SHARD_GEN.search(text):
                    missing = _untracked_classes(root, tracked)
                    if missing is None:
                        fails.append((name, pat, "مولّد الشظايا مشتغلش على الشجرة"))
                    elif missing:
                        fails.append((name, pat, "الشظايا بتولّد كلاسات مش متتبَّعة: " + ", ".join(missing[:3])))
                    else:
                        verified.append((name, pat))
                continue
            checked += 1
            # 2026-12-13 (G148 كان بيفشل على فلتر صحيح): Gradle `--tests` بياخد **اسم كلاس
            # مؤهَّل بالباكدج** (`zadcore.PrayerTimesEngineMeasureTest`)، والبوابة كانت بتطابق
            # النمط كله على `basename` — فالباكدج بيخلّي المطابقة مستحيلة ⇒ FAIL كاذب على فلتر
            # سليم. الإصلاح بيفصل الباكدج عن الكلاس ويتحقق من الاتنين، مش بيتساهل:
            #   (١) الكلاس لازم يطابق `basename` لملف متتبَّع.
            #   (٢) لو النمط فيه باكدج، مسار الملف المتتبَّع لازم يحتوي مسار الباكدج (`a/b/`).
            # كده فلتر باكدج غلط لسه بيفشل، وفلتر سليم بيعدّي.
            raw = pat.strip("*")
            pkg, _, simple = raw.rpartition(".")
            glob = "*" + simple + "*"
            hit = [p for p in tracked if fnmatch.fnmatch(os.path.basename(p), glob)]
            if hit and pkg and "*" not in pkg:
                pkg_path = pkg.replace(".", "/") + "/"
                hit = [p for p in hit if pkg_path in p]
                if not hit:
                    fails.append((name, pat, "الملف موجود بس مش في الباكدج %r" % pkg))
                    continue
            if not hit:
                fails.append((name, pat, "مفيش ملف متتبَّع اسمه يطابق %r" % glob))
    return fails, checked, files, dynamic, verified


def gate(root="."):
    r = scan(root)
    if r[0] is None:
        return missing_artifact(".github/workflows + git ls-files")
    fails, checked, files, dynamic, verified = r
    if files == 0:
        return False, "صفر ملف workflow — مش مقيس"
    if fails:
        # 2026-12-14: الرسالة كانت بتطبع اسم الملف والنمط **وتسقط السبب** — فاللي بيقراها
        # يشوف `judge.yml: $F` ويفتكر إن المتغير مش متوسّع، بدل «مفيش حارس». السبب هو الحكم.
        first = " · ".join("%s: %s (%s)" % (f[0], f[1], f[2]) for f in fails[:5])
        return False, ("فلاتر ما بتطابقش أي ملف=%d من %d [%s]" % (len(fails), checked, first))
    return True, ("كل فلاتر --tests بتطابق ملف متتبَّع · فلاتر=%d · ملفات=%d · ديناميكي متحقَّق من مولّد الشظايا=%d"
                  % (checked, files, len(verified))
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
        fails, checked, files, _dyn, _ver = scan(td)
        if checked == 1 and not fails:
            print("SELFTEST OK: فلتر بيطابق ملف متتبَّع ⇒ صفر مخالفة")
        else:
            print("SELFTEST FAIL: متوقع 0 مخالفة، طلع %s (checked=%d)" % (fails, checked))
            ok = False
        # (٢ب) فلتر ديناميكي بدون حارس صفر-XML ⇒ يتمسك
        open(wf, "w").write("run: gradle :app:testDebugUnitTest --tests \"$f\"\n")
        fails, checked, _, _dyn, _ver = scan(td)
        if len(fails) == 1 and "حارس" in fails[0][2]:
            print("SELFTEST OK: فلتر متغير شل بدون حارس صفر-XML ⇒ اتمسك")
        else:
            print("SELFTEST FAIL: الديناميكي بدون حارس عدّى: %s" % (fails,))
            ok = False
        # (٢ج) نفس الفلتر + حارس ⇒ مسموح
        open(wf, "w").write('run: |\n  gradle :app:testDebugUnitTest --tests "$f"\n  if [ "${XML:-0}" -eq 0 ]; then exit 1; fi\n')
        fails, checked, _, _dyn, _ver = scan(td)
        if not fails and _dyn:
            print("SELFTEST OK: فلتر متغير شل + حارس صفر-XML ⇒ مسموح ومطبوع كديناميكي")
        else:
            print("SELFTEST FAIL: الديناميكي مع الحارس اترفض: %s" % (fails,))
            ok = False
        # (٢د) فلتر شل + مولّد شظايا بيولّد كلاس مش موجود ⇒ يتمسك (الكاناري بتاع الشظايا)
        os.makedirs(os.path.join(td, "tools"), exist_ok=True)
        open(os.path.join(td, "tools", "app_test_shards.py"), "w").write(
            "import argparse, os\n"
            "p = argparse.ArgumentParser(); p.add_argument('--shards', type=int); p.add_argument('--out-dir')\n"
            "a = p.parse_args(); os.makedirs(a.out_dir, exist_ok=True)\n"
            "open(os.path.join(a.out_dir, 'shard-1.txt'), 'w').write('pkg.GhostShardTest\\n')\n")
        subprocess.run(["git", "add", "-A"], cwd=td)
        open(wf, "w").write(
            'run: |\n  python3 tools/app_test_shards.py --shards 1 --out-dir /tmp/s\n'
            '  gradle :app:testDebugUnitTest --tests "$c"\n  if [ "$n" -gt 0 ]; then :; fi\n')
        fails, checked, _, _dyn, _ver = scan(td)
        if len(fails) == 1 and "مش متتبَّعة" in fails[0][2]:
            print("SELFTEST OK: مولّد شظايا بيولّد كلاس مش متتبَّع ⇒ اتمسك")
        else:
            print("SELFTEST FAIL: الشظايا الوهمية عدّت: %s" % (fails,))
            ok = False
        os.remove(os.path.join(td, "tools", "app_test_shards.py"))
        # (٢هـ) فلتر مؤهَّل بالباكدج والملف فعلًا في الباكدج ده ⇒ مسموح
        # (ده بالظبط اللي كان بيفشل كاذب على zadcore.PrayerTimesEngineMeasureTest)
        open(wf, "w").write("run: gradle :core:test --tests 'pkg.RealTest'\n")
        fails, checked, _, _dyn, _ver = scan(td)
        if not fails and checked == 1:
            print("SELFTEST OK: فلتر مؤهَّل بالباكدج وملفه في نفس الباكدج ⇒ مسموح")
        else:
            print("SELFTEST FAIL: فلتر مؤهَّل سليم اترفض: %s" % (fails,))
            ok = False
        # (٢و) نفس اسم الكلاس لكن باكدج غلط ⇒ يتمسك (مش تساهل مع النقطة)
        open(wf, "w").write("run: gradle :core:test --tests 'wrongpkg.RealTest'\n")
        fails, checked, _, _dyn, _ver = scan(td)
        if len(fails) == 1 and "الباكدج" in fails[0][2]:
            print("SELFTEST OK: فلتر باسم كلاس موجود في باكدج غلط ⇒ اتمسك")
        else:
            print("SELFTEST FAIL: الباكدج الغلط عدّى: %s" % (fails,))
            ok = False
        # (٢) فلتر على كلاس مش موجود ⇒ يتمسك بالاسم
        open(wf, "w").write("run: gradle :app:testDebugUnitTest --tests '*GhostTest*'\n")
        fails, checked, _, _dyn, _ver = scan(td)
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
    if "--selftest" in args or "--canary" in args:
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
