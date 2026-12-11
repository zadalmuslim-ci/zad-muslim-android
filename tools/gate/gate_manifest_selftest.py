#!/usr/bin/env python3
"""selftest لبوابة G21: شجرة فيها رفض مزروع ⇒ PASS، وشجرة بتفتح الباكدج من غير تحقق ⇒ FAIL."""
import sys, os, tempfile, shutil
sys.path.insert(0, os.path.dirname(os.path.dirname(os.path.abspath(__file__))))
import gates

GOOD = '''package x
object Packs {
    const val PACK_REFUSED_MARKER = "pack refused"
    fun a() { ErrLog.log("PACKS", "extracted x does not match its pin") }
    fun b() { if (!manOk) { ErrLog.log("PACKS", "manifest missing for " + name + " " + PACK_REFUSED_MARKER); return } }
}
'''
BAD = '''package x
object Packs {
    fun b() { val m = manifest; open(m) }
}
'''

def run(src, expect):
    root = tempfile.mkdtemp()
    try:
        d = os.path.join(root, "app/src/main/java/com/zadmuslim/app2")
        os.makedirs(d)
        open(os.path.join(d, "Packs.kt"), "w", encoding="utf-8").write(src)
        ok, msg = gates.G21(root)
        good = (ok == expect)
        print(("OK   " if good else "WRONG") + " expect=%s got=%s — %s" % (expect, ok, msg))
        return good
    finally:
        shutil.rmtree(root, ignore_errors=True)

a = run(GOOD, True)
b = run(BAD, False)
print("SELFTEST " + ("PASS" if (a and b) else "FAIL"))
sys.exit(0 if (a and b) else 1)
