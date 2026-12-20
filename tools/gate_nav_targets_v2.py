#!/usr/bin/env python3
# -*- coding: utf-8 -*-
"""G202 — كل زرار له هدف حقيقي (الرقم كان G197 واتغيّر لـG202 وقت الدمج، والراس ما اتحدّثش): التنقّل بيروح لشاشة مسجّلة، ومفيش معالِج فاضي.

**ليه البوابة دي:** زرار بيفتح شاشة مش موجودة مش بيعمل كراش — `MainActivity` بيدوّر الشاشة في
`Registry` وبيرجع للرئيسية لو ملقاهاش. يعني الفشل **صامت**: الزرار موجود، بيتضغط، ومفيش حاجة بتحصل.
ونفس الكلام لمعالِج فاضي `onClick = { }`. الاتنين مش بيبانوا في أي تست إلا لو حد دوس بنفسه.

القواعد:
  ١. أي معرّف مكتوب حرفيًا في `Nav.go("x")` أو `Nav.target = "x"` أو `Registry.byId("x")` لازم يكون
     في سجل الشاشات (ScreenDef ∪ UDSpec ∪ GenEntry). معرّف مش موجود = FAIL.
  ٢. أي موقع ضغط (`onClick = {`, `zadClickable {`, `.clickable {`) جسمه فاضي = FAIL.
  ٣. صفر شاشات أو صفر موقع ضغط = FAIL (بوابة على صفر مدخلات مش بوابة).

stdlib فقط. `--selftest` بيزرع العطلين ويتأكد إن البوابة بتحمرّ، وبعدين بيشيلهم ويتأكد إنها بتعدّي.
"""
import json
import os
import re
import sys
import tempfile

KT_DIR = os.path.join("app", "src", "main", "java", "com", "zadmuslim", "app2")


def _snap_keys(root):
    """مفاتيح `screens_snap.json` المشحون — نص اللقطة هو أول شرط في تسجيل شاشة مولّدة."""
    p = os.path.join(root, "app", "src", "main", "assets", "screens_snap.json")
    try:
        with open(p, encoding="utf-8") as fh:
            return set(json.load(fh).keys())
    except Exception:
        return set()


def _real_body(text):
    """`GEN_REAL_BODY` من `GenScreens.kt`: معرّفات ليها كومبوزابل حقيقي، فبتتسجّل بلا نص لقطة."""
    m = re.search(r'GEN_REAL_BODY[^=]*=\s*setOf\(([^)]*)\)', text)
    return set(re.findall(r'"([A-Za-z0-9_]+)"', m.group(1))) if m else set()


def _files(root):
    """كل `.kt` تحت `app/src/main` — مش مجلد الباكدج بس. الكاناري بيتزرع في مسار الباكدج الحقيقي،
    والشجرة المصنوعة بتحط مصادرها في `pkg/`؛ القصر على مسار واحد كان بيخلّي الكاناري مش مقروء."""
    d = os.path.join(root, "app", "src", "main")
    out = []
    for dirpath, _dirs, files in os.walk(d):
        for f in sorted(files):
            if f.endswith(".kt"):
                out.append(os.path.join(dirpath, f))
    return out


def _body(t, i):
    """جسم بلوك `{...}` من الموضع `i`، مع تجاهل الأقواس جوّه النصوص."""
    d = 0
    j = i
    in_str = False
    esc = False
    while j < len(t):
        c = t[j]
        if in_str:
            if esc:
                esc = False
            elif c == "\\":
                esc = True
            elif c == '"':
                in_str = False
        elif c == '"':
            in_str = True
        elif c == "{":
            d += 1
        elif c == "}":
            d -= 1
            if d == 0:
                return t[i + 1:j]
        j += 1
    return t[i + 1:]


CLICK = re.compile(r"(onClick\s*=\s*\{|zadClickable\s*\{|\.clickable\s*\{)")


