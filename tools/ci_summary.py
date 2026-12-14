#!/usr/bin/env python3
# © زاد المسلم · 2026
"""ملخص تشغيل تستات، من ملفات JUnit XML نفسها — مش من stdout.

الاستخدام:
    python3 tools/ci_summary.py app/build/test-results/testDebugUnitTest \
        [--unmeasured app/build/test-out/unmeasured.txt] \
        [--expected-from app/src/test]

بيطبع الأربعة أرقام اللي الحكم بيتاخد بيها:
    STARTED       عدد التستات اللي بدأت فعلًا (صفوف <testcase> في الـXML)
    PASSED        اللي عدّى
    FAILED        اللي فشل (failure + error)
    NEVER_STARTED اللي ما بدأش خالص = المتوقع من المصدر − اللي بدأ

و«المتوقع» بيتحسب من `@Test` في ملفات المصدر نفسها (حد أدنى: التستات البارامترية بتتفرّع لأكتر من حالة).
يعني NEVER_STARTED هو الرقم اللي كان غايب: صفر تست بدأ كان بيتطبع «total=0» ويبان أخضر.

**بيرجع بكود فشل (1) لو:** مفيش ولا XML (يعني الخطوة ما اشتغلتش أو اتقتلت بالوقت) · أو فيه تست ما بدأش.
مفيش سقف نتيجة هنا: ده إبلاغ عن قياس، والقرار من gradle. بس «ما قِسناش» مش نجاح.
"""
import fnmatch
import glob
import os
import re
import sys
import xml.etree.ElementTree as ET

TEST_ANNOT = re.compile(r"^\s*@(Test|ParameterizedTest|TestFactory|RepeatedTest)\b")


def _matches(name, patterns):
    """Gradle `--tests` patterns are globs on the fully-qualified class name.

    A test class lives in a file named after it, so the file stem stands in for the class
    name here. Matching the stem and the `com.zadmuslim.app2.` form covers both the short
    pattern (`ScreenProbeDataTest`) and the star forms (`*WaveOneRecords*Test`).
    """
    for p in patterns:
        if fnmatch.fnmatchcase(name, p) or fnmatch.fnmatchcase("com.zadmuslim.app2." + name, p):
            return True
    return False


def count_expected(src_dir, patterns=None):
    """Return (all @Test in the source, the subset in classes the filter names).

    With no patterns the second number equals the first: that is the full-run denominator.
    """
    total = 0
    matched = 0
    for f in glob.glob(os.path.join(src_dir, "**", "*.kt"), recursive=True):
        n = 0
        try:
            for line in open(f, encoding="utf-8", errors="replace"):
                if TEST_ANNOT.match(line):
                    n += 1
        except OSError:
            continue
        total += n
        if patterns and _matches(os.path.splitext(os.path.basename(f))[0], patterns):
            matched += n
    return total, matched


