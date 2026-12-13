#!/usr/bin/env python3
# -*- coding: utf-8 -*-
"""One number for a unit-test run, with failures counted per METHOD, never per run.

2026-12-13: a class annotated `@Config(sdk = [33, 34])` runs every test twice and writes two
<testcase> entries with the same classname+name. Counting entries gives 776 where the honest
answer is 388. The rule from main: the count is deduplicated, the failure is not — a method that
fails on ANY sdk is failed.

Usage:  python3 tools/unit_report.py [dir-with-xml]
        default dir: app/build/test-results/testDebugUnitTest
"""
import glob, os, sys, xml.etree.ElementTree as ET
from collections import defaultdict

root = sys.argv[1] if len(sys.argv) > 1 else os.path.join("app", "build", "test-results", "testDebugUnitTest")
files = sorted(glob.glob(os.path.join(root, "**", "*.xml"), recursive=True))
if not files:
    print("NO_XML dir=%s" % root)
    raise SystemExit(2)

runs = 0
seen = defaultdict(list)          # (class, method) -> [ok? ...]
msg = {}
for f in files:
    try:
        r = ET.parse(f).getroot()
    except Exception as e:
        print("UNREADABLE %s (%s)" % (f, e))
        continue
    for tc in r.iter("testcase"):
        runs += 1
        cls = tc.get("classname", "?")
        name = tc.get("name", "?")
        bad = tc.findall("failure") + tc.findall("error")
        skipped = bool(tc.findall("skipped"))
        key = (cls, name)
        if bad:
            seen[key].append(False)
            if key not in msg:
                m = (bad[0].get("message") or bad[0].get("type") or "").strip()
                msg[key] = m.splitlines()[0][:160] if m else ""
        elif skipped:
            seen[key].append(None)
        else:
            seen[key].append(True)

methods = len(seen)
failed = sorted(k for k, v in seen.items() if any(x is False for x in v))
passed = sorted(k for k, v in seen.items() if all(x is True for x in v))
skipped = sorted(k for k, v in seen.items() if all(x is None for x in v))
sdk_only = [k for k in failed if any(x is True for x in seen[k])]

print("XML_FILES=%d" % len(files))
print("RUNS=%d" % runs)
print("METHODS=%d PASSED=%d FAILED=%d SKIPPED=%d" % (methods, len(passed), len(failed), len(skipped)))
print("FAILED_ONLY_ON_ONE_SDK=%d" % len(sdk_only))
for cls, name in failed:
    tag = " [SDK-ONLY]" if (cls, name) in sdk_only else ""
    print("FAIL %s.%s%s :: %s" % (cls, name, tag, msg.get((cls, name), "")))
