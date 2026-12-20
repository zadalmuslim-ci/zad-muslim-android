#!/usr/bin/env python3
# -*- coding: utf-8 -*-
"""آخر رقم مستخدم + قايمة المكرر — قبل ما تحجز رقم قاعدة أو بوابة.

العطل اللي ولّد الأمر (2026-12-12): تلات تصادمات ترقيم في ساعة واحدة —
WORK_ENV ٤٣/٤٤ محجوزين · بوابة `G168` محجوزة · وقسم WORK_ENV ٤٣ تاني. كل مرة الرقم كان
«مخمّن» من شجرة العمل، والشجرة المعتمدة كانت متقدّمة عليه.

    python3 tools/next_id.py --workenv     # آخر قسم في docs/WORK_ENV.md + المكرر
    python3 tools/next_id.py --gate        # آخر بوابة في tools/gates.py + المكرر
    python3 tools/next_id.py --workenv --gate

والرقم اللي بيتطبع هو **التالي** بعد الأعلى المستخدم، على الشجرة اللي الأمر بيشتغل عليها.
على الشجرة المعتمدة (`origin/ci/integrated*` الأحدث) بيتطبع رقم مختلف — وده بالظبط سبب وجود الأمر.
"""
import glob
import os
import re
import sys

ROOT = os.environ.get("ZAD_ROOT") or os.path.dirname(os.path.dirname(os.path.abspath(__file__)))

_AR = "٠١٢٣٤٥٦٧٨٩"


def num(s):
    """أرقام عربية-هندية أو لاتينية ⇒ int."""
    s = "".join(str(_AR.index(c)) if c in _AR else c for c in s)
    m = re.search(r"\d+", s)
    return int(m.group(0)) if m else None


def workenv():
    p = os.path.join(ROOT, "docs", "WORK_ENV.md")
    if not os.path.isfile(p):
        return None, [], "docs/WORK_ENV.md مش موجود"
    seen = []
    for line in open(p, encoding="utf-8", errors="replace"):
        m = re.match(r"^##\s+([٠-٩0-9]+)\s*[)\.]", line)
        if m:
            n = num(m.group(1))
            if n is not None:
                seen.append(n)
    dups = sorted({x for x in seen if seen.count(x) > 1})
    return (max(seen) if seen else 0), dups, "%d قسم" % len(seen)


def gate():
    p = os.path.join(ROOT, "tools", "gates.py")
    if not os.path.isfile(p):
        return None, [], "tools/gates.py مش موجود"
    text = open(p, encoding="utf-8", errors="replace").read()
    literal = re.findall(r'GATES\.append\(\("(G\d+)"', text)
    # العدّ الحقيقي من السجل نفسه: بوابات كتير بتتسجّل في لوبات، والنص الحرفي مش شايفها.
    try:
        sys.path.insert(0, os.path.join(ROOT, "tools"))
        import gates as _g  # noqa: E402
        ids = [c for c, _, _ in _g.GATES]
        note = "%d بوابة (السجل الحقيقي)" % len(ids)
        if len(ids) > len(literal):
            note += " · %d منهم متسجّلين في لوبات" % (len(ids) - len(literal))
    except Exception as e:
        ids = literal
        note = ("%d بوابة (نص حرفي بس) — **الاستيراد وقع (%s)، وبوابات اللوبات مش مقاسة هنا**؛ "
                "الفحص الحقيقي في gates.py وقت التشغيل" % (len(ids), e.__class__.__name__))
    nums = [int(x[1:]) for x in ids]
    dups = sorted({x for x in ids if ids.count(x) > 1})
    return (max(nums) if nums else 0), dups, note


def main(argv):
    want = [a for a in argv if a in ("--workenv", "--gate")]
    if not want:
        print(__doc__)
        return 2
    rc = 0
    for w in want:
        last, dups, count = workenv() if w == "--workenv" else gate()
        label = "WORK_ENV" if w == "--workenv" else "البوابات"
        if last is None:
            print("FAIL %s: %s" % (label, count))
            rc = 1
            continue
        print("%s: %s · آخر رقم مستخدم=%d · **التالي=%d** · مكرر=%s" % (
            label, count, last, last + 1, ("[" + ", ".join(map(str, dups)) + "]") if dups else "لا شيء"))
        if dups:
            rc = 1
    return rc


if __name__ == "__main__":
    sys.exit(main(sys.argv[1:]))
