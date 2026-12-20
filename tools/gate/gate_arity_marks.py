#!/usr/bin/env python3
# -*- coding: utf-8 -*-
"""G-arity: كل علامة `// arity:N src:…` لازم تتحقق — العلامة قياس مش وعد.

    python3 tools/gate_arity_marks.py <tree>        # ٠ = كل العلامات متحققة، ١ = فيه علامة غلط
    python3 tools/gate_arity_marks.py --selftest    # شجرة مصنوعة: سليمة + عطل مزروع

**ليه بوابة:** مواضع فهرسة `[1]` على قوائم متغيّرة الطول اتقفلت بالكلام مرة («ده آمن بالبناء»)،
والكلام ما بيمنعش الرجوع. العلامة هنا ليها شكل ثابت بيتقرا آليًا:

    // arity:2 src:intArrayOf(i+1, r+1)

ولكل علامة تتحقق تلات حاجات:
  ١) `arity:N` رقم صحيح > ٠، وفيه `src:` بعدها.
  ٢) نص `src` موجود **حرفيًا** في نفس الملف فوق العلامة (في آخر ٤٠ سطر).
  ٣) عدد العناصر في `src` (عدّ الفواصل على عمق ١ جوّه الأقواس) == `N`.

علامة غلط أو مصدر اتغيّر أو اتشال ⇒ FAIL باسم الملف والسطر والرقمين.
مفيش ولا علامة في الشجرة ⇒ FAIL كذلك (صفر مدخلات مش نجاح).
"""
import glob
import os
import re
import shutil
import sys
import tempfile

DIRS = ("app/src/main", "core/src/main", "zpk/src/main", "content/src/main")
MARK = re.compile(r'//\s*arity\s*:\s*(\d+)\s+src\s*:\s*(\S.*?)\s*$')


def elems(src):
    """عدد عناصر تعبير باني قائمة/مصفوفة — عدّ الفواصل على عمق ١."""
    i = src.find("(")
    if i < 0:
        return None
    depth = 0
    n = 1
    empty = True
    while i < len(src):
        c = src[i]
        if c == "(":
            depth += 1
            if depth == 1:
                n = 0
        elif c == ")":
            depth -= 1
            if depth == 0:
                return 0 if empty else n + 1
        elif c == "," and depth == 1:
            n += 1
        if depth >= 1 and not c.isspace() and c not in "(,":
            empty = False
        i += 1
    return None if not empty else 0


def scan(tree):
    marks = []
    for d in DIRS:
        for p in glob.glob(os.path.join(tree, d, "**", "*.kt"), recursive=True):
            rel = os.path.relpath(p, tree)
            src = open(p, encoding="utf-8", errors="replace").read().splitlines()
            for i, line in enumerate(src):
                m = MARK.search(line)
                if not m:
                    continue
                want = int(m.group(1))
                body = m.group(2)
                window = "\n".join(src[max(0, i - 40): i])   # السطور اللي فوق العلامة بس — سطر العلامة نفسه فيه src دائمًا
                found = body in window
                got = elems(body) if found else None
                marks.append(dict(file=rel, line=i + 1, want=want, src=body,
                                  found=found, got=got,
                                  ok=bool(found and want > 0 and got == want)))
    return marks


NAME = "علامة arity مقيسة: المصدر موجود فوق العلامة وعدد عناصره = المعلن"


def gate(root):
    """مدخل البوابة لـgates.py: (ok, msg). كاناري داخلي أولًا، وبعده القياس على الشجرة."""
    import io as _io
    import contextlib as _ctx
    _buf = _io.StringIO()
    with _ctx.redirect_stdout(_buf):
        _sel = main(["--selftest"])
    if _sel != 0:
        return False, "ARITY_SELFTEST_FAIL — البوابة نفسها مش متحققة (P36)"
    marks = scan(root)
    bad = [m for m in marks if not m["ok"]]
    msg = "MARKERS=%d VERIFIED=%d BAD=%d" % (len(marks), len(marks) - len(bad), len(bad))
    if not marks:
        return False, "MISSING: " + msg + " — مفيش ولا علامة، البوابة مش قايسة حاجة"
    if bad:
        msg += " · " + "; ".join("%s:%d معلن=%d مقيس=%s" % (b["file"], b["line"], b["want"], b["got"]) for b in bad[:3])
    return (not bad), msg[:300]


def main(argv=None):
    argv = sys.argv if argv is None else argv
    if "--selftest" in argv:
        t = tempfile.mkdtemp()
        os.makedirs(os.path.join(t, "core/src/main/kotlin"))
        p = os.path.join(t, "core/src/main/kotlin/A.kt")
        good = "fun f() {\n    val v = intArrayOf(i+1, r+1)\n    // arity:2 src:intArrayOf(i+1, r+1)\n    use(v[1])\n}\n"
        open(p, "w").write(good)
        m1 = scan(t)
        ok1 = len(m1) == 1 and m1[0]["ok"]
        bad = "fun f() {\n    val v = intArrayOf(i+1)\n    // arity:2 src:intArrayOf(i+1)\n    use(v[1])\n}\n"
        open(p, "w").write(bad)
        m2 = scan(t)
        ok2 = len(m2) == 1 and not m2[0]["ok"] and m2[0]["got"] == 1 and m2[0]["want"] == 2
        gone = "fun f() {\n    val v = intArrayOf(i+1, r+1)\n    // arity:2 src:intArrayOf(x)\n    use(v[1])\n}\n"
        open(p, "w").write(gone)
        m3 = scan(t)
        ok3 = len(m3) == 1 and not m3[0]["ok"] and not m3[0]["found"]
        os.remove(p)
        open(os.path.join(t, "core/src/main/kotlin/B.kt"), "w").write("fun g() { use(1) }\n")
        ok4 = len(scan(t)) == 0
        shutil.rmtree(t)
        print("سليم: %s · علامة غلط: %s · مصدر مش موجود: %s · بلا علامات: %s" % (ok1, ok2, ok3, ok4))
        ok = ok1 and ok2 and ok3 and ok4
        print("SELFTEST", "PASS" if ok else "FAIL")
        return 0 if ok else 1
    tree = argv[1] if len(argv) > 1 else "."
    marks = scan(tree)
    bad = [m for m in marks if not m["ok"]]
    print("علامات arity: %d · متحققة: %d · بايظة: %d" % (len(marks), len(marks) - len(bad), len(bad)))
    for m in bad:
        print("  بايظ %s:%d معلن=%d والمقيس=%s src=%s" % (m["file"], m["line"], m["want"], m["got"], m["src"]))
    if not marks:
        print("MISSING: مفيش ولا علامة في الشجرة — البوابة مش قايسة حاجة")
        return 1
    return 1 if bad else 0


if __name__ == "__main__":
    sys.exit(main())
