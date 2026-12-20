#!/usr/bin/env python3
# -*- coding: utf-8 -*-
"""G209 — حزم التست: مسار واحد.

العطل اللي بتمنعه: تست بيحل حزمة مرجعية بمسار مكتوب بإيده (`TestPaths.ref("<name>.pack")`)، والمسار ده
بيحل من `testdata/` بس — مجلد مش موجود في الـCI. النتيجة: ١٣ عطل «reference missing under testdata»
على شجرة *فيها* الحزمة، بس في مكان تاني (final_pack/ من الـrelease، أو ZAD_CORPUS).

القاعدة اللي بتتقاس: كل حزمة تست بتقراها لازم تمر على `CorpusPath.named()` / `TestPaths.packOrNull()`
(الترتيب الوحيد: -Dzad.corpus → ZAD_CORPUS → final_pack → testdata). أي `TestPaths.ref("*.pack")`
أو مسار `testdata/...` مكتوب في ملف تست = FAIL.

الاستخدام:
  python3 tools/gate/gate_test_artifacts.py --tree .
  python3 tools/gate/gate_test_artifacts.py --tree . --selftest
"""
import argparse
import pathlib
import re
import shutil
import sys
import tempfile

REF_PACK = re.compile(r'TestPaths\.ref(?:OrNull)?\(\s*"([^"]*\.pack)"')
HARD_TESTDATA = re.compile(r'"testdata/[^"]*"')
ALLOWED_FILES = {"CorpusPath.kt", "TestPaths.kt"}


def scan(tree: pathlib.Path):
    root = tree / "app/src/test"
    bad = []
    if not root.is_dir():
        return bad
    for p in sorted(root.rglob("*.kt")):
        if p.name in ALLOWED_FILES:
            continue
        text = p.read_text(encoding="utf-8", errors="replace")
        for i, line in enumerate(text.splitlines(), 1):
            if line.lstrip().startswith(("//", "*", "/*")):
                continue
            m = REF_PACK.search(line)
            if m:
                bad.append((str(p.relative_to(tree)), i, "TestPaths.ref(pack)", m.group(1)))
            h = HARD_TESTDATA.search(line)
            if h:
                bad.append((str(p.relative_to(tree)), i, "hardcoded testdata path", h.group(0)))
    return bad


def main():
    ap = argparse.ArgumentParser()
    ap.add_argument("--tree", default=".")
    ap.add_argument("--selftest", action="store_true")
    a = ap.parse_args()

    if a.selftest:
        tmp = pathlib.Path(tempfile.mkdtemp(prefix="gate-g200-"))
        try:
            t = tmp / "app/src/test/java/com/zadmuslim/app2"
            t.mkdir(parents=True)
            (t / "Planted.kt").write_text(
                'class Planted {\n'
                '    private val p by lazy { TestPaths.ref("books_20261206.pack") }\n'
                '    private val q = File("testdata/zad_corpus.pack")\n'
                '}\n', encoding="utf-8")
            caught = scan(tmp)
            ok = len(caught) >= 2
            print("selftest: planted 2 violation(s), caught %d" % len(caught))
            for c in caught:
                print("  caught:", c[0], c[1], c[2])
            print("verdict=" + ("PASS" if ok else "FAIL"))
            return 0 if ok else 1
        finally:
            shutil.rmtree(tmp, ignore_errors=True)

    tree = pathlib.Path(a.tree).resolve()
    bad = scan(tree)
    for f, line, kind, what in bad:
        print("FAIL %s:%d %s %s" % (f, line, kind, what))
    testdir = tree / "app/src/test"
    nfiles = sum(1 for _ in testdir.rglob("*.kt")) if testdir.is_dir() else 0
    print("checked=%s files=%d violations=%d" % (testdir, nfiles, len(bad)))
    # 2026-12-13 (طلب main، R20): صفر ملف تست مقروء = القياس مش حاصل، مش PASS.
    if nfiles == 0:
        print("FAIL صفر ملف تست مقروء — القياس مش حاصل (شجرة فاضية أو مسار غلط)")
        print("verdict=FAIL")
        return 1
    print("verdict=" + ("PASS" if not bad else "FAIL"))
    return 0 if not bad else 1


if __name__ == "__main__":
    sys.exit(main())
