#!/usr/bin/env python3
# © زاد المسلم · 2026
"""G146 — صفر نص متجمّع في التاجات والمسارات.

العيب اللي اتولدت منه (2026-12-12):
    التاج اتكتب `"cs" + "_share"` في `ReaderToolbar`. البوابة G144 بتدور على النص الحرفي
    `cs_share` في `ContentScreen.kt` ⇒ ما لقيتهوش ⇒ قالت «دليل ميت». **والميزة حيّة ١٠٠٪**،
    والتست `ReaderToolbarSharedControlsTest` بيلاقي التاج على الشاشة. يعني الكود سليم
    والبوابة عمياء: أي مقارنة نص حرفي في كوتلن ممكن تتغش بالتجميع (`"G" + "144"`).

الحكم:
    أي سطر بيعرّف تاج/مسار/تنقّل **وفيه تجميع نصّي** ⇒ FAIL بالسطر والملف.
    الاستثناء الوحيد: سطر فيه `// concat-ok` وبعده سبب مكتوب (٦ حروف على الأقل).

الاستخدام:
    python3 tools/gate_no_composed_tags.py --selftest     # بيزرع عطل ويتأكد إنه اتمسك
    python3 tools/gate_no_composed_tags.py --root .        # يقيس الشجرة

أكواد الخروج: ٠ = صفر · ١ = فيه سطور متجمّعة · ٢ = مش مقيس (شجرة فاضية / مفيش مدخل)
"""

import os
import re
import sys
import tempfile

# سياق «تاج أو مسار أو تنقّل». مضيّق بقصد: `TAG` العام في اللوجات مش تاج شاشة.
CONTEXT = re.compile(
    r'(testTag\s*[(=]'
    r'|contentDescription\s*='
    r'|deepLink'
    r'|"route"'
    r'|\broute\s*='
    r'|\bnavigate\s*\('
    r'|\bgo\s*\('
    r'|\bRoute\s*\('
    r'|navController\.)'
)

# التجميع اللي بيعمي البوابات: **نصّ حرفي + نصّ حرفي** (`"cs" + "_share"` · `"G" + "144"`).
# القالب اللي فيه متغيّر (`tag + "_go"` · `"${tag}_go"`) مش تجميع مخفي: التاج متغيّر أصلًا،
# وبيتقاس بعدّاد تاني (عدد التاجات) مش بمقارنة نص حرفي. عشان كده مفيش FAIL عليه، بس بيتعدّ.
CONCAT = re.compile(r'"[^"\\n]*"\s*\+\s*"[^"\\n]*"')
TEMPLATE = re.compile(r'\$\{|\b\w+\s*\+\s*"|"\s*\+\s*\w+')

OK_MARK = "// concat-ok"
SRC_ROOTS = ("app/src", "core/src")


def _reason_after(line):
    """سبب مكتوب بعد العلامة، ولا None."""
    i = line.find(OK_MARK)
    if i < 0:
        return None
    tail = line[i + len(OK_MARK):].strip()
    return tail if len(tail) >= 6 else None


def scan(root):
    """يرجّع (fails, measured) — fails قائمة (path, lineno, text, kind)."""
    fails = []
    measured = 0
    seen = 0
    templated = 0
    for top in SRC_ROOTS:
        base = os.path.join(root, top)
        if not os.path.isdir(base):
            continue
        for dirpath, dirnames, filenames in os.walk(base):
            dirnames[:] = [d for d in dirnames if d not in (".git", "build", "test", "androidTest")]
            for fn in sorted(filenames):
                if not fn.endswith((".kt", ".java")):
                    continue
                path = os.path.join(dirpath, fn)
                rel = os.path.relpath(path, root).replace(os.sep, "/")
                seen += 1
                try:
                    with open(path, encoding="utf-8", errors="replace") as fh:
                        for lineno, line in enumerate(fh, 1):
                            stripped = line.lstrip()
                            if stripped.startswith(("//", "*", "/*")):
                                continue
                            m = CONTEXT.search(line)
                            if not m:
                                continue
                            seg = line[m.start():]
                            if not CONCAT.search(seg):
                                if TEMPLATE.search(seg):
                                    templated += 1
                                continue
                            measured += 1
                            if _reason_after(line) is not None:
                                continue
                            fails.append((rel, lineno, line.rstrip()[:160], "concat"))
                except OSError:
                    continue
    return fails, measured, seen, templated


