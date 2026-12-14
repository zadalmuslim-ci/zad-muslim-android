#!/usr/bin/env python3
# -*- coding: utf-8 -*-
"""G402 — كل ملف بايثون في `tools/` بيتكومبايل.

العطل اللي بتمنعه (حصل معايا 2026-12-13، مرتين): كتبت بلوك تسجيل جوه **نص regex** فيه نفس سطر
`if __name__ == "__main__":`، فـ`tools/gates.py` بقى بايثون مكسور. الكسر ما اتلقطش غير لما
شغّلت `py_compile` بإيدي. وبوابة مكسورة = كل البوابات ميتة، والباقي بيقول PASS وهو مش شايف حاجة.

القاعدة: أي ملف `.py` تحت `tools/` لازم يعدّي `compile()`. صفر ملف = MISSING مش PASS.

  python3 tools/gate/gate_py_compile.py --tree .
  python3 tools/gate/gate_py_compile.py --tree . --selftest
"""
import argparse
import pathlib
import shutil
import sys

from gate_scanned import scanned
import tempfile

NAME = "كل ملف بايثون في tools/ بيتكومبايل"
SKIP_DIRS = {"__pycache__", ".git", "node_modules", "m2repo"}


def scan(root: pathlib.Path):
    bad, total = [], 0
    for p in sorted(root.rglob("*.py")):
        if any(part in SKIP_DIRS for part in p.parts):
            continue
        total += 1
        try:
            compile(p.read_text(encoding="utf-8", errors="replace"), str(p), "exec")
        except SyntaxError as e:
            bad.append("%s:%s %s" % (p.relative_to(root), e.lineno, e.msg))
    return total, bad


def measure(tree: pathlib.Path):
    root = tree / "tools"
    if not root.is_dir():
        return False, "مفيش tools/ — MISSING مش PASS"
    total, bad = scan(root)
    if total == 0:
        return False, "صفر ملف بايثون مفحوص — MISSING مش PASS"
    if bad:
        return False, "%d ملف مكسور: %s" % (len(bad), "؛ ".join(bad[:3]))
    return True, "files=%d all compile · %s" % (total, scanned(total, "files"))


def gate(root="."):
    return measure(pathlib.Path(root).resolve())


def main():
    ap = argparse.ArgumentParser()
    ap.add_argument("--tree", default=".")
    ap.add_argument("--selftest", action="store_true")
    a = ap.parse_args()
    if a.selftest:
        tmp = pathlib.Path(tempfile.mkdtemp(prefix="g217-"))
        try:
            (tmp / "tools").mkdir(parents=True)
            (tmp / "tools" / "ok.py").write_text("x = 1\n", encoding="utf-8")
            ok1, _ = measure(tmp)
            (tmp / "tools" / "broken.py").write_text("if True:\nprint(1)\n", encoding="utf-8")
            ok2, _ = measure(tmp)
            (tmp / "tools" / "broken.py").unlink()
            empty = pathlib.Path(tempfile.mkdtemp(prefix="g217e-"))
            (empty / "tools").mkdir()
            ok3, _ = measure(empty)
            shutil.rmtree(empty, ignore_errors=True)
            good = ok1 and (not ok2) and (not ok3)
            print("selftest: clean=%s broken-caught=%s empty=MISSING(%s)" % (ok1, not ok2, not ok3))
            print("verdict=" + ("PASS" if good else "FAIL"))
            return 0 if good else 1
        finally:
            shutil.rmtree(tmp, ignore_errors=True)
    ok, msg = measure(pathlib.Path(a.tree).resolve())
    print(msg)
    print("verdict=" + ("PASS" if ok else "FAIL"))
    return 0 if ok else 1


if __name__ == "__main__":
    sys.exit(main())
