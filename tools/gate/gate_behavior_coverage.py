#!/usr/bin/env python3
# -*- coding: utf-8 -*-
"""G224 — C-08: الشاشات الستة ليهم تست سلوك حقيقي، والسقف مش بيرتفع.

العيب (tools/DEFECTS.tsv · C-08): ست شاشات كانت **مسجّلة وبتفتح ومفيش تست سلوك واحد** بيضغط
ويتأكد النتيجة — `answer` · `situation` · `tafsirCompare` · `whereAmI` · `unifiedSearch` · `talqeen`.
«الشاشة بتفتح» مش «الشاشة شغالة»: الفتح مش بيثبت إن الضغطة بتعمل حاجة.

الإصلاح اللي اتكتب: `BehaviorCoverageTest` فيها خريطة `behaviour` (شاشة → اسم تست سلوك)، و
`BASE_UNCOVERED = setOf()` و`BASELINE_MAX = 0` — يعني سقف الشاشات غير المغطّاة صفر، ومينفعش يطلع.
و`tools/INTEGRATION_MAP.tsv` بيسمّي التست لكل صف.

**العيب التاني اللي البوابة دي بتمنعه:** السقف يتكتب `0` واللي تحته يفضل فيه شاشات بلا تست، أو
اسم تست يتغيّر/يتشال من غير ما حد ياخد باله — والتست نفسه بيعدّي لأنه بيقيس خريطة مكتوبة بالإيد.

الأربع قواعد (كل واحدة FAIL بالاسم):
  R1  `BehaviorCoverageTest.kt` موجود، و`BASELINE_MAX = 0`.
  R2  `BASE_UNCOVERED` فاضية فعلًا (`= setOf()`)، مش مجموعة فيها أسماء.
  R3  الستة المعلنة في C-08 كلهم مفاتيح في خريطة `behaviour`، وكل اسم تست مربوط بيهم **موجود**
      كدالة في `app/src/test` (`fun <name>(`) — اسم في خريطة مش دليل على تست.
  R4  `tools/INTEGRATION_MAP.tsv` فيه صف لكل واحد منهم بعمود `test` مليان.

الاستخدام:
  python3 tools/gate/gate_behavior_coverage.py --tree .
  python3 tools/gate/gate_behavior_coverage.py --tree . --selftest
"""
import argparse
import pathlib
import re
import shutil
import sys
import tempfile

TEST_DIR = "app/src/test"
COVERAGE = "app/src/test/java/com/zadmuslim/app2/BehaviorCoverageTest.kt"
MAP = "tools/INTEGRATION_MAP.tsv"
SYNTHETIC_MARK = "tools/SYNTHETIC_TREE.txt"

# الشاشات الستة المعلنة في C-08 — القايمة دي عقد، والتست بيصدّقها من الشجرة.
REQUIRED = ("answer", "situation", "tafsirCompare", "whereAmI", "unifiedSearch", "talqeen")
ENTRY = re.compile(r'"([A-Za-z0-9_]+)"\s+to\s+"([A-Za-z0-9_]+)"')


def read(p):
    return p.read_text(encoding="utf-8", errors="replace")


def code_only(text):
    """كود بلا تعليقات — اسم تست جوه تعليق مش تست."""
    t = re.sub(r"/\*.*?\*/", lambda m: "\n" * m.group(0).count("\n"), text, flags=re.S)
    return "\n".join(re.sub(r"//.*$", "", l) for l in t.splitlines())


def check(tree):
    bad = []
    cov = tree / COVERAGE
    if not cov.is_file():
        return None, ["BehaviorCoverageTest.kt مش موجود — التغطية مش مقيسة من الشجرة"]

    code = code_only(read(cov))
    # R1
    m = re.search(r"BASELINE_MAX\s*=\s*(\d+)", code)
    if not m:
        bad.append("R1 BASELINE_MAX مش معلن")
    elif int(m.group(1)) != 0:
        bad.append("R1 BASELINE_MAX = " + m.group(1) + " — السقف لازم يفضل صفر (ينزل مش يطلع)")

    # R2
    m2 = re.search(r"BASE_UNCOVERED\s*:\s*Set<String>\s*=\s*setOf\(([^)]*)\)", code) \
        or re.search(r"BASE_UNCOVERED\s*=\s*setOf\(([^)]*)\)", code)
    if not m2:
        bad.append("R2 BASE_UNCOVERED مش معلنة كـsetOf(...)")
    elif m2.group(1).strip():
        bad.append("R2 BASE_UNCOVERED فيها أسماء: " + m2.group(1).strip()[:80] + " — شاشة بلا تست سلوك")

    # R3: خريطة behaviour + وجود التست نفسه
    pairs = dict(ENTRY.findall(code))
    tests_src = ""
    td = tree / TEST_DIR
    if td.is_dir():
        tests_src = "\n".join(code_only(read(f)) for f in sorted(td.rglob("*.kt")) if f.suffix == ".kt")
    for sid in REQUIRED:
        tname = pairs.get(sid)
        if not tname:
            bad.append("R3 «" + sid + "» مش في خريطة behaviour — شاشة بلا تست سلوك مسمّى")
        elif not re.search(r"fun\s+" + re.escape(tname) + r"\s*\(", tests_src):
            bad.append("R3 «" + sid + "» مربوط بـ" + tname + " والتست ده مش موجود في app/src/test")

    # R4: خريطة التكامل
    mp = tree / MAP
    if not mp.is_file():
        bad.append("R4 " + MAP + " مش موجود")
    else:
        rows = {}
        for line in read(mp).splitlines():
            f = line.split("\t")
            if len(f) >= 8:
                rows[f[0]] = f
        for sid in REQUIRED:
            r = rows.get(sid)
            if not r:
                bad.append("R4 «" + sid + "» مش في INTEGRATION_MAP.tsv")
            elif not r[7].strip() or r[7].strip() == "-":
                bad.append("R4 «" + sid + "» في الخريطة بعمود test فاضي")
    return True, bad