def selftest():
    """كاناري: عطل مزروع لازم يتمسك بالاسم، وشجرة نضيفة لازم تطلع صفر، والاستثناء لازم يعدّي."""
    ok = True
    with tempfile.TemporaryDirectory() as td:
        os.makedirs(os.path.join(td, "app/src/main/java/pkg"))
        dirty = os.path.join(td, "app/src/main/java/pkg/S.kt")
        with open(dirty, "w", encoding="utf-8") as fh:
            fh.write('package pkg\n'
                     'val t = testTag("cs" + "_share")\n'
                     'val r = go("bo" + "ok")\n')
        fails, measured, _, _ = scan(td)
        names = ["%s:%d" % (f[0], f[1]) for f in fails]
        if len(fails) == 2 and measured == 2:
            print("SELFTEST OK: تجميع في تاج ⇒ اتمسك بالاسم (%s)" % ", ".join(names))
        else:
            print("SELFTEST FAIL: كان المفروض ٢ مخالفة، طلع %d (measured=%d)" % (len(fails), measured))
            ok = False

        # شجرة نضيفة: تاجات حرفية ⇒ صفر
        with open(dirty, "w", encoding="utf-8") as fh:
            fh.write('package pkg\n'
                     'val t = testTag("cs_share")\n'
                     'val r = go("book")\n')
        fails2, measured2, _, _ = scan(td)
        if not fails2 and measured2 == 0:
            print("SELFTEST OK: تاج حرفي ⇒ صفر مخالفة")
        else:
            print("SELFTEST FAIL: شجرة نضيفة طلعت %d مخالفة" % len(fails2))
            ok = False

        # الاستثناء بسبب مكتوب ⇒ يعدّي · والاستثناء بلا سبب ⇒ يتمسك
        with open(dirty, "w", encoding="utf-8") as fh:
            fh.write('package pkg\n'
                     'val a = testTag("cs" + "_share") // concat-ok البادئة مشتركة مع شريط القارئ\n'
                     'val b = testTag("cs" + "_book") // concat-ok\n')
        fails3, measured3, _, _ = scan(td)
        if len(fails3) == 1 and measured3 == 2 and "S.kt:3" in "%s:%d" % (fails3[0][0], fails3[0][1]):
            print("SELFTEST OK: استثناء بسبب بيعدّي · استثناء بلا سبب اتمسك بالاسم (S.kt:3)")
        else:
            print("SELFTEST FAIL: الاستثناء مش مضبوط — مخالفات=%d" % len(fails3))
            ok = False

        # شجرة فاضية ⇒ مش مقيس، مش PASS
        with tempfile.TemporaryDirectory() as empty:
            fails4, measured4, seen4, _ = scan(empty)
            if not fails4 and measured4 == 0 and seen4 == 0:
                print("SELFTEST OK: شجرة فاضية ⇒ صفر ملف مقروء (main بيرجّع NO INPUT/rc=2، مش PASS)")
            else:
                print("SELFTEST FAIL: شجرة فاضية طلعت قراءة %d ملف" % seen4)
                ok = False
    return 0 if ok else 1


def main(argv):
    args = list(argv[1:])
    if "--selftest" in args:
        return selftest()
    root = "."
    if "--root" in args:
        root = args[args.index("--root") + 1]
    elif args:
        root = args[0]
    fails, measured, seen, templated = scan(root)
    if seen == 0:
        print("G146 NO INPUT: صفر ملف مصدر مقروء تحت %s — مش مقيس، مش PASS" % root)
        return 2
    if fails:
        print("G146 FAIL · %d نص حرفي متجمّع في تاج/مسار · مقيس=%d · قوالب=%d · ملفات=%d"
              % (len(fails), measured, templated, seen))
        for rel, lineno, text, _kind in fails[:40]:
            print("  %s:%d ← %s" % (rel, lineno, text))
        if len(fails) > 40:
            print("  … و%d غيرهم" % (len(fails) - 40))
        return 1
    print("G146 PASS · صفر نص حرفي متجمّع في تاج/مسار · مقيس=%d · قوالب(متغيّر)=%d · ملفات=%d"
          % (measured, templated, seen))
    return 0


def gate_no_composed_tags(root="."):
    """شكل البوابة اللي `tools/gates.py` بينادي عليه: (ok, رسالة)."""
    fails, measured, seen, templated = scan(root)
    if seen == 0:
        return False, "G146 NO INPUT: صفر ملف مصدر مقروء — مش مقيس، مش PASS"
    if fails:
        first = " · ".join("%s:%d" % (f[0], f[1]) for f in fails[:5])
        return False, ("نص حرفي متجمّع=%d [%s] · مقيس=%d · قوالب=%d" % (len(fails), first, measured, templated))
    return True, ("صفر نص حرفي متجمّع في تاج/مسار · مقيس=%d · قوالب(متغيّر)=%d · ملفات=%d"
                  % (measured, templated, seen))


if __name__ == "__main__":
    sys.exit(main(sys.argv))
