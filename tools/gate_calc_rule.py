#!/usr/bin/env python3
# -*- coding: utf-8 -*-
"""G190 — شاشة حاسبة بتحسب رقم لازم يكون فيه معادلة معلنة نصًّا (`UDSpec.rule`).

القاعدة (قرار الوكيل 2026-12-13): الشاشة **ممنوع** تعرض رقم من غير سند معلن على نفس الشاشة.
الخلل اللي البوابة دي بتمسكه: `CalcScreen` بيعرض «المعادلة محتاجة مصدر شرعي معلن» لما `rule`
فاضي، و`UdSummary` بيعرض الرقم المحسوب من `CalcSimple` في نفس الوقت — رقم وتناقض في شاشة واحدة.

الطريقة: كل `UDSpec(...)` بنوع `CALC` بيتقرأ من الشجرة، وكل معرّف بيظهر في فرع `when` بينده
`CalcSimple.` بيتحسب «شاشة بتحسب رقم». أي واحدة منهم و`rule` فاضي/غايب ⇒ FAIL.
صفر شاشات محسوبة = FAIL كمان (بوابة على صفر مدخلات مش بوابة).

stdlib فقط. `--selftest` بيزرع العطل ويتأكد إن البوابة بتحمرّ، وبعدين بيشيله ويتأكد إنها بتعدّي.
"""
import os
import re
import sys
import tempfile

KT = ".kt"


def _kt_files(root):
    out = []
    for base in ("app/src/main", "app/src/test", "benchmark"):
        d = os.path.join(root, *base.split("/"))
        for dirpath, _dirs, files in os.walk(d):
            for f in files:
                if f.endswith(KT):
                    out.append(os.path.join(dirpath, f))
    return out


def _read(p):
    with open(p, encoding="utf-8", errors="replace") as fh:
        return fh.read()


def _paren_body(text, start):
    """نص الأقواس من `(` اللي عند `start` لقوسه المقابل، مع تجاهل الأقواس جوّه النصوص."""
    depth = 0
    i = start
    in_str = False
    esc = False
    while i < len(text):
        c = text[i]
        if in_str:
            if esc:
                esc = False
            elif c == "\\":
                esc = True
            elif c == '"':
                in_str = False
        else:
            if c == '"':
                in_str = True
            elif c == "(":
                depth += 1
            elif c == ")":
                depth -= 1
                if depth == 0:
                    return text[start + 1:i], i
        i += 1
    return None, None


def specs(root):
    """[(file, line, id, kind, rule)] لكل UDSpec في الشجرة."""
    out = []
    for p in _kt_files(root):
        t = _read(p)
        for m in re.finditer(r"\bUDSpec\(", t):
            body, _ = _paren_body(t, m.end() - 1)
            if body is None:
                continue
            ids = re.findall(r'"([^"]*)"', body)
            km = re.search(r"UDKind\.(\w+)", body)
            if not ids or not km:
                continue
            rm = re.search(r'rule\s*=\s*"([^"]*)"', body)
            rule = rm.group(1).strip() if rm else ""
            line = t.count("\n", 0, m.start()) + 1
            out.append((p, line, ids[0], km.group(1), rule))
    return out


def computing_ids(root):
    """{id: (file, line)} — معرّفات شاشات بتنادي CalcSimple. في فرع `when` بتاعها."""
    out = {}
    for p in _kt_files(root):
        if os.path.basename(p) == "UserData.kt":
            continue
        t = _read(p)
        for m in re.finditer(r"CalcSimple\.", t):
            head = t[max(0, m.start() - 1200):m.start()]
            ids = re.findall(r'"([A-Za-z0-9_]+)"\s*->', head)
            if not ids:
                continue
            out.setdefault(ids[-1], (p, t.count("\n", 0, m.start()) + 1))
    return out


