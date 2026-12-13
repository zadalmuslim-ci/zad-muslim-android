#!/usr/bin/env python3
# -*- coding: utf-8 -*-
"""G441 — `Guard.safe` مستخدم كعبارة مستقلة وجسمه بيكتب على القرص ⇒ FAIL.

**العيب اللي البوابة بتمنعه:** `Guard.safe(tag, Unit) { CryptoStore.writeNow(...) }` كعبارة مستقلة
بيرمي النتيجة ويمشي. لو الكتابة فشلت، مفيش حد عارف: لا المستدعي، ولا الشاشة، ولا تقرير.
اتقاس على الشجرة (2026-12-13): **١٦ موضع**، منهم ٦ كتابة `AtomicIo` مش بتعدّي على
`CryptoStore.commit` أصلًا — يعني مفيش أي مكان تاني بيعدّها.

**القاعدة:** النداء «مهمل» لو:
  (أ) العبارة اللي فيها النداء بتبدأ بـ`Guard.safe(` نفسها — أو بـ`if (...) `/`for (...)`/`while (...)`
      وبعدهم النداء على طول (يعني النتيجة مش بتتمرر)، **و**
  (ب) جسم اللامبدا بتاعها فيه مشغّل كتابة.
غير كده النداء مستخدم (`val ok = Guard.safe(...)` · `return Guard.safe(...)` · شرط · وسيط) ⇒ مسموح.

**محلل مش regex:** التعليقات والنصوص الحرفية بتتشال، والعبارة بتتحدد بحدود `{` `;` `}`، وجسم
اللامبدا بالأقواس المتوازنة. (درس `MEASUREMENTS`: بوابة بتقرا نص لازم تشيل الكومنتات وتقرا بنية.)

الاستخدام:
  python3 tools/gate/gate_guard_discard.py --tree .
  python3 tools/gate/gate_guard_discard.py --tree . --selftest
"""
import argparse
import pathlib
import re
import shutil
import sys
import tempfile

SRC = "app/src/main/java/com/zadmuslim/app2"
WRITE = re.compile(
    r"\b(?:UserData\.(?:put|add|removeAt|setFlag|setInput)"
    r"|CryptoStore\.(?:writeNow|write|writeAsync|writeWait)"
    r"|AtomicIo\.(?:write|writeText|append)"
    r"|\.writeText\s*\(|\.writeBytes\s*\(|FileOutputStream|FileWriter)"
)
GS = re.compile(r"\bGuard\.safe\s*\(")
# بادئة مسموحة قبل النداء = «النتيجة مش بتتمرر»
CTRL = re.compile(r"^\s*(?:else\s+)?(?:if\s*\([^{};]*\)|for\s*\([^{};]*\)|while\s*\([^{};]*\))?\s*$")


def code_only(text):
    t = re.sub(r"/\*.*?\*/", lambda m: "\n" * m.group(0).count("\n"), text, flags=re.S)
    t = "\n".join(re.sub(r"//.*$", "", l) for l in t.split("\n"))
    out, i = [], 0
    while i < len(t):
        if t[i] == '"':
            j = i + 1
            while j < len(t):
                if t[j] == "\\":
                    j += 2
                    continue
                if t[j] == '"':
                    break
                j += 1
            out.append('""')
            i = j + 1
        else:
            out.append(t[i])
            i += 1
    return "".join(out)


def _close(text, i):
    d = 0
    while i < len(text):
        if text[i] in "({[":
            d += 1
        elif text[i] in ")}]":
            d -= 1
            if d == 0:
                return i
        i += 1
    return len(text) - 1


def check(tree):
    src = pathlib.Path(tree) / SRC
    if not src.is_dir():
        return None
    bad = []
    for f in sorted(src.glob("*.kt")):
        t = code_only(f.read_text(encoding="utf-8", errors="replace"))
        for m in GS.finditer(t):
            start = max(t.rfind("{", 0, m.start()), t.rfind(";", 0, m.start()), t.rfind("}", 0, m.start()))
            if not CTRL.match(t[start + 1:m.start()]):
                continue                       # جزء من تعبير ⇒ النتيجة مستخدمة
            end = _close(t, m.end() - 1)
            b = t.find("{", end)
            body = t[b:_close(t, b) + 1] if b >= 0 else ""
            if WRITE.search(body):
                bad.append("%s:%d" % (f.name, t.count("\n", 0, m.start()) + 1))
    return bad


