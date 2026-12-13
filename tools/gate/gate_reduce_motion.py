#!/usr/bin/env python3
# -*- coding: utf-8 -*-
"""G223 — A11Y-REDUCE-MOTION: التطبيق بيحترم «تقليل الحركة» اللي في إعدادات النظام.

العيب (tools/DEFECTS.tsv · A11Y-REDUCE-MOTION، مقفول 2026-12-12): **صفر قراءة** لإعداد
`ANIMATOR_DURATION_SCALE` في الشجرة كلها. يعني محمد لما يقفل الحركة من إعدادات التليفون (إمكانية
الوصول/المطور)، التطبيق كان بيكمّل يرجّف الشاشات — دوخة حقيقية، مش شكل.

الإصلاح اللي اتكتب: `MotionSpec.reduceMotion(context)` بتقرا الإعداد مرة واحدة، و`Modifier.zadEnter`
(مدخل حركة الدخول الموحّد لكل الشاشات) بتحترمها فالعنصر بيظهر فورًا.

**العيب التاني اللي البوابة دي بتمنعه:** إن الشرط ده يفضل «مكتوب في مواصفة» ومحدش بيتأكد منه.
الحقول بتتشال في تعديل شكل، والكود بيرجع يرجّف، ومحدش يعرف لحد ما حد يشتكي.

الأربع قواعد (كل واحدة FAIL بالاسم):
  R1  إعداد «تقليل الحركة» بيتقرا من **مكان واحد** في `app/src/main` — ومكانه `MotionSpec.kt`.
      (قراءتين = مصدرين لسياسة واحدة، وأول اختلاف بينهم بيبان كسلوك عشوائي.)
  R2  `MotionSpec.reduceMotion` موجودة وجسمها بيقرا `ANIMATOR_DURATION_SCALE`.
  R3  `Modifier.zadEnter` — مدخل حركة الدخول — جسمها بينادي `reduceMotion` (وإلا الشرط مش موصول).
  R4  فيه تست بالاسم بيثبت السلوك (`*educedMotion*` أو `*educeMotion*`) في `app/src/test`.

الاستخدام:
  python3 tools/gate/gate_reduce_motion.py --tree .
  python3 tools/gate/gate_reduce_motion.py --tree . --selftest
"""
import argparse
import pathlib
import re
import shutil
import sys
import tempfile

SRC = "app/src/main/java/com/zadmuslim/app2"
TEST = "app/src/test/java/com/zadmuslim/app2"
SETTING = "ANIMATOR_DURATION_SCALE"
SYNTHETIC_MARK = "tools/SYNTHETIC_TREE.txt"


def read(p):
    return p.read_text(encoding="utf-8", errors="replace")


def code_only(text):
    """كود بلا تعليقات. الدرس من G221: التعليق اللي بيشرح الشرط مش تنفيذ للشرط.
    (`ZadDesign.kt:62` بيقول «النظام طالب تقليل الحركة (ANIMATOR_DURATION_SCALE == 0)» في تعليق،
    وده كان بيتحسب قراءة تانية للإعداد.)"""
    t = re.sub(r"/\*.*?\*/", lambda m: "\n" * m.group(0).count("\n"), text, flags=re.S)
    return "\n".join(re.sub(r"//.*$", "", l) for l in t.splitlines())


def body_of(text, needle):
    """جسم الدالة اللي فيها `needle` — بأقواس متوازنة من أول `{` بعدها."""
    i = text.find(needle)
    if i < 0:
        return None
    b = text.find("{", i)
    if b < 0:
        return ""
    depth = 0
    for k in range(b, len(text)):
        if text[k] == "{":
            depth += 1
        elif text[k] == "}":
            depth -= 1
            if depth == 0:
                return text[b:k + 1]
    return text[b:]


def check(tree):
    bad = []
    src = tree / SRC
    if not src.is_dir():
        return None, ["مجلد المصادر مش موجود: " + SRC]
    files = sorted(src.glob("*.kt"))

    # R1: مكان واحد للقراءة
    readers = [f for f in files if SETTING in code_only(read(f))]
    if not readers:
        bad.append("R1 صفر قراءة لـ" + SETTING + " في app/src/main — «تقليل الحركة» مش محترم أصلًا")
    elif len(readers) > 1:
        bad.append("R1 قراءة من " + str(len(readers)) + " ملف: " + ", ".join(f.name for f in readers)
                   + " — مصدر واحد بس (MotionSpec.kt)")
    elif readers[0].name != "MotionSpec.kt":
        bad.append("R1 القراءة في " + readers[0].name + " مش في MotionSpec.kt — السياسة مكانها واحد")

    # R2: الدالة نفسها
    ms = src / "MotionSpec.kt"
    if not ms.is_file():
        bad.append("R2 MotionSpec.kt مش موجود")
    else:
        t = read(ms)
        b = body_of(code_only(t), "fun reduceMotion(")
        if b is None:
            bad.append("R2 MotionSpec.reduceMotion مش موجودة")
        elif SETTING not in b:
            bad.append("R2 MotionSpec.reduceMotion مش بتقرا " + SETTING + " — بترجّع قيمة ثابتة")

    # R3: مدخل الحركة بيحترمها
    zd = src / "ZadDesign.kt"
    if not zd.is_file():
        bad.append("R3 ZadDesign.kt مش موجود")
    else:
        b = body_of(code_only(read(zd)), "fun Modifier.zadEnter(")
        if b is None:
            bad.append("R3 Modifier.zadEnter مش موجودة")
        elif "reduceMotion" not in b:
            bad.append("R3 Modifier.zadEnter مش بتنادي reduceMotion — الحركة بتشتغل حتى لو النظام طالب تقليلها")

    # R4: تست بالاسم
    td = tree / TEST
    named = []
    if td.is_dir():
        for f in sorted(td.rglob("*.kt")):
            for m in re.finditer(r"fun\s+([A-Za-z0-9_]*(?:educedMotion|educeMotion)[A-Za-z0-9_]*)\s*\(", read(f)):
                named.append(f.name + "::" + m.group(1))
    if not named:
        bad.append("R4 مفيش تست بالاسم بيثبت إن الحركة بتتوقف لما النظام يطلبها")

    return True, bad


