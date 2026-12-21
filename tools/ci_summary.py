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
import glob
import os
import re
import sys
import xml.etree.ElementTree as ET

TEST_ANNOT = re.compile(r"^\s*@(Test|ParameterizedTest|TestFactory|RepeatedTest)\b")


def count_expected(src_dir):
    n = 0
    for f in glob.glob(os.path.join(src_dir, "**", "*.kt"), recursive=True):
        try:
            for line in open(f, encoding="utf-8", errors="replace"):
                if TEST_ANNOT.match(line):
                    n += 1
        except OSError:
            continue
    return n


def main() -> int:
    args = sys.argv[1:]
    unmeasured = None
    expected_from = None
    compile_state = None
    compile_targets = None
    for flag in ("--unmeasured", "--expected-from", "--compile", "--compile-targets"):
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
            else:
                expected_from = args[i + 1]
            del args[i:i + 2]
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

    expected = count_expected(expected_from) if expected_from else None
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
    lines.append(detail)
    if unmeasured_names:
        lines.append("UNMEASURED (input legitimately absent, not counted as pass): " + ", ".join(unmeasured_names))
    if failures:
        # 2026-12-21 (طلب main): الملخص كان بيطبع أول ١٠ فاشلين بس، فأي تصنيف بعد كده
        # كان بيقف على ١٠ ويحتاج أرتيفاكت مش متاح لكل وكيل. كل فاشل بيطلع بالاسم، ومعاه عدده.
        lines.append("ALL failures (%d):" % len(failures))
        for i, f in enumerate(failures, 1):
            lines.append("  %d. %s" % (i, f))

    bad_reason = None
    if compile_state == "fail":
        bad_reason = "COMPILE FAILED: there is no measurement to read - fix the compile first"
        lines.append("::error::" + bad_reason)
    elif xml_files == 0:
        bad_reason = "NO XML: the test step produced no results (did not run, or was killed by its timeout)"
        lines.append("::error::" + bad_reason)
    elif never_started:
        bad_reason = "%d test(s) never started: they are counted as red, not as absent" % never_started
        lines.append("::error::" + bad_reason)

    text = "\n".join(lines)
    print(text)
    summary = os.environ.get("GITHUB_STEP_SUMMARY")
    if summary:
        with open(summary, "a", encoding="utf-8") as f:
            f.write("```\n" + text + "\n```\n")
    return 1 if bad_reason else 0


if __name__ == "__main__":
    sys.exit(main())
