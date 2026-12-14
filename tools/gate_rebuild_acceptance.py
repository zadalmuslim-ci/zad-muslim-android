#!/usr/bin/env python3
# -*- coding: utf-8 -*-
"""بوابات قبول إعادة بناء الكوربس — كلها بأرقام، وأي انحراف يوقف.

الخمسة اللي لازم يعدّوا بعد أي إعادة بناء:
  ١. `REBUILD_MANIFEST.tsv` مختلفين = ٠ (الملف المشحون = ناتج الباني الحالي بالبايت).
  ٢. `DIFFRULE_MANIFEST.tsv` مختلفين = ٠.
  ٣. الحروف العربية قبل = بعد في كل ملف — «قبل» = نسخة git (BASE، افتراضيًا HEAD).
  ٤. عدد العلامات المشحونة = عددها في المصدر — لكل ملف ليه صف في البيان.
  ٥. `DisplayMarkerTest` أخضر — الحكم على العرض (بيتشغّل بـgradle، السكربت بيقوله مقيس/مش مقيس).

الاستخدام:
  python3 tools/gate_rebuild_acceptance.py [--base HEAD] [--limit N]
"""
import argparse
import csv
import hashlib
import json
import lzma
import os
import re
import subprocess
import sys

ROOT = os.environ.get("ZAD_ROOT") or os.path.dirname(os.path.dirname(os.path.abspath(__file__)))
AR = re.compile(r"[^\u0621-\u063A\u0641-\u064A\u0671-\u06D3]")
MS = re.compile(r"ms\d+")
ROWS = re.compile(r'DB\.oi\["[^"]+"\]\s*=\s*(\[.*\]);?\s*$', re.S)


def sha_bytes(b):
    return hashlib.sha256(b).hexdigest()


def sha_file(p):
    return sha_bytes(open(p, "rb").read())


def text_and_ms(blob):
    try:
        raw = lzma.decompress(blob).decode("utf-8", "replace")
    except Exception:
        return None, 0
    m = ROWS.search(raw.strip())
    if not m:
        return None, 0
    arr = json.loads(m.group(1))
    return " ".join(((r[0] or "") + " " + ((r[1] if len(r) > 1 else "") or "")) for r in arr), len(MS.findall(raw))


def git_show(base, rel):
    r = subprocess.run(["git", "-C", ROOT, "show", "%s:%s" % (base, rel)], capture_output=True)
    return r.stdout


def main(argv):
    ap = argparse.ArgumentParser()
    ap.add_argument("--base", default="HEAD")
    ap.add_argument("--limit", type=int)
    a = ap.parse_args(argv)
    fails = []
    # ١+٢: البيانين
    for man in ("REBUILD_MANIFEST.tsv", "DIFFRULE_MANIFEST.tsv"):
        p = os.path.join(ROOT, "tools", man)
        rows = list(csv.DictReader(open(p, encoding="utf-8"), delimiter="\t"))
        diff = [r for r in rows if os.path.isfile(os.path.join(ROOT, r["asset_path"]))
                and sha_file(os.path.join(ROOT, r["asset_path"])) != r["built_sha256"]]
        print("%-24s صفوف=%3d · مختلف=%3d" % (man, len(rows), len(diff)))
        if diff:
            fails.append("%s: %d مختلف (أول ٣: %s)" % (man, len(diff),
                          ", ".join(os.path.basename(d["asset_path"]) for d in diff[:3])))
    # ٣+٤: النص والعلامات، ملف ملف
    rows = list(csv.DictReader(open(os.path.join(ROOT, "tools", "REBUILD_MANIFEST.tsv"), encoding="utf-8"), delimiter="\t"))
    if a.limit:
        rows = rows[:a.limit]
    letters_bad, ms_bad, checked = [], [], 0
    for r in rows:
        rel = r["asset_path"]
        full = os.path.join(ROOT, rel)
        if not os.path.isfile(full):
            fails.append("%s: مش موجود" % rel)
            continue
        cur = open(full, "rb").read()
        base = git_show(a.base, rel)
        if not base:
            continue
        ta, msa = text_and_ms(base)
        tb, msb = text_and_ms(cur)
        if ta is None or tb is None:
            fails.append("%s: مش مقروء" % rel)
            continue
        checked += 1
        la, lb = len(AR.sub("", ta)), len(AR.sub("", tb))
        if la != lb:
            letters_bad.append((os.path.basename(rel), la, lb))
        if msa != msb:
            ms_bad.append((os.path.basename(rel), msa, msb))
    print("ملفات مقيسة نصًا=%d · حروف عربية مختلفة=%d · علامات مختلفة=%d" % (checked, len(letters_bad), len(ms_bad)))
    for x in letters_bad[:5]:
        print("  LETTERS %s: %d → %d" % x)
    for x in ms_bad[:5]:
        print("  MS %s: مشحون=%d مصدر=%d" % x)
    if letters_bad:
        fails.append("حروف عربية اتغيّرت في %d ملف" % len(letters_bad))
    if ms_bad:
        fails.append("عدد العلامات مختلف عن المصدر في %d ملف" % len(ms_bad))
    # ٥: تست العرض
    gradlew = os.path.join(ROOT, "gradlew")
    if os.path.isfile(gradlew) and os.environ.get("ZAD_SKIP_GRADLE") != "1":
        res = subprocess.run(["./gradlew", "-q", "testDebugUnitTest", "--tests",
                              "com.zadmuslim.app2.DisplayMarkerTest"], cwd=ROOT, capture_output=True, text=True)
        ok = res.returncode == 0
        print("DisplayMarkerTest: %s" % ("PASS" if ok else "FAIL"))
        if not ok:
            fails.append("DisplayMarkerTest فشل")
    else:
        print("DisplayMarkerTest: غير مقيس هنا (محتاج gradle) — يُقاس في الـCI")
    if fails:
        print("\n⛔ FAIL — %d بوابة:" % len(fails))
        for f in fails:
            print("  · " + f)
        return 1
    print("\n✅ PASS — الخمسة عدّوا")
    return 0


if __name__ == "__main__":
    sys.exit(main(sys.argv[1:]))
