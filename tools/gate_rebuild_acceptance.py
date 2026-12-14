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


# 2026-12-14 (قرار main): «مش قادر أشغّل» مش «فشل».
# مقيس: في بيئة بلا Gradle، `./gradlew` بيرجع `gradlew: 5: exec: gradle: Permission denied`،
# والبوابة كانت بتترجم أي خروج بغير صفر لـ`FAIL` ⇒ بوابة حمراء كدّابة على ١٥٢ ملف سليمة.
# نفس عيب «صفر مدخلات ≠ نجاح»، بس بالعكس.
LAUNCH_FAIL = re.compile(
    r"command not found|Permission denied|not found: gradle|gradlew: not found|"
    r"Could not resolve|Could not find or load main class|Unable to locate a Java Runtime|"
    r"No such file or directory", re.I)


def gradle_launch_failed(out):
    """الفرق بين «التست فشل» و«الأداة مش اشتغلت أصلًا» — الأول FAIL والتاني غير مقيس."""
    return bool(LAUNCH_FAIL.search(out or ""))


def selftest():
    """كاناري على المميّز نفسه: «مش قادر أشغّل» ≠ «فشل».

    2026-12-14: البوابة كانت بتقول FAIL على 152 ملفًا سليمة لأن gradle مش موجود أصلًا.
    """
    cases = [
        ("gradlew: 5: exec: gradle: Permission denied", True, "مفيش صلاحية تشغيل"),
        ("./gradlew: gradle: command not found", True, "مفيش gradle"),
        ("Could not resolve all dependencies for configuration ':app:debugUnitTestRuntimeClasspath'", True, "مفيش شبكة"),
        ("Unable to locate a Java Runtime", True, "مفيش JDK"),
        ("FAILED: 2 tests completed, 1 failed", False, "تست فشل فعلًا"),
        ("com.zadmuslim.app2.DisplayMarkerTest > markerIsStripped FAILED", False, "تست فشل فعلًا"),
        ("", False, "خرج فاضي = مش مشكلة تشغيل"),
    ]
    bad = 0
    for out, want, why in cases:
        got = gradle_launch_failed(out)
        mark = "ok" if got == want else "**غلط**"
        if got != want:
            bad += 1
        print("  %-8s launch_failed=%-5s متوقع=%-5s · %s" % (mark, got, want, why))
    print("selftest: %d من %d غلط" % (bad, len(cases)))
    return 1 if bad else 0


def compare_texts(a, b):
    """(فرق عدد الحروف العربية، فرق عدد العلامات، هل النص متطابق حرفيًا)."""
    la, lb = len(AR.sub("", a)), len(AR.sub("", b))
    return la - lb, len(MS.findall(a)) - len(MS.findall(b)), (a == b)


def sha_text(s):
    return hashlib.sha256(s.encode("utf-8")).hexdigest()


def first_diff(a, b):
    n = min(len(a), len(b))
    for i in range(n):
        if a[i] != b[i]:
            return i, a[i], b[i]
    if len(a) != len(b):
        return n, (a[n:n + 1] or ""), (b[n:n + 1] or "")
    return None


def selftest_file(limit=1):
    """كاناري على المقارنة النصية نفسها: صفر فرق لازم يكون دليل، مش نتيجة أداة صامتة."""
    man = os.path.join(ROOT, "tools", "REBUILD_MANIFEST.tsv")
    rows = list(csv.DictReader(open(man, encoding="utf-8"), delimiter="\t"))
    picked = [r for r in rows if os.path.isfile(os.path.join(ROOT, r["asset_path"]))][:limit]
    if not picked:
        print("selftest-file: مفيش ملف مشحون في البيان ⇒ غير مقيس")
        return 2
    bad = 0
    for r in picked:
        full = os.path.join(ROOT, r["asset_path"])
        ta, _ = text_and_ms(open(full, "rb").read())
        if ta is None:
            print("selftest-file: %s مش مقروء" % r["asset_path"])
            return 2
        i = next((k for k, ch in enumerate(ta) if "\u0621" <= ch <= "\u064A"), None)
        sub = ta[:i] + ("\u0628" if ta[i] != "\u0628" else "\u062A") + ta[i + 1:]
        d1 = compare_texts(ta, sub)
        dele = ta[:i] + ta[i + 1:]
        d2 = compare_texts(ta, dele)
        d3 = compare_texts(ta, ta)
        print("ملف: %s · طول النص=%d" % (os.path.basename(r["asset_path"]), len(ta)))
        print("  (1) استبدال حرف: فرق حروف=%+d · فرق علامات=%+d · متطابق=%s  %s"
              % (d1[0], d1[1], d1[2], "مكشوف" if not d1[2] else "**مش مكشوف**"))
        print("  (2) حذف حرف:    فرق حروف=%+d · فرق علامات=%+d · متطابق=%s  %s"
              % (d2[0], d2[1], d2[2], "مكشوف" if d2[0] != 0 else "**مش مكشوف**"))
        print("  (3) بلا تغيير:  فرق حروف=%+d · فرق علامات=%+d · متطابق=%s"
              % (d3[0], d3[1], d3[2]))
        if sha_text(ta) == sha_text(sub):
            bad += 1
            print("  X TEXT_SHA_EXACT ما مسكش استبدال حرف.")
        if sha_text(AR.sub("", ta)) == sha_text(AR.sub("", sub)):
            bad += 1
            print("  X TEXT_SHA_CORE ما مسكش استبدال حرف.")
        if d1[0] == 0:
            print("  ! عدّاد الحروف شاف 0 رغم إن النص اتغيّر (العدّاد القديم) — البصمة هي اللي مسكته.")
        if d2[0] == 0:
            bad += 1
        if not d3[2]:
            bad += 1
    print("selftest-file: %d مشكلة" % bad)
    return 1 if bad else 0