def verdict(tree):
    ok, bad = check(tree)
    if ok is None:
        if (tree / SYNTHETIC_MARK).is_file():
            return None, bad
        return False, bad
    return (not bad), bad


def selftest():
    """تلات حالات سالبة: سقف اتفتح · شاشة اتشالت من الخريطة · اسم تست مش موجود."""
    tmp = pathlib.Path(tempfile.mkdtemp())
    try:
        d = tmp / "app/src/test/java/com/zadmuslim/app2"
        d.mkdir(parents=True)
        (tmp / "tools").mkdir(parents=True)
        entries = "\n".join('        "%s" to "%sBehaviourTest",' % (s, s) for s in REQUIRED)
        good = ("package com.zadmuslim.app2\nclass BehaviorCoverageTest {\n"
                "    private val behaviour = mapOf(\n" + entries + "\n    )\n"
                "    companion object {\n"
                "        const val BASELINE_MAX = 0\n"
                "        val BASE_UNCOVERED: Set<String> = setOf()\n"
                "    }\n}\n")
        (d / "BehaviorCoverageTest.kt").write_text(good, encoding="utf-8")
        (d / "UiTest.kt").write_text(
            "package com.zadmuslim.app2\nclass UiTest {\n"
            + "\n".join("    @Test fun %sBehaviourTest() { }" % s for s in REQUIRED) + "\n}\n",
            encoding="utf-8")
        header = "screen\tkind\ttitle\tdraws\treads\tsources_reached\tmodules\ttest\ttest_present\tsnap_entry\tstatus\tremoved_reason\tremoved_ref\n"
        (tmp / MAP).write_text(header + "".join(
            "%s\thand\tت\tf\t-\t1\t2\t%sBehaviourTest\tyes\tno\twired\t-\t-\n" % (s, s) for s in REQUIRED),
            encoding="utf-8")
        ok_clean, bad_clean = verdict(tmp)
        clean_ok = ok_clean is True and not bad_clean

        # (١) السقف اتفتح والشاشات بقت غير مغطّاة
        (d / "BehaviorCoverageTest.kt").write_text(
            good.replace("= setOf()", '= setOf("unifiedSearch")'), encoding="utf-8")
        ok1, bad1 = verdict(tmp)
        caught_ceiling = (ok1 is False) and any("R2" in b for b in bad1)
        (d / "BehaviorCoverageTest.kt").write_text(good, encoding="utf-8")

        # (٢) شاشة اتشالت من خريطة behaviour
        (d / "BehaviorCoverageTest.kt").write_text(
            good.replace('        "talqeen" to "talqeenBehaviourTest",\n', ""), encoding="utf-8")
        ok2, bad2 = verdict(tmp)
        caught_map = (ok2 is False) and any("R3" in b for b in bad2)
        (d / "BehaviorCoverageTest.kt").write_text(good, encoding="utf-8")

        # (٣) اسم تست مربوط وشال من الشجرة
        (d / "UiTest.kt").write_text(
            "package com.zadmuslim.app2\nclass UiTest { fun other() { } }\n", encoding="utf-8")
        ok3, bad3 = verdict(tmp)
        caught_test = (ok3 is False) and any("R3" in b for b in bad3)

        ok = clean_ok and caught_ceiling and caught_map and caught_test
        print("selftest: clean=%s ceiling=%s map=%s test=%s"
              % (clean_ok, caught_ceiling, caught_map, caught_test))
        print("verdict=" + ("PASS" if ok else "FAIL"))
        return 0 if ok else 1
    finally:
        shutil.rmtree(tmp, ignore_errors=True)


def main():
    ap = argparse.ArgumentParser()
    ap.add_argument("--tree", default=".")
    ap.add_argument("--selftest", action="store_true")
    a = ap.parse_args()
    if a.selftest:
        return selftest()
    tree = pathlib.Path(a.tree).resolve()
    ok, bad = verdict(tree)
    for b in bad:
        print("FAIL " + b)
    if ok is None:
        print("measured=0 · الشجرة المصنوعة مالهاش BehaviorCoverageTest — مقيسة على الحقيقة")
        print("verdict=NOT_MEASURED")
        return 2
    print("required=%d · violations=%d" % (len(REQUIRED), len(bad)))
    print("verdict=" + ("PASS" if ok else "FAIL"))
    return 0 if ok else 1


if __name__ == "__main__":
    sys.exit(main())
