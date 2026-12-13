#!/usr/bin/env python3
"""G197 — لا رقم قياس بلا ختم شجرة.

الغلطة اللي البوابة دي بتمنعها (حصلت ٣ مرات ٢٠٢٦-١٢-١٣): رقم اتقاس على شجرة فرع
واتقارن برقم من فرع تاني، فطلع «٧٥٪ من المتن مش في الفهرس» وهو رقم مالوش وجود.
السبب الجذري: مفيش حاجة بتربط الرقم بالشجرة اللي اتقاس عليها.

القاعدة: أي قياس بيتكتب في تقرير لازم يطلع من `--stamp`، واللي بيطبع:
    MEASURE tree=<sha> dirty=<no> tool=<tool> denominator=<n>
ولو الشجرة فيها تعديلات غير مدفوعة (dirty) ⇒ **FAIL**: رقم على شجرة مش مطابقة
للكوميت مش قابل لإعادة الإنتاج، ومينفعش يتحوّل لتقرير.

الاستخدام:
    python3 tools/gate_measure_stamp.py --stamp --tree . --tool "search_index_build.py --docs-only" --denominator 509
    python3 tools/gate_measure_stamp.py --selftest
"""
import argparse
import os
import subprocess
import sys
import tempfile


def git(tree, *args):
    r = subprocess.run(("git", "-C", tree) + args, capture_output=True, text=True)
    return r.returncode, r.stdout.strip(), r.stderr.strip()


def tree_state(tree):
    """(sha, dirty, reason)."""
    rc, out, err = git(tree, "rev-parse", "HEAD")
    if rc != 0:
        return None, None, "مش مستودع git: %s" % (err.splitlines()[-1] if err else "rev-parse failed")
    sha = out
    rc, out, _ = git(tree, "status", "--porcelain")
    if rc != 0:
        return sha, None, "status failed"
    dirty = out.strip()
    return sha, bool(dirty), dirty


def stamp(tree, tool, denominator):
    sha, dirty, info = tree_state(tree)
    if sha is None:
        print("G197 MISSING: %s" % info)
        return False
    if dirty is None:
        print("G197 MISSING: حالة الشجرة مش مقروءة")
        return False
    if dirty:
        first = "\n".join(info.splitlines()[:5])
        print("G197 FAIL: الشجرة فيها تعديلات غير مدفوعة — الرقم مش قابل لإعادة الإنتاج")
        print(first)
        return False
    if denominator is None or int(denominator) <= 0:
        print("G197 FAIL: المقام لازم يكون رقم أكبر من صفر (صفر مدخلات = MISSING مش نجاح)")
        return False
    print("MEASURE tree=%s dirty=no tool=%s denominator=%d" % (sha, tool, int(denominator)))
    return True


def selftest():
    cases = []

    # ١) شجرة نظيفة ⇒ PASS ومعاها sha
    with tempfile.TemporaryDirectory() as r:
        git(r, "init", "-q")
        open(os.path.join(r, "a.txt"), "w").write("x")
        git(r, "-c", "user.email=a@b", "-c", "user.name=a", "add", ".")
        git(r, "-c", "user.email=a@b", "-c", "user.name=a", "commit", "-qm", "init")
        ok = stamp(r, "tool-x", 509)
        cases.append(("شجرة نظيفة ⇒ PASS بختم sha", ok is True))

    # ٢) شجرة فيها تعديل غير مدفوع ⇒ FAIL
    with tempfile.TemporaryDirectory() as r:
        git(r, "init", "-q")
        open(os.path.join(r, "a.txt"), "w").write("x")
        git(r, "-c", "user.email=a@b", "-c", "user.name=a", "add", ".")
        git(r, "-c", "user.email=a@b", "-c", "user.name=a", "commit", "-qm", "init")
        open(os.path.join(r, "a.txt"), "w").write("y")
        ok = stamp(r, "tool-x", 509)
        cases.append(("شجرة dirty ⇒ FAIL", ok is False))

    # ٣) مش مستودع git ⇒ MISSING (FAIL)
    with tempfile.TemporaryDirectory() as r:
        ok = stamp(r, "tool-x", 509)
        cases.append(("مش مستودع ⇒ MISSING (FAIL)", ok is False))

    # ٤) مقام صفر ⇒ FAIL
    with tempfile.TemporaryDirectory() as r:
        git(r, "init", "-q")
        open(os.path.join(r, "a.txt"), "w").write("x")
        git(r, "-c", "user.email=a@b", "-c", "user.name=a", "add", ".")
        git(r, "-c", "user.email=a@b", "-c", "user.name=a", "commit", "-qm", "init")
        ok = stamp(r, "tool-x", 0)
        cases.append(("مقام صفر ⇒ FAIL (صفر مدخلات ≠ نجاح)", ok is False))

    failed = 0
    for name, passed in cases:
        print(("PASS  " if passed else "FAIL  ") + name)
        if not passed:
            failed += 1
    print("G197-SELFTEST: %s (%d/%d)" % ("PASS" if failed == 0 else "FAIL", len(cases) - failed, len(cases)))
    return failed == 0


def main():
    ap = argparse.ArgumentParser()
    ap.add_argument("--stamp", action="store_true")
    ap.add_argument("--tree", default=".")
    ap.add_argument("--tool", default="")
    ap.add_argument("--denominator", type=int)
    ap.add_argument("--selftest", action="store_true")
    a = ap.parse_args()
    if a.selftest:
        sys.exit(0 if selftest() else 1)
    if not a.stamp:
        print("لازم --stamp أو --selftest")
        sys.exit(2)
    sys.exit(0 if stamp(a.tree, a.tool, a.denominator) else 1)


if __name__ == "__main__":
    main()