def verdict(tree):
    bad = check(tree)
    if bad is None:
        return None, ["مجلد المصادر مش موجود: " + SRC]
    return (not bad), bad


# ==== تسجيل تلقائي في tools/gates.py ====
# (بلا لمس `gates.py`: كل باتش بيضيف فوق `if __name__` بيتعارض مع اللي بعده — مقاس ٥ مرات.)
AUTO_REGISTER = True
GATE_ID = "G441"
NAME = "A11Y/بيانات: مفيش Guard.safe بيرمي نتيجة كتابة"
CANARY = ("__files__", [
    ("app/src/main/java/com/zadmuslim/app2/GuardDiscardCanary.kt",
     'package com.zadmuslim.app2\n\nfun GuardDiscardCanary() {\n'
     '    Guard.safe("canary-write", Unit) { CryptoStore.writeNow("k", byteArrayOf(1)) }\n}\n'),
])


def gate(root):
    """(ok, detail) لـgates.py — None = غير مقيسة، مش نجاح."""
    ok, bad = verdict(root)
    if ok is None:
        return None, bad[0] if bad else SRC
    if ok:
        return True, "guard_safe_discarded=0"
    return False, "; ".join(bad[:6])


def selftest():
    """كانارين: المهمل يحمر، والمستخدم يعدّي."""
    tmp = pathlib.Path(tempfile.mkdtemp())
    try:
        src = tmp / SRC
        src.mkdir(parents=True)

        def write(name, body):
            (src / name).write_text("package pkg\n\n" + body, encoding="utf-8")

        # (١) مهمل ⇒ FAIL
        write("Bad.kt",
              "fun save() {\n"
              "    Guard.safe(\"w\", Unit) { CryptoStore.writeNow(\"k\", byteArrayOf(1)) }\n"
              "}\n")
        ok1, bad1 = verdict(tmp)
        caught = (ok1 is False) and any("Bad.kt" in b for b in bad1)

        # (٢) مستخدم ⇒ PASS (وإلا البوابة بتحمر على الإصلاح الصح)
        (src / "Bad.kt").unlink()
        write("Good.kt",
              "fun save() {\n"
              "    val ok = Guard.safe(\"w\", false) { CryptoStore.writeNow(\"k\", byteArrayOf(1)) }\n"
              "    if (!ok) WriteFaults.fail(\"w\")\n"
              "}\n")
        ok2, bad2 = verdict(tmp)
        used_ok = (ok2 is True) and not bad2

        # (٣) مهمل جوه شرط بلا تمرير ⇒ FAIL (الصنف اللي أول نسخة من العدّ فاتته)
        write("IfBody.kt",
              "fun save(p: Boolean) {\n"
              "    if (p) Guard.safe(\"w\", Unit) { AtomicIo.writeText(f, \"x\") }\n"
              "}\n")
        ok3, bad3 = verdict(tmp)
        caught_if = (ok3 is False) and any("IfBody.kt" in b for b in bad3)

        # (٤) Guard.safe بلا كتابة (قراءة مثلًا) ⇒ PASS
        (src / "IfBody.kt").unlink()
        write("Read.kt",
              "fun load() {\n"
              "    Guard.safe(\"r\", Unit) { ErrLog.log(\"x\", \"y\") }\n"
              "}\n")
        ok4, bad4 = verdict(tmp)
        read_ok = (ok4 is True) and not bad4

        ok = caught and used_ok and caught_if and read_ok
        print("selftest: discarded=%s used=%s if_body=%s no_write=%s"
              % (caught, used_ok, caught_if, read_ok))
        print("verdict=" + ("PASS" if ok else "FAIL"))
        return 0 if ok else 1
    finally:
        shutil.rmtree(tmp, ignore_errors=True)


def main():
    ap = argparse.ArgumentParser()
    ap.add_argument("--tree", default=".")
    ap.add_argument("--selftest", action="store_true")
    a = ap.parse_args()
    if a.selftest:
        return selftest()
    tree = pathlib.Path(a.tree).resolve()
    ok, bad = verdict(tree)
    for b in bad[:12]:
        print("FAIL " + b)
    if ok is None:
        print("verdict=NA")
        return 2
    print("guard_safe_discarded=%d" % len(bad))
    print("verdict=" + ("PASS" if ok else "FAIL"))
    return 0 if ok else 1


if __name__ == "__main__":
    sys.exit(main())