def main() -> int:
    args = sys.argv[1:]
    unmeasured = None
    expected_from = None
    compile_state = None
    compile_targets = None
    test_filter = None
    for flag in ("--unmeasured", "--expected-from", "--compile", "--compile-targets", "--filter"):
        if flag in args:
            i = args.index(flag)
            if i + 1 >= len(args):
                print("%s needs a path" % flag, file=sys.stderr)
                return 2
            if flag == "--unmeasured":
                unmeasured = args[i + 1]
            elif flag == "--compile":
                compile_state = args[i + 1].strip().lower()
            elif flag == "--compile-targets":
                # 2026-12-12 (قرار main): «COMPILE=OK» بلا targets ادّعاء — بوابة الكومبايل كانت
                # بتكومبايل main بس والتستات وقعت بعدها (STARTED=0 NEVER_STARTED=1461).
                compile_targets = args[i + 1].strip()
            elif flag == "--filter":
                test_filter = args[i + 1]
            else:
                expected_from = args[i + 1]
            del args[i:i + 2]
    if "--selftest" in args:
        return selftest()
    dirs = args or ["."]

    total = passed = failed = skipped = 0
    failures = []
    xml_files = 0
    for d in dirs:
        for f in sorted(glob.glob(os.path.join(d, "**", "TEST-*.xml"), recursive=True)):
            xml_files += 1
            try:
                root = ET.parse(f).getroot()
            except Exception:
                continue
            for tc in root.iter("testcase"):
                total += 1
                bad = None
                for tag in ("failure", "error"):
                    n = tc.find(tag)
                    if n is not None:
                        bad = n
                        break
                if bad is not None:
                    failed += 1
                    msg = (bad.get("message") or bad.get("type") or "no message").strip().replace("\n", " ")
                    failures.append("%s.%s: %s" % (tc.get("classname"), tc.get("name"), msg[:220]))
                elif tc.find("skipped") is not None:
                    skipped += 1
                else:
                    passed += 1

    unmeasured_names = []
    if unmeasured and os.path.isfile(unmeasured):
        unmeasured_names = [l.split("\t")[0] for l in open(unmeasured, encoding="utf-8").read().splitlines() if l.strip()]

    # 2026-12-14 (أمر main، رن 49233834910): المقام كان دايما ٢٣٢٥ حتى على رن مفلتر، فـ«ما بدأش»
    # بقى ٢٢٧٥ على رن شغّل ٥٠ تست — والتستات اللي **بره الفلتر** ما كانتش حمرا، كانت محسوبة كأنها
    # ناقصة. المقام بقى عدد اللي طابق الأنماط، واللي بره الفلتر بيتطبع NOT_IN_FILTER ومش داخل في الحكم.
    patterns = [p.strip() for p in (test_filter or "").split(",") if p.strip()]
    expected_all = matched_expected = not_in_filter = None
    if expected_from:
        expected_all, matched_expected = count_expected(expected_from, patterns)
        if patterns:
            not_in_filter = max(0, expected_all - matched_expected)
    expected = matched_expected if patterns else expected_all
    never_started = None
    if expected is not None:
        never_started = max(0, expected - total)

    lines = []
    # 2026-12-12: الكومبايل هو الرقم الأول. البوابات كلها Python، فبوابات خضرا ≠ كود بيترجم —
    # والشجرة قعدت ساعة مش بتترجم وكل التقارير كانت بتقول أرقام تستات. COMPILE=FAIL يعني مفيش قياس.
    if compile_state:
        lines.append("COMPILE=%s%s" % (compile_state.upper(),
                                      (" targets=" + compile_targets) if compile_targets else
                                      " targets=MISSING (--compile-targets not passed)"))
    lines.append("STARTED=%d PASSED=%d FAILED=%d NEVER_STARTED=%s"
                 % (total, passed, failed, "?" if never_started is None else never_started))
    detail = "TESTS total=%d pass=%d fail=%d skip=%d unmeasured=%d xml_files=%d" % (
        total, passed, failed, skipped, len(unmeasured_names), xml_files)
    if expected is not None:
        detail += " expected_from_source=%d" % expected
    if patterns:
        lines.append("FILTER=%s MATCHED_EXPECTED=%d NOT_IN_FILTER=%d"
                     % (",".join(patterns), matched_expected, not_in_filter))
    lines.append(detail)
    if unmeasured_names:
        lines.append("UNMEASURED (input legitimately absent, not counted as pass): " + ", ".join(unmeasured_names))
    if failures:
        lines.append("first failures:")
        for i, f in enumerate(failures[:10], 1):
            lines.append("  %d. %s" % (i, f))

    bad_reason = None
    if compile_state == "fail":
        bad_reason = "COMPILE FAILED: there is no measurement to read - fix the compile first"
        lines.append("::error::" + bad_reason)
    elif xml_files == 0:
        bad_reason = "NO XML: the test step produced no results (did not run, or was killed by its timeout)"
        lines.append("::error::" + bad_reason)
    elif patterns and not matched_expected:
        bad_reason = ("the filter %s matched zero tests in the source: a filter that matches "
                      "nothing is a failure, not a green run" % ",".join(patterns))
        lines.append("::error::" + bad_reason)
    elif never_started:
        bad_reason = "%d test(s) never started: they are counted as red, not as absent" % never_started
        lines.append("::error::" + bad_reason)

    text = "\n".join(lines)
    print(text)
    # 2026-12-14 (أمر main): سطر حكم ثابت يتقرا من اللوج من غير ما حد يفتح الكود.
    print("CI_SUMMARY rc=%d reason=%s" % (1 if bad_reason else 0, bad_reason or "-"))
    summary = os.environ.get("GITHUB_STEP_SUMMARY")
    if summary:
        with open(summary, "a", encoding="utf-8") as f:
            f.write("```\n" + text + "\n```\n")
    return 1 if bad_reason else 0


