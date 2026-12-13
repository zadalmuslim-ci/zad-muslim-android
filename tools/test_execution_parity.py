#!/usr/bin/env python3
# -*- coding: utf-8 -*-
"""بوابة التنفيذ: كل ملف تست في الشجرة لازم يكون له نتيجة XML — وإلا البناء أحمر.

**ليه:** 2026-12-13 مقيس على رن `49082256840`: `:app:testDebugUnitTest` عدّى الـtimeout (٤٥ دقيقة)
واتقتل، فما كتبش ولا ملف XML — والـjob طلع «ناجح» لأن الخطوة كانت بتاخد `rc` ومش بتستخدمه.
النتيجة: **٤٢٤ كلاس من ٤٦٩** ما كانش لهم أي دليل تنفيذ، وأي «عدد تستات» كان مبني على ٤٥ كلاس.

الاستخدام:
  python3 tools/test_execution_parity.py --tree . --results .            # كل الموديولات
  python3 tools/test_execution_parity.py --tree . --results . --module app
  python3 tools/test_execution_parity.py --tree . --results . --list-missing

الخرج: سطر أرقام + أسماء الغايبين، وexit 1 لو فيه فرق.
"""
import argparse
import glob
import os
import sys
import xml.etree.ElementTree as ET


def test_files(tree, module):
    base = os.path.join(tree, module, "src", "test")
    out = []
    for r, _d, fs in os.walk(base):
        for f in fs:
            if f.endswith(".kt") or f.endswith(".java"):
                p = os.path.join(r, f)
                try:
                    t = open(p, encoding="utf-8", errors="replace").read()
                except Exception:
                    continue
                if "@Test" in t or "org.junit" in t:
                    out.append(os.path.relpath(p, tree))
    return sorted(out)


def executed_classes(results_root, module):
    """أسماء الكلاسات اللي ليها XML تحت <results>/<module>/build/test-results."""
    d = os.path.join(results_root, module, "build", "test-results")
    names = set()
    for x in glob.glob(os.path.join(d, "**", "TEST-*.xml"), recursive=True):
        try:
            root = ET.parse(x).getroot()
        except Exception:
            continue
        suites = [root] if root.tag == "testsuite" else root.findall("testsuite")
        for s in suites:
            n = s.get("name")
            if n:
                names.add(n)
    return names


def module_of(path):
    return path.split(os.sep)[0]


def main(argv=None):
    ap = argparse.ArgumentParser()
    ap.add_argument("--tree", default=".")
    ap.add_argument("--results", default=".", help="جذر نتائج الاختبار (فيه <module>/build/test-results)")
    ap.add_argument("--module", action="append", default=None)
    ap.add_argument("--list-missing", action="store_true")
    ap.add_argument("--allow", default=None, help="TSV: file<TAB>reason — استثناءات مكتوبة")
    ap.add_argument("--classes-file", default=None,
                    help="قايمة كلاسات الـshard (سطر لكل كلاس) — البوابة تتحقق من دول بس")
    a = ap.parse_args(argv)

    mods = a.module or sorted({module_of(p) for p in
                               (os.path.relpath(os.path.join(r, f), a.tree)
                                for m in os.listdir(a.tree)
                                if os.path.isdir(os.path.join(a.tree, m, "src", "test"))
                                for r, _d, fs in os.walk(os.path.join(a.tree, m, "src", "test"))
                                for f in fs if f.endswith((".kt", ".java")))})
    allowed = {}
    if a.allow and os.path.isfile(a.allow):
        for line in open(a.allow, encoding="utf-8"):
            if line.startswith("#") or not line.strip():
                continue
            parts = line.rstrip("\n").split("\t")
            if len(parts) >= 2:
                allowed[parts[0]] = parts[1]

    only = None
    if a.classes_file and os.path.isfile(a.classes_file):
        only = {x.strip() for x in open(a.classes_file, encoding="utf-8") if x.strip()}
        if not only:
            only = None

    total_files = total_exec = 0
    missing_all = []
    for m in mods:
        files = [f for f in test_files(a.tree, m) if f not in allowed]
        if only is not None and m == "app":
            files = [f for f in files if os.path.splitext(os.path.basename(f))[0] in only]
        ex = executed_classes(a.results, m)
        total_files += len(files)
        total_exec += len(ex)
        # ملف تست بلا كلاس منفَّذ: نطابق باسم الملف (بدون الامتداد) مع اسم كلاس ظاهر
        miss = []
        for f in files:
            stem = os.path.splitext(os.path.basename(f))[0]
            if not any(c.split(".")[-1].startswith(stem) or stem.startswith(c.split(".")[-1]) for c in ex):
                miss.append(f)
        missing_all.extend(miss)
        print("MODULE %-8s files=%3d executed_classes=%3d missing=%3d" % (m, len(files), len(ex), len(miss)))

    print("TOTAL files=%d executed_classes=%d missing=%d allowed=%d"
          % (total_files, total_exec, len(missing_all), len(allowed)))
    if missing_all and a.list_missing:
        for f in missing_all[:80]:
            print("MISSING " + f)
        if len(missing_all) > 80:
            print("MISSING … +%d" % (len(missing_all) - 80))
    if missing_all:
        print("EXECUTION_PARITY=FAIL — %d ملف تست بلا نتيجة. أي رقم تستات مبني على نتائج ناقصة = رقم كاذب."
              % len(missing_all))
        return 1
    print("EXECUTION_PARITY=PASS")
    return 0


if __name__ == "__main__":
    sys.exit(main())
