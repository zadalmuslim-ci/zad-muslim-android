#!/usr/bin/env python3
# -*- coding: utf-8 -*-
"""G710 — خطوة التحقق من بصمة فهرس البحث موجودة، وبعد البناء، وقبل assemble، ومش معطّلة.

2026-12-14 (أمر main): البوابة **بتقيس وجود الخطوة وترتيبها**، مش البصمة نفسها.
البصمة على شجرة قبل البناء مستحيلة (الفهرس مولَّد)، وبوابة تقول UNMEASURED كل رن مش بوابة.
اللي بيتقاس: في `.github/workflows/apk-only.yml` — خطوة بتقارن بصمة `oi_search.idx` بالمخرَج،
**بعد** خطوة بناء الفهرس و**قبل** `assemble`، و**مش معطّلة** (`if: false` أو `continue-on-error`).
"""
import os
import re
import sys

NAME = "خطوة بصمة فهرس البحث: موجودة · بعد البناء · قبل assemble · مش معطّلة"
WF = os.path.join(".github", "workflows", "apk-only.yml")


def _steps(text):
    """(اسم الخطوة، رقم السطر، نص جسمها) لكل خطوة في الملف."""
    out = []
    lines = text.split("\n")
    cur = None
    for i, ln in enumerate(lines, 1):
        m = re.match(r"\s*-\s+name:\s*(.+?)\s*$", ln)
        if m:
            if cur:
                out.append(cur)
            cur = [m.group(1).strip('"\''), i, ""]
            continue
        if cur is not None:
            cur[2] += ln + "\n"
    if cur:
        out.append(cur)
    return out


def check(root="."):
    p = os.path.join(root, WF)
    if not os.path.isfile(p):
        return None, "MISSING %s — مش مقيسة" % WF
    text = open(p, encoding="utf-8", errors="replace").read()
    steps = _steps(text)
    if not steps:
        return None, "MISSING — صفر خطوة مقروءة في %s" % WF
    build = [s for s in steps if "search_index_build.py" in s[2] and "--check" not in s[2]]
    verify = [s for s in steps if "oi_search.idx" in s[2] and ("--check" in s[2] or "sha256" in s[2] or "PIN" in s[2])]
    asm = [s for s in steps if "assembleDebug" in s[2] or "assembleDebug" in s[0]]
    bad = []
    if not build:
        bad.append("مفيش خطوة بتبني الفهرس (search_index_build.py)")
    if not verify:
        bad.append("مفيش خطوة بتقارن بصمة oi_search.idx بالمخرَج")
    if not asm:
        bad.append("مفيش خطوة assembleDebug — الترتيب مش مقيس")
    if not bad:
        b, v, a = build[0][1], verify[0][1], asm[0][1]
        if not (b < v < a):
            bad.append("الترتيب غلط: بناء=%d · تحقق=%d · assemble=%d" % (b, v, a))
        body = verify[0][2]
        if re.search(r"^\s*if:\s*false\s*$", body, re.M) or "continue-on-error: true" in body:
            bad.append("الخطوة معطّلة (if: false أو continue-on-error) — وجودها بلا أثر")
    head = "STEPS=%d · بناء=%d · تحقق=%d · assemble=%d" % (
        len(steps), build[0][1] if build else 0, verify[0][1] if verify else 0, asm[0][1] if asm else 0)
    if bad:
        return False, head + " — " + " · ".join(bad)
    return True, head + " — الخطوة موجودة، بعد البناء، قبل assemble، ومش معطّلة"


def main(argv=None):
    root = (argv or sys.argv[1:] or ["."])[0]
    ok, msg = check(root)
    print(("PASS " if ok is True else ("FAIL " if ok is False else "N/A ")) + msg)
    return 0 if ok is True else (1 if ok is False else 2)


if __name__ == "__main__":
    sys.exit(main())
