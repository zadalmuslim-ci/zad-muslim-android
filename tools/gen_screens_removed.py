#!/usr/bin/env python3
# -*- coding: utf-8 -*-
"""يسجّل سبب إزالة كل id خرج من الجدول المولّد في `tools/SCREENS_REMOVED.tsv`.

قاعدة 2026-12-12 (قرار الأب): **مفيش سطر بيتشال من سجل قياس — بيتعلّم.** الإزالة ما بتبقاش صامتة:
كل id كان في `tools/SCREENS_BASELINE.tsv` وخرج من `GEN_ENTRIES` لازم يبقى له سطر بسبب هنا،
والسطر ده هو اللي بيتقرا في الـbaseline وفي `tools/INTEGRATION_MAP.tsv` (بعمود حالة ومرجع سطر).

الأداة **بتضيف الناقص بس**: السطور الموجودة ما بتتلمسش ولا بتترتب تاني، والسطر اللي ليه سبب
مكتوب بالإيد بيفضل زي ما هو. مفيش سطر بيتكتب بلا سبب: القالب بيقول إيه اللي اتشال وفين.

    python3 tools/gen_screens_removed.py <tree> [--commit SHA] [--reason TEXT] [--dry]
"""
import os
import re
import sys

BASE = os.path.join("tools", "SCREENS_BASELINE.tsv")
REMOVED = os.path.join("tools", "SCREENS_REMOVED.tsv")
GEN = os.path.join("app", "src", "main", "java", "com", "zadmuslim", "app2", "Gen713.kt")

DEFAULT_REASON = ("مدخل كتالوج بلا شاشة ولا مصدر ولا مسار — اتشال من GEN_ENTRIES في %s "
                  "(مسحة 2026-12-11)")


def read_baseline_ids(root):
    p = os.path.join(root, BASE)
    out = []
    for line in open(p, encoding="utf-8"):
        if not line.strip() or line.startswith("#"):
            continue
        out.append(line.split("\t")[0].strip())
    return out


def read_removed(root):
    """كل سطر في السجل زي ما هو (تعليق أو شاشة) + خريطة الاسم ⇒ رقم السطر.

    **مهم:** الإرجاع بيحفظ السطور الأصلية كلها. أول نسخة من الأداة كانت بتحفظ التعليقات بس
    وتكتب فوق الـ306 سطر — يعني مسحت السجل بدل ما تزوّده. السجل ما بيتمسحش، بيتمدّد.
    """
    p = os.path.join(root, REMOVED)
    lines, declared = [], {}
    for i, line in enumerate(open(p, encoding="utf-8").read().split("\n"), 1):
        if not line.strip():
            continue
        lines.append(line)
        if not line.startswith("#"):
            declared[line.split("\t")[0].strip()] = i
    return lines, declared


def gen_ids(root):
    t = open(os.path.join(root, GEN), encoding="utf-8").read()
    return set(re.findall(r'GenEntry\("([^"]+)"', t))


def main(argv):
    root = os.path.abspath(argv[1] if len(argv) > 1 and not argv[1].startswith("-") else ".")
    commit = argv[argv.index("--commit") + 1] if "--commit" in argv else "HEAD"
    reason = argv[argv.index("--reason") + 1] if "--reason" in argv else (DEFAULT_REASON % commit)
    dry = "--dry" in argv

    base = read_baseline_ids(root)
    lines, declared = read_removed(root)
    gen = gen_ids(root)
    gone = [i for i in base if i not in gen]
    missing = [i for i in gone if i not in declared]
    stale = [i for i in declared if i not in gone]

    print("baseline=%d · خرجوا من الجدول=%d · مسجّلين=%d · ناقص=%d · سطور بلا شاشة مقابلة=%d"
          % (len(base), len(gone), len(declared), len(missing), len(stale)))
    if missing:
        print("  ناقص: " + " ".join(missing[:12]) + (" …" if len(missing) > 12 else ""))
    if stale:
        print("  سطور مش في الـbaseline: " + " ".join(stale[:12]))

    if not missing or dry:
        return 0
    p = os.path.join(root, REMOVED)
    out = lines + ["%s\t%s" % (i, reason) for i in missing]
    with open(p, "w", encoding="utf-8") as f:
        f.write("\n".join(out) + "\n")
    print("اتكتب %d سطر في %s" % (len(missing), REMOVED))
    return 0


if __name__ == "__main__":
    sys.exit(main(sys.argv))