def verdict(tree):
    src = tree / SRC
    # الشجرة المصنوعة فيها كام ملف تطبيق بس (مش MotionSpec/ZadDesign) — لو الملفين اللي
    # البوابة بتقيسهم مش موجودين، دي «مش مقيسة» على المصنوعة، وFAIL على الحقيقة.
    if (tree / SYNTHETIC_MARK).is_file() and not ((src / "MotionSpec.kt").is_file()
                                                 and (src / "ZadDesign.kt").is_file()):
        return None, ["الشجرة المصنوعة مالهاش MotionSpec.kt/ZadDesign.kt"]
    ok, bad = check(tree)
    if ok is None:
        if (tree / SYNTHETIC_MARK).is_file():
            return None, bad
        return False, bad
    return (not bad), bad


def selftest():
    """حالتان سالبتان: العطل المزروع لازم يتحمر، والنسخة السليمة لازم تعدّي."""
    tmp = pathlib.Path(tempfile.mkdtemp())
    try:
        src = tmp / SRC
        src.mkdir(parents=True)
        (tmp / TEST).mkdir(parents=True)
        good_ms = ('package com.zadmuslim.app2\nobject MotionSpec {\n'
                   '    fun reduceMotion(context: Any): Boolean = Guard.safe("motion-reduce", false) {\n'
                   '        android.provider.Settings.Global.getFloat(\n'
                   '            context.contentResolver,\n'
                   '            android.provider.Settings.Global.' + SETTING + ',\n'
                   '            1f,\n'
                   '        ) == 0f\n    }\n}\n')
        good_zd = ('package com.zadmuslim.app2\n'
                   'fun Modifier.zadEnter(index: Int = 0): Modifier {\n'
                   '    val reduce = MotionSpec.reduceMotion(ctx)\n'
                   '    return this\n}\n')
        good_test = ('package com.zadmuslim.app2\nclass SurahMapTest {\n'
                     '    @Test fun motionIsSkippedWhenTheSystemAsksForReducedMotion() { }\n}\n')
        (src / "MotionSpec.kt").write_text(good_ms, encoding="utf-8")
        (src / "ZadDesign.kt").write_text(good_zd, encoding="utf-8")
        (tmp / TEST / "SurahMapTest.kt").write_text(good_test, encoding="utf-8")
        ok_clean, bad_clean = verdict(tmp)
        clean_ok = ok_clean is True and not bad_clean

        # (١) مدخل الحركة بيبطل يحترم الإعداد ⇒ لازم تحمر
        (src / "ZadDesign.kt").write_text(good_zd.replace("MotionSpec.reduceMotion(ctx)", "false"),
                                          encoding="utf-8")
        ok1, bad1 = verdict(tmp)
        caught_entry = (ok1 is False) and any("R3" in b for b in bad1)
        (src / "ZadDesign.kt").write_text(good_zd, encoding="utf-8")

        # (٢) القراءة نفسها اتشالت ⇒ لازم تحمر
        (src / "MotionSpec.kt").write_text(good_ms.replace("Global." + SETTING, "Global.SOMETHING_ELSE"),
                                           encoding="utf-8")
        ok2, bad2 = verdict(tmp)
        caught_read = (ok2 is False) and any("R1" in b for b in bad2)
        (src / "MotionSpec.kt").write_text(good_ms, encoding="utf-8")

        # (٣) التست بالاسم اتشال ⇒ لازم تحمر
        (tmp / TEST / "SurahMapTest.kt").write_text(
            "package com.zadmuslim.app2\nclass SurahMapTest { fun x() { } }\n", encoding="utf-8")
        ok3, bad3 = verdict(tmp)
        caught_test = (ok3 is False) and any("R4" in b for b in bad3)

        ok = clean_ok and caught_entry and caught_read and caught_test
        print("selftest: clean=%s entry=%s read=%s test=%s"
              % (clean_ok, caught_entry, caught_read, caught_test))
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
        print("measured=0 · الشجرة المصنوعة مالهاش مصادر التطبيق — مقيسة على الحقيقة")
        print("verdict=NOT_MEASURED")
        return 2
    print("rules=4 · violations=%d" % len(bad))
    print("verdict=" + ("PASS" if ok else "FAIL"))
    return 0 if ok else 1


if __name__ == "__main__":
    sys.exit(main())
