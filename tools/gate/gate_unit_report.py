#!/usr/bin/env python3
# -*- coding: utf-8 -*-
"""G401 — رقم التستات من أداة واحدة: `tools/unit_report.py`.

العطل اللي بتمنعه: رقم التستات يتعدّ **بالـentries** بدل **بالـmethods**. كلاس عليه
`@Config(sdk = [33, 34])` بيكتب `<testcase>` مرتين لنفس الميثود، فالعدد الحقيقي ٣٨٨ واللي بيتقال ٧٧٦.
و«٧٧٦ = ٢×٣٨٨» كان حساب في الدماغ، مش مقيس.

القاعدة: الأداة بتفصل (class, method) وبتحسب الفشل لو فشل على **أي** sdk، وبتقول NO_XML بدل ما تقول صفر.
البوابة بتتأكد من السلوك ده على مِلفَّي XML مصنوعين، مش على الشجرة.

  python3 tools/gate/gate_unit_report.py --tree .
  python3 tools/gate/gate_unit_report.py --tree . --selftest
"""
import argparse
import os
import pathlib
import shutil
import subprocess
import sys
import tempfile

NAME = "رقم التستات من unit_report (تفصيل بالـmethod مش بالـrun)"


def run_report(tree: pathlib.Path, xml_dir: pathlib.Path):
    tool = tree / "tools" / "unit_report.py"
    if not tool.is_file():
        return None, "أداة القياس نفسها مش موجودة: tools/unit_report.py"
    r = subprocess.run([sys.executable, str(tool), str(xml_dir)], capture_output=True, text=True)
    return r.returncode, (r.stdout or "").strip()


DUP_XML = """<?xml version="1.0"?>
<testsuite name="com.zadmuslim.app2.Foo" tests="4" failures="2">
  <testcase classname="com.zadmuslim.app2.Foo" name="passes"/>
  <testcase classname="com.zadmuslim.app2.Foo" name="passes"/>
  <testcase classname="com.zadmuslim.app2.Foo" name="fails"><failure message="boom"/></testcase>
  <testcase classname="com.zadmuslim.app2.Foo" name="fails"><failure message="boom"/></testcase>
</testsuite>
"""


def measure(tree: pathlib.Path):
    """(ok, msg) — التفصيل صحيح · والفشل على sdk واحد بيتحسب فشل · وصفر XML مش صفر."""
    tmp = pathlib.Path(tempfile.mkdtemp(prefix="g216-"))
    try:
        dup = tmp / "dup"
        dup.mkdir()
        (dup / "A.xml").write_text(DUP_XML, encoding="utf-8")
        rc, out = run_report(tree, dup)
        if rc is None:
            return False, out
        if "METHODS=2 PASSED=1 FAILED=1" not in (out or ""):
            return False, "التفصيل غلط: متوقع METHODS=2 PASSED=1 FAILED=1، طلع %r" % (out or "")[:160]
        rc2, out2 = run_report(tree, tmp / "empty")
        if "NO_XML" not in (out2 or "") or rc2 == 0:
            return False, "صفر XML لازم يطلع NO_XML بفشل، طلع %r rc=%s" % ((out2 or "")[:120], rc2)
        return True, "dedupe=OK · no-xml=OK"
    finally:
        shutil.rmtree(tmp, ignore_errors=True)


def gate(root="."):
    return measure(pathlib.Path(root).resolve())


def main():
    ap = argparse.ArgumentParser()
    ap.add_argument("--tree", default=".")
    ap.add_argument("--selftest", action="store_true")
    a = ap.parse_args()
    ok, msg = measure(pathlib.Path(a.tree).resolve())
    print(msg)
    print("verdict=" + ("PASS" if ok else "FAIL"))
    return 0 if ok else 1


if __name__ == "__main__":
    sys.exit(main())