def selftest():
    """كاناري لفلتر الاستبعاد: NOT_IN_FILTER لازم يستثني من المقام، ومش من الحكم.

    2026-12-14 (أمر main): «كل فلتر استبعاد لازم يكون معاه كاناري يثبت إنه بيمسك المدخل السيئ».
    الاستبعاد الوحيد هنا هو NOT_IN_FILTER (تستات بره الفلتر). الحالات تحت بتثبت إن:
      · فشل **جوه** الفلتر بيحمرّ،  · الفشل **بره** الفلتر بيحمرّ برضه (الاستبعاد للمقام بس)،
      · «ما بدأش» جوه الفلتر بيحمرّ، · فلتر مطابق صفر بيفشل، · وبلا فلتر السلوك القديم.
    """
    import shutil
    import subprocess
    import tempfile
    root = tempfile.mkdtemp(prefix="ciselftest-")
    try:
        src = os.path.join(root, "src")
        os.makedirs(src)
        open(os.path.join(src, "AlphaTest.kt"), "w", encoding="utf-8").write(
            "class AlphaTest {\n    @Test fun a1() {}\n    @Test fun a2() {}\n}\n")
        open(os.path.join(src, "BetaTest.kt"), "w", encoding="utf-8").write(
            "class BetaTest {\n    @Test fun b1() {}\n}\n")

        def xmldir(name, cases):
            d = os.path.join(root, name)
            os.makedirs(d, exist_ok=True)
            body = "".join(
                '<testcase classname="com.x.%s" name="%s">%s</testcase>'
                % (c[0], c[1], '<failure message="boom"/>' if c[2] else "") for c in cases)
            open(os.path.join(d, "TEST-com.x.xml"), "w", encoding="utf-8").write(
                '<testsuite name="com.x">%s</testsuite>' % body)
            return d

        ok_in_fail = xmldir("in_fail", [("AlphaTest", "a1", False), ("AlphaTest", "a2", True)])
        short = xmldir("short", [("AlphaTest", "a1", False)])
        green = xmldir("green", [("AlphaTest", "a1", False), ("AlphaTest", "a2", False)])
        out_fail = xmldir("out_fail", [("AlphaTest", "a1", False), ("AlphaTest", "a2", False),
                                       ("BetaTest", "b1", True)])

        # العقد: rc بيتكلم عن **القياس** (مفيش XML · ما بدأش · فلتر مطابق صفر). فشل تست بيطلع
        # رقم في FAILED وrc بيفضل ٠ — الحكم على فشل التست من gradle. فالحالات اللي فيها فشل
        # بتتحقق من الرقم المطبوع، والحالات اللي فيها نقص في القياس بتتحقق من الـrc.
        cases = [
            ("فشل جوه الفلتر", "AlphaTest", ok_in_fail, 0, "FAILED=1"),
            ("فشل بره الفلتر", "AlphaTest", out_fail, 0, "FAILED=1"),
            ("ما بدأش جوه الفلتر", "AlphaTest", short, 1, "NEVER_STARTED=1"),
            ("كله أخضر جوه الفلتر", "AlphaTest", green, 0, "NOT_IN_FILTER=1"),
            ("فلتر مطابق صفر", "NoSuchTestXyz", green, 1, "MATCHED_EXPECTED=0"),
            ("بلا فلتر (السلوك القديم)", None, short, 1, "expected_from_source=3"),
        ]
        good = bad = 0
        for label, filt, d, want, must in cases:
            argv = [sys.executable, os.path.abspath(__file__), d, "--expected-from", src]
            if filt:
                argv += ["--filter", filt]
            env = {k: v for k, v in os.environ.items() if k != "GITHUB_STEP_SUMMARY"}
            r = subprocess.run(argv, capture_output=True, text=True, env=env)
            got = 1 if r.returncode else 0
            if got == want and must in r.stdout:
                good += 1
                print("ok   %-28s rc=%d · %s" % (label, got, must))
            else:
                bad += 1
                print("FAIL %-28s rc=%d want=%d · %s %s\n%s"
                      % (label, got, want, must, "موجود" if must in r.stdout else "مش موجود",
                         r.stdout[-400:]))
        print("CI_SUMMARY_SELFTEST ok=%d bad=%d" % (good, bad))
        return 1 if bad else 0
    finally:
        shutil.rmtree(root, ignore_errors=True)


if __name__ == "__main__":
    sys.exit(main())
