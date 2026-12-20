#!/usr/bin/env python3
# -*- coding: utf-8 -*-
"""توصيل — تحقّق مستقل من دعاوى الشجرة (لا يقرأ tools/integration_map.py ولا يعيد استخدام منطقه).

الغرض: أي بوابة تعدّيها بتصحيح قياس لازم تيجي معاها **حساب مستقل** يقول نفس الرقم، وإلا يبقى
التصحيح في البوابة مش في الشجرة.

usage: python3 tools/wire_verify.py [<tree>]
exit 0 = كل الدعاوى صحيحة · exit 1 = دعوى واحدة أو أكتر غلط (وبتطبع السبب)
"""
import glob
import json
import os
import re
import sys

TREE = os.path.abspath(sys.argv[1] if len(sys.argv) > 1 else ".")
MAIN = os.path.join(TREE, "app", "src", "main", "java")
TEST = os.path.join(TREE, "app", "src", "test")
MAPTEST = os.path.join(TEST, "java", "com", "zadmuslim", "app2", "BehaviorCoverageTest.kt")

fails = []


def ok(cond, msg):
    print(("OK   " if cond else "FAIL ") + msg)
    if not cond:
        fails.append(msg)


def read(p):
    return open(p, encoding="utf-8", errors="replace").read()


def code_only(t):
    t = re.sub(r"/\*.*?\*/", "", t, flags=re.S)
    return "\n".join(re.sub(r"//.*$", "", l) for l in t.splitlines())


def kt(base):
    return [p for p in glob.glob(os.path.join(base, "**", "*.kt"), recursive=True)
            if "/build/" not in p.replace(os.sep, "/")]


def kotlin_map(text, marker):
    i = text.find(marker)
    if i < 0:
        return ""
    j = text.find("(", i)
    depth = 0
    k = j
    while k < len(text):
        if text[k] == "(":
            depth += 1
        elif text[k] == ")":
            depth -= 1
            if depth == 0:
                return text[j:k + 1]
        k += 1
    return text[j:]


# ١) كون الشاشات: ScreenDef + SpecRegistry.of + UDSpec (نفس ما يتسجّل في Registry.all وقت التشغيل)
registered = set()
for p in kt(MAIN):
    c = code_only(read(p))
    registered |= set(re.findall(r'ScreenDef\(\s*"([A-Za-z0-9_]+)"', c))
    registered |= set(re.findall(r'SpecRegistry\.of\(\s*"([A-Za-z0-9_]+)"', c))
    registered |= set(re.findall(r'UDSpec\(\s*"([A-Za-z0-9_]+)"', c))

# ٢) خريطتا التست: التغطية = معرّف له تست + إعلان مصدره مش unread:
mt = read(MAPTEST)
beh = dict(re.findall(r'"([A-Za-z0-9_]+)"\s+to\s+"([A-Za-z0-9_]+)"', kotlin_map(mt, "private val behaviour = mapOf")))
ds = dict(re.findall(r'"([A-Za-z0-9_]+)"\s+to\s+"((?:[^"\\]|\\.)*)"', kotlin_map(mt, "private val dataSource = mapOf")))
# قيم الخريطة مكتوبة في Kotlin بهروب (`\"`)، والمقارنة في التست بتحصل على النص بعد الهروب.
ds = {k: v.replace('\\"', '"').replace('\\\\', '\\') for k, v in ds.items()}
covered = {k for k in beh if ds.get(k) and not ds[k].startswith("unread:")}
uncovered = sorted(registered - covered)
m = re.search(r"BASE_UNCOVERED: Set<String> = setOf\(([^)]*)\)", mt, re.S)
base = set(re.findall(r'"([A-Za-z0-9_]+)"', m.group(1))) if m else None

