#!/usr/bin/env python3
# -*- coding: utf-8 -*-
"""G142 — صفر علامة تعارض في الشجرة.

السبب (2026-12-12): `git apply -3` على `selfrepair-axis23-apkparity` ساب تعارض في
`Guard.kt` و`RepairPass.kt`، والملفين اتكومتتوا بعلاماتهم واتدفعوا. الشجرة كانت
مش بتترجم، وأي رن عليها كان بيقيس حاجة مش موجودة.

علامة التعارض في ملف مصدر = الشجرة مش مبنية، مش «تحذير».

الاستخدام:
  python3 tools/gate_no_conflict_markers.py [--root .] [--selftest]
كود الخروج: 0 = نضيف · 1 = فيه علامة · 2 = استخدام غلط
"""
import argparse
import os
import sys
import tempfile

MARKERS = ("<<<<<<<", ">>>>>>>", "|||||||")
# `=======` لوحده مش علامة كفاية (بيسطر في ماركداون)، فبيتحسب بس جوّه كتلة تعارض.
SKIP_DIRS = {".git", "build", ".gradle", "__pycache__", ".ci", "node_modules"}
EXTS = (".kt", ".kts", ".py", ".java", ".xml", ".yml", ".yaml", ".tsv", ".txt",
        ".md", ".json", ".sh", ".gradle", ".pro", ".properties")


def scan(root):
    """(العلامات, عدد الملفات اللي اتقرت فعلًا).

    العدد بيرجع بقصد: R20 (2026-12-12) مسك إن البوابة كانت بترجّع PASS على شجرة فاضية —
    صفر ملف اتقرا كان بيتحسب «صفر علامة» ⇒ غياب القياس اتسجل نجاح. ده عكس اللي البوابة موجودة عشانه.
    """
    hits = []
    files = 0
    for dirpath, dirnames, filenames in os.walk(root):
        dirnames[:] = sorted(d for d in dirnames if d not in SKIP_DIRS)
        for name in sorted(filenames):
            if not name.endswith(EXTS):
                continue
            full = os.path.join(dirpath, name)
            rel = os.path.relpath(full, root)
            try:
                with open(full, encoding="utf-8", errors="replace") as f:
                    files += 1
                    for i, line in enumerate(f, 1):
                        if line.startswith(MARKERS):
                            hits.append((rel, i, line.rstrip()[:40]))
            except OSError:
                continue
    return hits, files


def selftest():
    root = tempfile.mkdtemp(prefix="g142.")
    ok = True
    good = os.path.join(root, "A.kt")
    with open(good, "w", encoding="utf-8") as f:
        f.write("fun a() = 1\n")
    if scan(root)[0]:
        print("SELFTEST FAIL: ملف نضيف اتقرا كتعارض")
        ok = False
    else:
        print("SELFTEST OK: نضيف ⇒ صفر")
    bad = os.path.join(root, "B.kt")
    with open(bad, "w", encoding="utf-8") as f:
        f.write("<<<<<<< ours\nval x = 1\n=======\nval x = 2\n>>>>>>> theirs\n")
    hits, nfiles = scan(root)
    if any(h[0] == "B.kt" for h in hits):
        print("SELFTEST OK: علامة ⇒ اتمسكت بالاسم (B.kt:%d)" % hits[0][1])
    else:
        print("SELFTEST FAIL: العلامة ما اتمسكتش")
        ok = False
    # كاناري R20 (2026-12-12): شجرة فاضية لازم ترفض، مش تعدّي. «صفر ملف» مش «صفر علامة».
    empty = tempfile.mkdtemp(prefix="g142.empty.")
    if scan(empty) == ([], 0):
        print("SELFTEST OK: شجرة فاضية ⇒ صفر ملف مقروء (main بيرجّع NO INPUT/rc=2، مش PASS)")
    else:
        print("SELFTEST FAIL: شجرة فاضية ما اترجعتش (0 ملف)")
        ok = False
    return 0 if ok else 1


def main():
    ap = argparse.ArgumentParser()
    ap.add_argument("--root", default=".")
    ap.add_argument("--selftest", action="store_true")
    a = ap.parse_args()
    if a.selftest:
        return selftest()
    hits, nfiles = scan(a.root)
    if nfiles == 0:
        print("G142 NO INPUT · صفر ملف مصدر تحت %s — بوابة ما قرتش حاجة مش بوابة عدّت" % a.root)
        return 2
    if hits:
        print("G142 FAIL · %d علامة تعارض في %d ملف — الشجرة مش مبنية"
              % (len(hits), len({h[0] for h in hits})))
        for rel, i, txt in hits[:40]:
            print("  %s:%d  %s" % (rel, i, txt))
        return 1
    print("G142 PASS · صفر علامة تعارض في %d ملف" % nfiles)
    return 0


if __name__ == "__main__":
    sys.exit(main())
