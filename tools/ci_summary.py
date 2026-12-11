#!/usr/bin/env python3
# © زاد المسلم · 2026
"""ملخص تشغيل تستات، من ملفات JUnit XML نفسها — مش من stdout.

الاستخدام:
    python3 tools/ci_summary.py app/build/test-results/testDebugUnitTest [--unmeasured app/build/test-out/unmeasured.txt]

بيطبع: العدد الكلي، الناجح، الفاشل (فشل + خطأ)، المتخطي، وعدد UNMEASURED، وأول ١٠ فاشلين بسطر واحد لكل واحد.
وبيكتب نفس الكلام في $GITHUB_STEP_SUMMARY لو موجود. ما بيرجعش بكود فشل: الحكم على النجاح/الفشل من gradle نفسه.
"""
import glob
import os
import sys
import xml.etree.ElementTree as ET


def main() -> int:
    args = sys.argv[1:]
    unmeasured = None
    if "--unmeasured" in args:
        i = args.index("--unmeasured")
        unmeasured = args[i + 1]
        del args[i:i + 2]
    dirs = args or ["."]

    total = passed = failed = skipped = 0
    failures = []
    for d in dirs:
        for f in sorted(glob.glob(os.path.join(d, "**", "TEST-*.xml"), recursive=True)):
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

    lines = []
    lines.append("TESTS total=%d pass=%d fail=%d skip=%d unmeasured=%d"
                 % (total, passed, failed, skipped, len(unmeasured_names)))
    if unmeasured_names:
        lines.append("UNMEASURED (input legitimately absent, not counted as pass): " + ", ".join(unmeasured_names))
    if failures:
        lines.append("first failures:")
        for i, f in enumerate(failures[:10], 1):
            lines.append("  %d. %s" % (i, f))
    text = "\n".join(lines)
    print(text)
    summary = os.environ.get("GITHUB_STEP_SUMMARY")
    if summary:
        with open(summary, "a", encoding="utf-8") as f:
            f.write("```\n" + text + "\n```\n")
    return 0


if __name__ == "__main__":
    sys.exit(main())
