# -*- coding: utf-8 -*-
"""سجل القياس الثقيل: الـbaseline اللي الليلي بيولّده والبوابة بتقارن بيه.

2026-12-13 (طلب main، جذري): «القياس الثقيل ميتشغّلش في CI خالص … الـCI يشغّل النتيجة مش الحساب».
`FuzzTest` بياخد ١٠٠٠٠ دورة × جولتين. على دفع الفرع بقى ٥٠٠ (ثواني)، والليلي بياخد الـ١٠٠٠٠ الكاملة.
الملف ده هو اللي بيخلّي الفرق مقيس مش مخفي: بيقول آخر مرة اشتغلت فيها الدورات الكاملة،
وبصمة `FuzzTest.kt` وقتها. البوابة بتفشل لو البصمة قديمة (الكود اتغيّر والسجل لأ) أو لو فيه فشل.

الاستخدام:
  python3 tools/fuzz_baseline.py --record <fuzz.log>   # يكتب tools/fuzz_baseline.tsv من لوج فيه سطر FUZZ
  python3 tools/fuzz_baseline.py --check               # 0 = محدَّث وصفر فشل · 1 = بايظ · 3 = مفيش سجل
"""
import argparse
import datetime
import hashlib
import os
import re
import sys

BASE = "tools/fuzz_baseline.tsv"
SRC = "app/src/test/java/com/zadmuslim/app2/FuzzTest.kt"
COLS = ["round", "seed", "cycles", "ok", "failures", "src_sha256", "recorded_at"]

LINE = re.compile(
    r"FUZZ (?P<round>[AB]) cycles=(?P<cycles>\d+) ok=(?P<ok>\d+) .*?FAILURES=(?P<failures>\d+)"
)


def _sha(path):
    h = hashlib.sha256()
    with open(path, "rb") as f:
        for chunk in iter(lambda: f.read(65536), b""):
            h.update(chunk)
    return h.hexdigest()


def record(root, log_path):
    src = os.path.join(root, SRC)
    if not os.path.isfile(src):
        print("NO_DATA source missing: %s" % SRC)
        return 3
    rows = []
    with open(log_path, encoding="utf-8", errors="replace") as f:
        for line in f:
            m = LINE.search(line)
            if m:
                rows.append(m.groupdict())
    if not rows:
        print("NO_DATA no 'FUZZ <round> cycles=… FAILURES=…' line in %s" % log_path)
        return 3
    # آخر سطر لكل جولة هو الحكم — التقدم اللي في النص مش نتيجة.
    last = {}
    for r in rows:
        last[r["round"]] = r
    sha = _sha(src)
    now = datetime.datetime.now(datetime.timezone.utc).strftime("%Y-%m-%dT%H:%M:%SZ")
    out = os.path.join(root, BASE)
    with open(out, "w", encoding="utf-8") as f:
        f.write("\t".join(COLS) + "\n")
        for rnd in sorted(last):
            r = last[rnd]
            f.write("\t".join([rnd, "-", r["cycles"], r["ok"], r["failures"], sha, now]) + "\n")
    print("RECORDED %s rows=%d src_sha256=%s" % (BASE, len(last), sha[:16]))
    return 0


def check(root):
    path = os.path.join(root, BASE)
    src = os.path.join(root, SRC)
    if not os.path.isfile(path):
        return None, "غير مقيس: %s مش موجود — الليلي لسه ما ولّدش الـbaseline" % BASE
    if not os.path.isfile(src):
        return False, "NO_DATA: %s مش موجود — البصمة مش مقروءة" % SRC
    cur = _sha(src)
    rows = []
    with open(path, encoding="utf-8") as f:
        head = f.readline().rstrip("\n").split("\t")
        for line in f:
            if not line.strip():
                continue
            rows.append(dict(zip(head, line.rstrip("\n").split("\t"))))
    if not rows:
        return False, "NO_DATA: %s فيه هيدر وبلا صفوف" % BASE
    stale = [r["round"] for r in rows if r.get("src_sha256") != cur]
    if stale:
        return False, ("بصمة قديمة: %s اتغيّر بعد آخر تشغيل كامل (جولات: %s) — أعِد التوليد "
                       "بـ python3 tools/fuzz_baseline.py --record <fuzz.log>"
                       % (SRC, " · ".join(stale)))
    bad = [(r["round"], r["failures"]) for r in rows if str(r.get("failures", "")).strip() not in ("0", "")]
    if bad:
        return False, "القياس الثقيل فيه فشل: " + " · ".join("%s=%s" % (a, b) for a, b in bad)
    cyc = " · ".join("%s=%s" % (r["round"], r["cycles"]) for r in rows)
    return True, "الـbaseline محدَّث (sha %s) وصفر فشل · دورات: %s" % (cur[:16], cyc)


def main():
    ap = argparse.ArgumentParser()
    ap.add_argument("--root", default=".")
    ap.add_argument("--record", default=None)
    ap.add_argument("--check", action="store_true")
    a = ap.parse_args()
    if a.record:
        return record(a.root, a.record)
    if a.check:
        ok, why = check(a.root)
        print(("PASS " if ok else ("NO_DATA " if ok is None else "FAIL ")) + why)
        return 0 if ok else (3 if ok is None else 1)
    ap.print_help()
    return 2


if __name__ == "__main__":
    sys.exit(main())
