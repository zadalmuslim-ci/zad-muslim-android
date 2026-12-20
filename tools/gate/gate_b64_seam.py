#!/usr/bin/env python3
# -*- coding: utf-8 -*-
"""G404 — الـseam بيختار من البيئة، والتست مش بيعيد توصيله بإيده.

العطل اللي بتمنعه (٨ صفوف "not mocked" في السجل): `B64` كان افتراضيه `android.util.Base64`،
وكل تست لازم يفتكر يستبدله بـ`java.util.Base64`. تست واحد بس (`FixVerificationTest`) افتكر،
والباقي طلع `Method encodeToString in android.util.Base64 not mocked` بدل ما يقيس النسخة الاحتياطية.

القاعدتين:
  ١) `B64.kt` لازم يختار من البيئة (فرع على `robolectric` أو `java.vm.name`) — مش افتراضي أندرويد.
  ٢) ممنوع أي ملف تحت `app/src/test` يعيّن `B64.enc =` أو `B64.dec =` — لو احتاج، يبقى الـseam ناقص.

  python3 tools/gate/gate_b64_seam.py --tree .
  python3 tools/gate/gate_b64_seam.py --tree . --selftest
"""
import argparse
import pathlib
import re
import shutil
import sys
import tempfile

NAME = "B64 seam بيختار من البيئة · صفر إعادة توصيل في التست"
SRC = "app/src/main/java/com/zadmuslim/app2/B64.kt"
BRANCH = re.compile(r"robolectric|java\.vm\.name")
ASSIGN = re.compile(r"\bB64\.(enc|dec)\s*=")


def measure(tree: pathlib.Path):
    src = tree / SRC
    if not src.is_file():
        return False, "B64.kt مش موجود — MISSING مش PASS"
    text = src.read_text(encoding="utf-8", errors="replace")
    if not BRANCH.search(text):
        return False, "B64.kt مفيهوش فرع على بيئة التست (robolectric / java.vm.name)"
    root = tree / "app/src/test"
    hits = []
    if root.is_dir():
        for p in sorted(root.rglob("*.kt")):
            for i, line in enumerate(p.read_text(encoding="utf-8", errors="replace").splitlines(), 1):
                if line.lstrip().startswith(("//", "*", "/*")):
                    continue
                if ASSIGN.search(line):
                    hits.append("%s:%d" % (p.relative_to(tree), i))
    if hits:
        return False, "%d إعادة توصيل يدوي في التست: %s" % (len(hits), " · ".join(hits[:4]))
    return True, "seam=env · manual_rewire=0"


def gate(root="."):
    return measure(pathlib.Path(root).resolve())


def main():
    ap = argparse.ArgumentParser()
    ap.add_argument("--tree", default=".")
    ap.add_argument("--selftest", action="store_true")
    a = ap.parse_args()
    if a.selftest:
        tmp = pathlib.Path(tempfile.mkdtemp(prefix="g220-"))
        try:
            src = tmp / SRC
            src.parent.mkdir(parents=True)
            (tmp / "app/src/test/java/com/zadmuslim/app2").mkdir(parents=True)
            src.write_text('object B64 { val enc = android.util.Base64 }\n', encoding="utf-8")
            ok1, m1 = measure(tmp)
            src.write_text('object B64 { val jvm = android.os.Build.FINGERPRINT.startsWith("robolectric") }\n', encoding="utf-8")
            ok2, m2 = measure(tmp)
            (tmp / "app/src/test/java/com/zadmuslim/app2/T.kt").write_text('class T { fun x() { B64.enc = { "" } } }\n', encoding="utf-8")
            ok3, m3 = measure(tmp)
            good = (not ok1) and ok2 and (not ok3)
            print("selftest: no-branch-caught=%s env-branch-passes=%s manual-rewire-caught=%s" % (not ok1, ok2, not ok3))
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