def measure(root):
    files = _files(root)
    src = {}
    for p in files:
        with open(p, encoding="utf-8", errors="replace") as fh:
            src[p] = fh.read()
    everything = "\n".join(src.values())
    screens = set(re.findall(r'ScreenDef\(\s*"([A-Za-z0-9_]+)"', everything))
    screens |= set(re.findall(r'UDSpec\(\s*"([A-Za-z0-9_]+)"', everything))
    screens |= set(re.findall(r'SpecRegistry\.of\(\s*"([A-Za-z0-9_]+)"\)', everything))
    # 2026-12-14 (عيب مقيس في البوابة نفسها): `GenEntry` **مش تسجيل**. `genDefs` بيفلتر بـ
    # (SnapReader.hasText || LegacyRoutes || GEN_REAL_BODY)، فالصفوف اللي بتفشل الفلتر مش شاشات أصلًا —
    # والبواية كانت بتعدّها «مسجّلة»، فخمسة أزرار ميتة (program · tracker · b3Prio · goals · health)
    # عدّت من تحت G202 وهي بتضغط ومفيش حاجة بتحصل. التسجيل = اللي بيتعرض فعلًا، مش اللي في الجدول.
    gen = set(re.findall(r'GenEntry\(\s*"([A-Za-z0-9_]+)"', everything))
    snap = _snap_keys(root)
    routes = set(re.findall(r'"([A-Za-z0-9_]+)"\s+to',
                            src.get(os.path.join(root, KT_DIR, 'LegacyRoutes.kt'), '')))
    real = _real_body(src.get(os.path.join(root, KT_DIR, 'GenScreens.kt'), ''))
    screens |= {g for g in gen if g in snap or g in routes or g in real}
    navs = []
    for p, t in src.items():
        for m in re.finditer(r'Nav\.go\(\s*"([A-Za-z0-9_]+)"', t):
            navs.append((m.group(1), p, t.count("\n", 0, m.start()) + 1))
        for m in re.finditer(r'Nav\.target\s*=\s*"([A-Za-z0-9_]+)"', t):
            navs.append((m.group(1), p, t.count("\n", 0, m.start()) + 1))
        for m in re.finditer(r'Registry\.byId\(\s*"([A-Za-z0-9_]+)"', t):
            navs.append((m.group(1), p, t.count("\n", 0, m.start()) + 1))
    empty, total = [], 0
    for p, t in src.items():
        for m in CLICK.finditer(t):
            i = t.find("{", m.start())
            if i < 0:
                continue
            total += 1
            if not _body(t, i).strip():
                empty.append((p, t.count("\n", 0, m.start()) + 1))
    dangling = [(i, p, ln) for (i, p, ln) in navs if i not in screens]
    return dict(screens=screens, navs=navs, clicks=total, empty=empty, dangling=dangling)


def gate(root):
    m = measure(root)
    if not m["screens"]:
        return None, "مفيش سجل شاشات في الشجرة — غير مقيس"
    if not m["clicks"]:
        return False, "صفر موقع ضغط في الشجرة — البوابة مش قادرة تقيس"
    bad = []
    for (i, p, ln) in m["dangling"]:
        bad.append("تنقّل لشاشة مش مسجّلة: %s (%s:%d)" % (i, os.path.basename(p), ln))
    for (p, ln) in m["empty"]:
        bad.append("معالِج فاضي: %s:%d" % (os.path.basename(p), ln))
    if bad:
        return False, "%d مشكلة: %s" % (len(bad), " · ".join(bad[:6]))
    return True, ("شاشات=%d · أهداف تنقّل=%d (كلها مسجّلة) · مواقع ضغط=%d (كلها بمعالِج)"
                  % (len(m["screens"]), len(m["navs"]), m["clicks"]))


def selftest():
    ok = True
    with tempfile.TemporaryDirectory() as td:
        d = os.path.join(td, KT_DIR)
        os.makedirs(d)
        base = ('package x\n\nval S = listOf(ScreenDef("home", "ر") { }\n)\n'
                'fun f() { Nav.go("home", 1) }\n'
                'fun g() { Button(onClick = { Nav.go("home", 1) }) { } }\n')
        # ١) تنقّل لشاشة وهمية ⇒ لازم تحمرّ
        with open(os.path.join(d, "A.kt"), "w", encoding="utf-8") as fh:
            fh.write(base + 'fun h() { Nav.go("zzz_ghost", 1) }\n')
        g, msg = gate(td)
        print("== تنقّل لشاشة وهمية: %s — %s" % ("CAUGHT" if not g else "MISSED", msg))
        ok = ok and not g
        # ٢) معالِج فاضي ⇒ لازم تحمرّ
        with open(os.path.join(d, "A.kt"), "w", encoding="utf-8") as fh:
            fh.write(base + 'fun h() { Button(onClick = { }) { } }\n')
        g, msg = gate(td)
        print("== معالِج فاضي: %s — %s" % ("CAUGHT" if not g else "MISSED", msg))
        ok = ok and not g
        # ٣) سليم ⇒ لازم يعدّي
        with open(os.path.join(d, "A.kt"), "w", encoding="utf-8") as fh:
            fh.write(base)
        g, msg = gate(td)
        print("== سليم: %s — %s" % ("PASS" if g else "RED", msg))
        ok = ok and g
        # ٤) شجرة فاضية ⇒ لازم تحمرّ/تكون غير مقيسة، مش PASS
        empty = os.path.join(td, "empty")
        os.makedirs(os.path.join(empty, KT_DIR))
        g, msg = gate(empty)
        print("== شجرة فاضية: %s — %s" % ("CAUGHT" if not g else "MISSED", msg))
        ok = ok and not g
    print("== النتيجة: %s" % ("كل الحالات صح" if ok else "البوابة نفسها بايظة"))
    return 0 if ok else 1


if __name__ == "__main__":
    if "--selftest" in sys.argv:
        sys.exit(selftest())
    root = sys.argv[1] if len(sys.argv) > 1 else "."
    good, why = gate(root)
    print(("PASS " if good else ("N/A " if good is None else "FAIL ")) + why)
    sys.exit(0 if good else 1)