def measure(root):
    sp = {s[2]: s for s in specs(root)}
    comp = computing_ids(root)
    bad = []
    for sid, (p, line) in sorted(comp.items()):
        s = sp.get(sid)
        if s is None:
            bad.append((sid, "مفيش UDSpec بالمعرّف ده", p, line))
        elif s[3] != "CALC":
            bad.append((sid, "نوعه %s مش CALC" % s[3], s[0], s[1]))
        elif not s[4]:
            bad.append((sid, "rule فاضي — رقم بلا سند معلن", s[0], s[1]))
    return sp, comp, bad


def gate(root):
    sp, comp, bad = measure(root)
    if not sp:
        # شجرة مصنوعة/ناقصة: مفيش UDSpec خالص ⇒ مفيش حاجة تتقاس. «غير مقيس» مش PASS.
        return None, "مفيش UDSpec في الشجرة — غير مقيس"
    if not comp:
        # فيه شاشات UDSpec بس ولا واحدة بتنادي CalcSimple ⇒ الحساب اتشال من الكود، وده عيب حقيقي.
        return False, "فيه %d UDSpec ولا واحدة بتنادي CalcSimple — الحسابات اتشالت" % len(sp)
    if bad:
        head = " · ".join("%s (%s)" % (b[0], b[1]) for b in bad[:6])
        return False, "%d شاشة بتحسب رقم بلا معادلة معلنة من %d: %s" % (len(bad), len(comp), head)
    return True, "%d شاشة بتحسب رقم وكلها معادلة معلنة" % len(comp)


def selftest():
    ok = True
    with tempfile.TemporaryDirectory() as td:
        d = os.path.join(td, "app", "src", "main", "java", "x")
        os.makedirs(d)
        # 1) عطل مزروع: حاسبة بتنادي CalcSimple وrule فاضي ⇒ لازم تحمرّ
        with open(os.path.join(d, "Bad.kt"), "w", encoding="utf-8") as fh:
            fh.write('package x\n\nval S = listOf(\n'
                     '    UDSpec("zzcalc", "كاناري", UDKind.CALC, listOf("المدخل")),\n'
                     ')\n\nfun f(id: String) = when (id) {\n'
                     '    "zzcalc" -> CalcSimple.budget(1, 2)\n'
                     '    else -> null\n}\n')
        g, msg = gate(td)
        print("== عطل مزروع: %s — %s" % ("CAUGHT" if not g else "MISSED", msg))
        ok = ok and not g
        # 2) نفس الشاشة بمعادلة معلنة ⇒ لازم تعدّي
        with open(os.path.join(d, "Bad.kt"), "w", encoding="utf-8") as fh:
            fh.write('package x\n\nval S = listOf(\n'
                     '    UDSpec("zzcalc", "كاناري", UDKind.CALC, listOf("المدخل"), rule = "الباقي = أ − ب"),\n'
                     ')\n\nfun f(id: String) = when (id) {\n'
                     '    "zzcalc" -> CalcSimple.budget(1, 2)\n'
                     '    else -> null\n}\n')
        g, msg = gate(td)
        print("== معادلة معلنة: %s — %s" % ("PASS" if g else "RED", msg))
        ok = ok and g
        # 3) شجرة فاضية ⇒ لازم تحمرّ (مش تعدّي على صفر)
        empty = os.path.join(td, "empty")
        os.makedirs(os.path.join(empty, "app", "src", "main"))
        g, msg = gate(empty)
        print("== شجرة فاضية: %s — %s" % ("CAUGHT" if not g else "MISSED", msg))
        ok = ok and not g
    print("== النتيجة: %s" % ("كل الحالات صح" if ok else "البوابة نفسها بايظة"))
    return 0 if ok else 1


def main(argv):
    if "--selftest" in argv:
        return selftest()
    root = argv[1] if len(argv) > 1 else "."
    g, msg = gate(root)
    print(("PASS " if g else "FAIL ") + msg)
    return 0 if g else 1


if __name__ == "__main__":
    sys.exit(main(sys.argv))
