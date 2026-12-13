#!/usr/bin/env python3
# © زاد المسلم · 2026
"""G1000: صفر نداء مباشر لـ`performScrollToNode` في التستات — كل سكرول يمرّ على helper بسقف.

**ليه بوابة:** `performScrollToNode` بتاعة Compose بتحلّ الهدف في حلقة `while (true)` وبتخرج بس
لما محور الحاوية يبلّغ `isAtEnd` (Actions.kt، سطور ٢٦١–٢٧٠). على قائمة lazy ما بتوصلش للحالة دي،
اللف ما بيخلصش: كل لفة frame والـCPU ١٠٠٪ لحد ما رن الـCI يتقطع. النداء المباشر هو اللفة
المفتوحة، فالقاعدة: صفر نداء مباشر، والسكرول الوحيد المسموح جوّه
`app/src/testShared/java/com/zadmuslim/app2/UiWait.kt` (سقف `MAX_SCROLL_ATTEMPTS` + فشل واضح).

usage:
  python3 tools/gate/gate_scroll_cap.py <tree>
  python3 tools/gate/gate_scroll_cap.py --selftest     # شجرة مصنوعة: نظيفة + عطل مزروع
"""
import glob
import os
import re
import shutil
import sys
import tempfile

NAME = "صفر نداء مباشر لـperformScrollToNode بره الـhelper"
GATE_ID = "G1000"
AUTO_REGISTER = True   # 2026-12-13: تسجيل ذاتي
HELPER = "app/src/testShared/java/com/zadmuslim/app2/UiWait.kt"
DIRS = ("app/src/test", "app/src/androidTest", "core/src/test", "zpk/src/test",
        "content/src/test", "rig")
# نسخة الشجرة المصنوعة: نفس العقد (سقف صريح + AssertionError) بلا أي API بتاع Compose.
HELPER_STUB = (
    "package com.zadmuslim.app2\n\n"
    "const val MAX_SCROLL_ATTEMPTS = 10\n\n"
    "fun scrollCapFor(rows: Int): Int = rows + 8\n\n"
    "fun scrollToAndAssert(target: Any, maxAttempts: Int = MAX_SCROLL_ATTEMPTS): Unit {\n"
    "    var attempts = 0\n"
    "    while (attempts < maxAttempts) { attempts++ }\n"
    "    throw AssertionError(\"no target after $attempts\")\n"
    "}\n")
CANARY = {"G1000": ("__files__", [
    (HELPER, HELPER_STUB),
    ("app/src/test/java/pkg/PlantedScrollTest.kt",
     "package pkg\n\nclass PlantedScrollTest {\n"
     "    fun f(c: Any) { c.onNodeWithTag(\"a\").performScrollToNode(hasTestTag(\"b\")) }\n}\n"),
])}


def _code_only(t):
    t = re.sub(r'/\*.*?\*/', '', t, flags=re.S)
    return "\n".join(re.sub(r'//.*$', '', l) for l in t.splitlines())


def _no_strings(t):
    return re.sub(r'"(?:[^"\\]|\\.)*"', lambda m: '"' + ' ' * (len(m.group(0)) - 2) + '"', t)


def call_sites(root):
    """(مسار:سطر) لكل نداء مباشر، بلا تعليقات ولا نصوص ولا imports."""
    out = []
    for rel in DIRS:
        d = os.path.join(root, rel)
        if not os.path.isdir(d):
            continue
        for p in sorted(glob.glob(os.path.join(d, "**", "*.kt"), recursive=True)):
            if "/build/" in p.replace("\\", "/"):
                continue
            relp = os.path.relpath(p, root).replace(os.sep, "/")
            if relp == HELPER:
                continue
            for i, line in enumerate(_code_only(_no_strings(open(p, encoding="utf-8", errors="replace").read())).splitlines(), 1):
                if line.strip().startswith("import "):
                    continue
                if "performScrollToNode" in line:
                    out.append("%s:%d" % (relp, i))
    return out


def gate_scroll_cap(root):
    """(ok, detail) — عقد البوابات."""
    helper = os.path.join(root, HELPER)
    if not os.path.isfile(helper):
        return False, "الـhelper مش موجود: %s — كل سكرول لازم يعدّي على سقف محاولات" % HELPER
    h = _code_only(open(helper, encoding="utf-8", errors="replace").read())
    if "MAX_SCROLL_ATTEMPTS" not in h:
        return False, "الـhelper بلا سقف صريح: MAX_SCROLL_ATTEMPTS مش في %s" % HELPER
    if "AssertionError" not in h:
        return False, "الـhelper بلا فشل واضح: مفيش AssertionError في %s" % HELPER
    hits = call_sites(root)
    if hits:
        return False, ("%d نداء مباشر لـperformScrollToNode بره الـhelper: %s"
                       % (len(hits), " · ".join(hits[:6])))
    return True, "صفر نداء مباشر · الـhelper=%s" % HELPER