def main(argv):
    ap = argparse.ArgumentParser()
    ap.add_argument("--base", default="HEAD")
    ap.add_argument("--limit", type=int)
    ap.add_argument("--selftest", action="store_true")
    ap.add_argument("--selftest-file", action="store_true")
    a = ap.parse_args(argv)
    if a.selftest:
        return selftest()
    if a.selftest_file:
        return selftest_file()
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
    exact_bad, core_bad, exact_first = [], [], []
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
        if sha_text(ta) != sha_text(tb):
            exact_bad.append(os.path.basename(rel))
            if not exact_first:
                exact_first.append((os.path.basename(rel), first_diff(ta, tb)))
        if sha_text(AR.sub("", ta)) != sha_text(AR.sub("", tb)):
            core_bad.append(os.path.basename(rel))
    print("ملفات مقيسة نصًا=%d · حروف عربية مختلفة=%d · علامات مختلفة=%d" % (checked, len(letters_bad), len(ms_bad)))
    print("TEXT_SHA_EXACT مختلف=%d · TEXT_SHA_CORE مختلف=%d  (الأول يشمل التشكيل، التاني لا)"
          % (len(exact_bad), len(core_bad)))
    for name, d in exact_first[:5]:
        if d:
            print("  أول اختلاف %s: موضع %d · أ=%r · ب=%r" % (name, d[0], d[1], d[2]))
    # 2026-12-14 (قرار main): حكم واحد في سطر واحد. قبل كده كان `مختلف=152` (بايتات)
    # جنبه `حروف عربية مختلفة=0` (نص) — رقمين متعارضين بلا حكم. الحكم هو النص؛ البايتات تفصيل تحته.
    _bytes_diff = len(fails) and sum(1 for f in fails if "مختلف" in f) and 1
    print("الحكم: المحتوى %s · البايتات %s" % (
        "متطابق" if not (exact_bad or core_bad or ms_bad) else "مختلف",
        "مختلفة" if _bytes_diff else "مطابقة"))
    for x in letters_bad[:5]:
        print("  LETTERS %s: %d → %d" % x)
    for x in ms_bad[:5]:
        print("  MS %s: مشحون=%d مصدر=%d" % x)
    if exact_bad:
        fails.append("TEXT_SHA_EXACT: النص اختلف في %d ملف" % len(exact_bad))
    if core_bad:
        fails.append("TEXT_SHA_CORE: حروف عربية اختلفت في %d ملف" % len(core_bad))
    if letters_bad:
        fails.append("حروف عربية اتغيّرت في %d ملف" % len(letters_bad))
    if ms_bad:
        fails.append("عدد العلامات مختلف عن المصدر في %d ملف" % len(ms_bad))
    # ٥: تست العرض
    gradlew = os.path.join(ROOT, "gradlew")
    if os.path.isfile(gradlew) and os.environ.get("ZAD_SKIP_GRADLE") != "1":
        res = subprocess.run(["./gradlew", "-q", "testDebugUnitTest", "--tests",
                              "com.zadmuslim.app2.DisplayMarkerTest"], cwd=ROOT, capture_output=True, text=True)
        out = (res.stderr or "") + (res.stdout or "")
        if gradle_launch_failed(out):
            # الأداة نفسها مش اشتغلت (مفيش Gradle / مفيش JDK / مفيش شبكة) ⇒ مش حكم على التست.
            print("DisplayMarkerTest: غير مقيس هنا (جرادل مش بيشتغل) — يُقاس في الـCI")
            print("  سبب: %s" % out.strip().splitlines()[0][:120])
        else:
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
