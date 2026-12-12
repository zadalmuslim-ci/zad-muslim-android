#!/usr/bin/env python3
# © زاد المسلم · 2026
"""حارس: ممنوع استثناء تستات في الـCI.

`app/build.gradle.kts` بيسمح بـ`-PexcludeTests='*FuzzTest'`. في رن محلي ده مفيد؛ في الـCI معناه رن أخضر
مش قايس اللي اتستثنى، ومفيش أثر في التقرير. الحارس بيفشل لو أي workflow بيمرّر الخاصية.

الاستخدام: python3 tools/ci_guard_exclude.py [.github/workflows]
"""
import glob
import os
import sys


def main() -> int:
    root = sys.argv[1] if len(sys.argv) > 1 else ".github/workflows"
    hits = []
    for f in sorted(glob.glob(os.path.join(root, "**", "*.yml"), recursive=True) +
                    glob.glob(os.path.join(root, "**", "*.yaml"), recursive=True)):
        try:
            for no, line in enumerate(open(f, encoding="utf-8", errors="replace"), 1):
                if "excludeTests" in line:
                    hits.append("%s:%d: %s" % (f, no, line.strip()[:160]))
        except OSError:
            continue
    if hits:
        print("FAIL: excludeTests is banned in CI - a run that excludes tests can go green without measuring them:")
        for h in hits:
            print("  " + h)
        return 1
    print("OK: no workflow passes excludeTests")
    return 0


if __name__ == "__main__":
    sys.exit(main())