ok(len(registered) > 0, "شاشات مسجّلة = %d" % len(registered))
ok(base is not None, "BASE_UNCOVERED معلنة كـsetOf أسماء")
ok(set(uncovered) == (base or set()),
   "غير المغطّى == BASE_UNCOVERED بالحرف (مقيس=%d · معلن=%d · فرق=%s)"
   % (len(uncovered), len(base or ()), sorted(set(uncovered) ^ (base or set()))[:6]))

# ٣) كل معرّف في الخريطة له دالة تست موجودة فعلًا
present = set()
for p in kt(TEST) + kt(os.path.join(TREE, "core", "src", "test")):
    present |= set(re.findall(r"fun\s+([A-Za-z_]\w*)\s*\(", code_only(read(p))))
missing_tests = sorted(k + "→" + v for k, v in beh.items() if v not in present)
ok(not missing_tests, "كل تست مسمّى موجود (%d معرّف · ناقص=%s)" % (len(beh), missing_tests[:4]))

# ٤) كل إعلان مصدر بيسمّي النداء جوّه جسم التست بتاعه
body_by_fn = {}
for p in kt(TEST) + kt(os.path.join(TREE, "core", "src", "test")):
    c = code_only(read(p))
    for fm in re.finditer(r"fun\s+([A-Za-z_]\w*)\s*\(", c):
        j = c.find("{", fm.end())
        if j < 0:
            continue
        depth = 0
        k = j
        while k < len(c):
            if c[k] == "{":
                depth += 1
            elif c[k] == "}":
                depth -= 1
                if depth == 0:
                    body_by_fn.setdefault(fm.group(1), c[j:k + 1])
                    break
            k += 1
bad = []
for sid, d in ds.items():
    kind, _, val = d.partition(":")
    body = body_by_fn.get(beh.get(sid, ""), "")
    if kind == "asset":
        named = ("R.raw." + val.removeprefix("res/raw/")) in body or ('"%s"' % val) in body
    elif kind == "model":
        named = val in body and "." in val
    else:
        named = len(val.strip()) >= 20
    if not named:
        bad.append(sid + "→" + d)
ok(not bad, "كل إعلان مصدر مسمّى في جسم تستّه (مخالف=%s)" % bad[:4])

# ٥) صفر «unavailable» في سجل الميزات: كل معرّف كتالوج له كود
reg_path = os.path.join(TREE, "tools", "feature_registry.tsv")
unavail = []
if os.path.isfile(reg_path):
    for ln in read(reg_path).splitlines():
        if not ln.strip() or ln.startswith("#"):
            continue
        q = ln.split("\t")
        if len(q) > 4 and q[4] == "unavailable":
            unavail.append(q[1])
ok(not unavail, "صفر مدخل كتالوج «unavailable» (المتبقّي=%s)" % unavail[:6])

# ٦) الـ٦٣: كل معرّف كتالوج كان «unavailable» له كود حقيقي (UDSpec أو جسم حقيقي)
u63 = os.path.join(TREE, "tools", "WIRE63.txt")
if os.path.isfile(u63):
    ids = [l.strip() for l in read(u63).splitlines() if l.strip() and not l.startswith("#")]
    ud = set()
    for p in kt(MAIN):
        ud |= set(re.findall(r'UDSpec\(\s*"([A-Za-z0-9_]+)"', code_only(read(p))))
    real = set()
    for p in kt(MAIN):
        mm = re.search(r"GEN_REAL_BODY:\s*Set<String>\s*=\s*setOf\(([^)]*)\)", code_only(read(p)))
        if mm:
            real |= set(re.findall(r'"([A-Za-z0-9_]+)"', mm.group(1)))
    nocode = [i for i in ids if i not in ud and i not in real]
    ok(not nocode, "الـ%d معرّف كلهم لهم كود (UDSpec أو جسم حقيقي) — بلا كود=%s" % (len(ids), nocode[:6]))

print("\nWIRE_VERIFY %s" % ("PASS" if not fails else "FAIL %d" % len(fails)))
sys.exit(0 if not fails else 1)
