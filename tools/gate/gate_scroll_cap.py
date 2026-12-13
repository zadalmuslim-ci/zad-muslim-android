#!/usr/bin/env python3
# © زاد المسلم · 2026
"""G480: صفر نداء مباشر لـ`performScrollToNode` في التستات — كل سكرول يمرّ على helper بسقف.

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
CANARY = {"G480": ("__files__", [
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
    """(المواضع, عدد الملفات المفحوصة). المقام لازم يطلع مع الرقم — قاعدة ٢."""
    out = []
    scanned = 0
    for rel in DIRS:
        d = os.path.join(root, rel)
        if not os.path.isdir(d):
            continue
        for p in sorted(glob.glob(os.path.join(d, "**", "*.kt"), recursive=True)):
            if "/build/" in p.replace("\\", "/"):
                continue
            scanned += 1
            relp = os.path.relpath(p, root).replace(os.sep, "/")
            if relp == HELPER:
                continue
            for i, line in enumerate(_code_only(_no_strings(open(p, encoding="utf-8", errors="replace").read())).splitlines(), 1):
                if line.strip().startswith("import "):
                    continue
                if "performScrollToNode" in line:
                    out.append("%s:%d" % (relp, i))
    return out, scanned


def gate_scroll_cap(root):
    """(ok, detail) — عقد البوابات. صفر ملفات مفحوصة = MISSING، مش PASS (قاعدة القياس ٥)."""
    helper = os.path.join(root, HELPER)
    if not os.path.isfile(helper):
        return False, "الـhelper مش موجود: %s — كل سكرول لازم يعدّي على سقف محاولات" % HELPER
    h = _code_only(open(helper, encoding="utf-8", errors="replace").read())
    if "MAX_SCROLL_ATTEMPTS" not in h:
        return False, "الـhelper بلا سقف صريح: MAX_SCROLL_ATTEMPTS مش في %s" % HELPER
    if "AssertionError" not in h:
        return False, "الـhelper بلا فشل واضح: مفيش AssertionError في %s" % HELPER
    hits, scanned = call_sites(root)
    if scanned == 0:
        return False, ("MISSING: صفر ملفات .kt مفحوصة تحت %s — صفر مدخلات مش نجاح (قاعدة ٥)"
                       % " · ".join(DIRS))
    if hits:
        return False, ("%d نداء مباشر لـperformScrollToNode بره الـhelper (المفحوص=%d ملف): %s"
                       % (len(hits), scanned, " · ".join(hits[:6])))
    return True, ("صفر نداء مباشر (المفحوص=%d ملف · صفر نداء) · الـhelper=%s" % (scanned, HELPER))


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

        # ٥) ضابط «صفر مدخلات ≠ نجاح»: helper موجود وسليم، بس مفيش أي مجلد تست ⇒ MISSING مش PASS.
        empty = os.path.join(base, "empty")
        os.makedirs(os.path.dirname(os.path.join(empty, HELPER)))
        open(os.path.join(empty, HELPER), "w", encoding="utf-8").write(HELPER_STUB)
        ok, d = gate_scroll_cap(empty)
        checks.append(("سالب · صفر ملفات مفحوصة ⇒ MISSING مش PASS", (not ok) and "MISSING" in d, d))
    finally:
        shutil.rmtree(base, ignore_errors=True)

        # ٦) ضابط G481 موجب: صف بيانات بسقف مشتق ⇒ يعدّي.
        deep_ok = os.path.join(base, "deep_ok")
        os.makedirs(os.path.join(deep_ok, "app/src/test/java/pkg"))
        os.makedirs(os.path.dirname(os.path.join(deep_ok, HELPER)))
        open(os.path.join(deep_ok, HELPER), "w", encoding="utf-8").write(HELPER_STUB)
        open(os.path.join(deep_ok, "app/src/test/java/pkg/DeepRowTest.kt"), "w", encoding="utf-8").write(
            "package pkg\n\nclass DeepRowTest {\n"
            "    fun f(c: Any) { c.scrollToAndAssert(hasTestTag(\"surahpages_row_108\"), scrollCapFor(114)) }\n}\n")
        ok, d = gate_scroll_cap_derived(deep_ok)
        checks.append(("G481 موجب · صف بيانات بسقف مشتق ⇒ PASS", ok, d))

        # ٧) ضابط G481 سالب: نفس الصف بلا سقف ⇒ FAIL بسبب «سقف مشتق».
        deep_bad = os.path.join(base, "deep_bad")
        os.makedirs(os.path.join(deep_bad, "app/src/test/java/pkg"))
        os.makedirs(os.path.dirname(os.path.join(deep_bad, HELPER)))
        open(os.path.join(deep_bad, HELPER), "w", encoding="utf-8").write(HELPER_STUB)
        open(os.path.join(deep_bad, "app/src/test/java/pkg/DeepRowTest.kt"), "w", encoding="utf-8").write(
            "package pkg\n\nclass DeepRowTest {\n"
            "    fun f(c: Any) { c.scrollToAndAssert(hasTestTag(\"surahpages_row_108\")) }\n}\n")
        ok, d = gate_scroll_cap_derived(deep_bad)
        checks.append(("G481 سالب · صف بيانات بلا سقف ⇒ FAIL بسبب السقف المشتق",
                       (not ok) and "سقف مشتق" in d, d))

    allok = True
    for name, passed, detail in checks:
        print(("%s  %s — %s" % ("PASS" if passed else "FAIL", name, detail[:110])))
        allok &= passed
    print("# SELFTEST %s (%d/%d)" % ("PASS" if allok else "FAIL",
                                     sum(1 for c in checks if c[1]), len(checks)))
    return 0 if allok else 1







# ── G481: كل سكرول على صف بيانات مرقّم لازم يمرّر سقف مشتق ────────────────────────────
# ليه: السقف الافتراضي ١٠ = ١٠ شاشات. صف ١٠٨ من ١١٤ أو آخر صف في ٣١١ كتاب أعمق من كده،
# فالتست بيفشل بعد الإصلاح بدل ما يعلّق — وده عيب في الباتش نفسه، مش في التطبيق.
# القاعدة: الهدف اللي جاي من بيانات (صف مرقّم · آخر صف · فئة كتالوج) يمرّر scrollCapFor(...).
DERIVED_PAT = re.compile(r'(_row_\$\{|oi_legacy|hasText\(last|hasText\("99\.)')
ROW_NUM = re.compile(r'_row_(\d+)')
# صف رقمه >= ٢٠ أعمق من ١٠ شاشات عند ارتفاع صف معتاد ⇒ لازم سقف مشتق.
ROW_DEEP = 20
NAME_DERIVED = "كل سكرول على صف بيانات مرقّم بيمرّر سقف مشتق (scrollCapFor)"


def derived_sites(root):
    """(المواضع المخالفة, عدد الملفات المفحوصة) — كل نداء على صف بيانات بلا scrollCapFor."""
    bad = []
    scanned = 0
    for rel in DIRS:
        d = os.path.join(root, rel)
        if not os.path.isdir(d):
            continue
        for p in sorted(glob.glob(os.path.join(d, "**", "*.kt"), recursive=True)):
            if "/build/" in p.replace("\\", "/"):
                continue
            scanned += 1
            relp = os.path.relpath(p, root).replace(os.sep, "/")
            for i, line in enumerate(_code_only(open(p, encoding="utf-8", errors="replace").read()).splitlines(), 1):
                if "scrollToAndAssert" not in line:
                    continue
                if "scrollCapFor" in line:
                    continue
                deep = DERIVED_PAT.search(line) is not None
                if not deep:
                    for m in ROW_NUM.finditer(line):
                        if int(m.group(1)) >= ROW_DEEP:
                            deep = True
                            break
                if deep:
                    bad.append("%s:%d" % (relp, i))
    return bad, scanned


def gate_scroll_cap_derived(root):
    """(ok, detail) — صفر نداء على صف بيانات بلا سقف مشتق."""
    bad, scanned = derived_sites(root)
    if scanned == 0:
        return False, "MISSING: صفر ملفات .kt مفحوصة — صفر مدخلات مش نجاح (قاعدة ٥)"
    if bad:
        return False, ("%d سكرول على صف بيانات بلا سقف مشتق (المفحوص=%d ملف): %s"
                       % (len(bad), scanned, " · ".join(bad[:6])))
    return True, "صفر سكرول على صف بيانات بلا سقف مشتق (المفحوص=%d ملف)" % scanned


CANARY["G481"] = ("__files__", [
    (HELPER, HELPER_STUB),
    ("app/src/test/java/pkg/DeepRowTest.kt",
     "package pkg\n\nclass DeepRowTest {\n"
     "    fun f(c: Any) { c.scrollToAndAssert(hasTestTag(\"surahpages_row_108\")) }\n}\n"),
])



if __name__ == "__main__":
    if "--selftest" in sys.argv:
        sys.exit(_selftest())
    if len(sys.argv) < 2:
        print(__doc__)
        sys.exit(2)
    r = gate_scroll_cap(sys.argv[1])
    print(("PASS " if r[0] else "FAIL ") + NAME + " — " + r[1])
    sys.exit(0 if r[0] else 1)