def _selftest():
    """أربع ضوابط: موجب (نظيفة PASS) + تلاتة سالبة، وكل سالب بيتأكد إن **سبب الرفض هو السبب المقصود**.

    السالب اللي بيفشل لسبب غلط مش ضابط: لو الشجرة المزروعة فشلت لأن الـhelper مش موجود،
    يبقى مش عارفين إذا كانت البوابة بتمسك النداء أصلًا. عشان كده كل حالة بتقارن نص السبب.
    """
    checks = []
    base = tempfile.mkdtemp()
    try:
        clean = os.path.join(base, "clean")
        os.makedirs(os.path.join(clean, "app/src/test/java/pkg"))
        os.makedirs(os.path.dirname(os.path.join(clean, HELPER)))
        open(os.path.join(clean, HELPER), "w", encoding="utf-8").write(HELPER_STUB)
        open(os.path.join(clean, "app/src/test/java/pkg/OkTest.kt"), "w", encoding="utf-8").write(
            "package pkg\n\nclass OkTest { fun f(c: Any) { c.scrollToAndAssert(hasTestTag(\"b\")) } }\n")

        # ١) ضابط موجب: شجرة نظيفة، الـhelper موجود وبسقف، صفر نداء ⇒ PASS وبرسالة النجاح.
        ok, d = gate_scroll_cap(clean)
        checks.append(("موجب · نظيفة ⇒ PASS", ok and "صفر نداء مباشر" in d, d))

        # ٢) سالب · نداء مباشر مزروع ⇒ FAIL، والسبب «نداء مباشر» مش أي سبب تاني.
        bad = os.path.join(base, "bad")
        shutil.copytree(clean, bad)
        open(os.path.join(bad, "app/src/test/java/pkg/PlantedScrollTest.kt"), "w", encoding="utf-8").write(
            "package pkg\n\nclass PlantedScrollTest {\n"
            "    fun f(c: Any) { c.onNodeWithTag(\"a\").performScrollToNode(hasTestTag(\"b\")) }\n}\n")
        ok, d = gate_scroll_cap(bad)
        checks.append(("سالب · نداء مباشر مزروع ⇒ FAIL بسبب النداء", (not ok) and "نداء مباشر" in d, d))

        # ٣) سالب · الـhelper مش موجود ⇒ FAIL، والسبب «الـhelper مش موجود».
        nohelper = os.path.join(base, "nohelper")
        shutil.copytree(clean, nohelper)
        os.remove(os.path.join(nohelper, HELPER))
        ok, d = gate_scroll_cap(nohelper)
        checks.append(("سالب · helper مش موجود ⇒ FAIL بسبب الـhelper", (not ok) and "helper مش موجود" in d, d))

        # ٤) سالب · helper موجود بلا سقف صريح ⇒ FAIL، والسبب «سقف صريح».
        nocap = os.path.join(base, "nocap")
        shutil.copytree(clean, nocap)
        open(os.path.join(nocap, HELPER), "w", encoding="utf-8").write(
            HELPER_STUB.replace("MAX_SCROLL_ATTEMPTS", "SOME_LIMIT"))
        ok, d = gate_scroll_cap(nocap)
        checks.append(("سالب · helper بلا سقف ⇒ FAIL بسبب السقف", (not ok) and "سقف صريح" in d, d))
    finally:
        shutil.rmtree(base, ignore_errors=True)

    allok = True
    for name, passed, detail in checks:
        print(("%s  %s — %s" % ("PASS" if passed else "FAIL", name, detail[:110])))
        allok &= passed
    print("# SELFTEST %s (%d/%d)" % ("PASS" if allok else "FAIL",
                                     sum(1 for c in checks if c[1]), len(checks)))
    return 0 if allok else 1


if __name__ == "__main__":
    if "--selftest" in sys.argv:
        sys.exit(_selftest())
    if len(sys.argv) < 2:
        print(__doc__)
        sys.exit(2)
    r = gate_scroll_cap(sys.argv[1])
    print(("PASS " if r[0] else "FAIL ") + NAME + " — " + r[1])
    sys.exit(0 if r[0] else 1)


# العقد الموحّد: AUTO_REGISTER بينادي gate(root)
gate = gate_scroll_cap
