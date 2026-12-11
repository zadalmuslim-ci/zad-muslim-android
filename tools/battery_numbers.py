#!/usr/bin/env python3
# -*- coding: utf-8 -*-
"""battery_numbers — «بطارية مقيسة» (درس نوكيا): كل رقم بطارية بيظهر للمستخدم من قياس، مش مكتوب بالإيد.

الفكرة: التطبيق عنده الأوفلاين؛ الناقص إن أرقام البطارية تبقى مقيسة. البوابة بتقرا الكود وبتشترط:

  D1 صفر رقم مكتوب بالإيد في نص بيظهر للمستخدم: أي نص فيه رقم عن البطارية/الاستهلاك لازم يكون
     متكوّن من قيمة محسوبة (fmt/ar/toString/‎${…})، مش رقم مزروع في النص.
  D2 صفوف الخطة ليها مصدر مكتوب: كل صف في AlarmPlan بيرجع `source` غير فاضي، والـperDay محسوب
     من `everyHours` مش رقم جانب المنبّه.
  D3 فحص البطارية بيقيس من الجهاز: BatteryAudit.run بيقرا PackageManager/Process فعليًا (صلاحيات،
     خدمات، targetSdk، وقت CPU) — مش بيرجّع ثوابت.

usage:
  battery_numbers.py <tree>
  battery_numbers.py <tree> --only D2
  battery_numbers.py <tree> --inject D1
"""
import os
import re
import shutil
import sys
import tempfile

PKG = os.path.join("app", "src", "main", "java", "com", "zadmuslim", "app2")

# نصوص مش أرقام ادعاء: مفاتيح، أسماء صلاحيات، أسماء فحوص، صيغ
ALLOW = (
    "WAKE_LOCK", "FOREGROUND_SERVICE", "setExactAndAllowWhileIdle", "setAndAllowWhileIdle",
    "targetSdk", "bat_", "%s", "%d", "%.3f", "AndroidManifest", "AlarmManager", "Doze",
)
DIGITS = re.compile(r"[0-9\u0660-\u0669]")


def rd(p):
    with open(p, encoding="utf-8", errors="replace") as f:
        return f.read()


def code_only(t):
    t = re.sub(r"/\*.*?\*/", "", t, flags=re.S)
    return "\n".join(re.sub(r"//.*$", "", l) for l in t.splitlines())


def src(root, name):
    p = os.path.join(root, PKG, name)
    return code_only(rd(p)) if os.path.isfile(p) else None


def literals(t):
    """نصوص الكود (بلا تعليقات) مع موضعها."""
    return [(m.start(), m.group(1)) for m in re.finditer(r'"((?:[^"\\\n]|\\.)*)"', t)]


def d1(root):
    """أرقام البطارية اللي المستخدم بيقراها = الوسيط التالت في Item(...) جوه BatteryAudit."""
    t = src(root, "BatteryAudit.kt")
    if t is None:
        return None, "BatteryAudit.kt مش موجود"
    items = re.findall(r'Item\("([^"]+)",\s*[^,]+,\s*"((?:[^"\\]|\\.)*)"', t)
    if not items:
        return None, "صفوف فحص البطارية مش مقروءة"
    bad = []
    for key, value in items:
        if not DIGITS.search(value):
            continue
        # رقم مكتوب جوه نص = ادعاء مش قياس. الرقم المقيس بيتحط بـ fmt/ar/toString خارج النص.
        bad.append(key + ': "' + value[:40] + '"')
    if bad:
        return False, "رقم بطارية مكتوب بالإيد في نص للمستخدم: " + " · ".join(bad[:4])
    return True, "%d صف فحص بطارية، صفر رقم مكتوب بالإيد" % len(items)


def d2(root):
    t = src(root, "BatteryAudit.kt")
    if t is None:
        return None, "BatteryAudit.kt مش موجود"
    if "val perDay: Double get() = 24.0 / everyHours" not in t:
        return False, "perDay مش محسوب من everyHours (رقم مكتوب جانب المنبّه)"
    rows = [r for r in re.findall(r'Row\(([^)]*)\)', t) if "val " not in r]
    if not rows:
        return False, "الخطة مش مبنية من صفوف Row"
    bad = []
    for r in rows:
        parts = [p.strip() for p in r.split(",")]
        if len(parts) < 3:
            bad.append(r[:40])
            continue
        src_arg = parts[2]
        if not (src_arg.startswith('"') and len(src_arg) > 2):
            bad.append(r[:40])
    if bad:
        return False, "صفوف بلا مصدر مكتوب: " + " · ".join(bad[:3])
    return True, "%d صف في الخطة، كلهم بمصدر، والـperDay محسوب من الكود" % len(rows)


def d3(root):
    t = src(root, "BatteryAudit.kt")
    if t is None:
        return None, "BatteryAudit.kt مش موجود"
    if "fun run(" not in t:
        return False, "BatteryAudit.run مش موجودة"
    b = t[t.find("fun run("):]
    need = (("getPackageInfo", "صلاحيات/خدمات الجهاز"), ("applicationInfo.targetSdkVersion", "targetSdk الفعلي"),
            ("processCpuMs()", "وقت CPU المقيس"), ("AlarmPlan.", "الخطة المحسوبة"))
    missing = [label for token, label in need if token not in b]
    if missing:
        return False, "الفحص مش بيقيس من الجهاز: ناقص " + " · ".join(missing)
    return True, "الفحص بيقرا الصلاحيات والخدمات وtargetSdk ووقت CPU من الجهاز، ويقارن بالخطة"


CHECKS = (("D1", d1), ("D2", d2), ("D3", d3))


def run(root, only=None):
    fails = 0
    for cid, fn in CHECKS:
        if only and cid != only:
            continue
        ok, msg = fn(root)
        if ok is None:
            print("%s N/A %s" % (cid, msg))
            fails += 1
        else:
            print("%s %s %s" % (cid, "PASS" if ok else "FAIL", msg))
            if not ok:
                fails += 1
    return 0 if fails == 0 else 1


# ------------------------------------------------------------------ كاناري

def _edit(root, name, old, new):
    p = os.path.join(root, PKG, name)
    t = rd(p)
    if old not in t:
        raise SystemExit("الحقن مش لاقي النص في " + name)
    open(p, "w", encoding="utf-8").write(t.replace(old, new, 1))


def _m1(root):
    _edit(root, "BatteryAudit.kt",
          'out.add(Item("bat_doze_safe"',
          'out.add(Item("bat_claim", true, "التطبيق بيوفر ٤٠٪ من البطارية"))\n        out.add(Item("bat_doze_safe"')


def _m2(root):
    _edit(root, "BatteryAudit.kt",
          'listOf(Row("friday", 168.0, "FridayScheduler.armNext", exact = false))',
          'listOf(Row("friday", 168.0, "", exact = false))')


def _m3(root):
    p = os.path.join(root, PKG, "BatteryAudit.kt")
    t = rd(p)
    if "ctx.packageManager.getPackageInfo" not in t:
        raise SystemExit("الحقن مش لاقي النص في BatteryAudit.kt")
    t = t.replace("ctx.packageManager.getPackageInfo", "1 + 1 // getPackageInfo")
    open(p, "w", encoding="utf-8").write(t)


INJECT = {"D1": _m1, "D2": _m2, "D3": _m3}


def inject(root, cid):
    if cid not in INJECT:
        print("كاناري مش معروف: " + cid)
        return 2
    tmp = tempfile.mkdtemp(prefix="bat-")
    try:
        dst = os.path.join(tmp, "t")
        shutil.copytree(root, dst, ignore=shutil.ignore_patterns("build", ".git", "__pycache__"))
        try:
            INJECT[cid](dst)
        except (SystemExit, FileNotFoundError):
            ok0, msg0 = dict(CHECKS)[cid](dst)
            hit0 = (ok0 is False)
            print("inject %s: اتمسك=%s · الشجرة ناقصة فمفيش نص للحقن · %s" % (cid, hit0, msg0[:110]))
            return 0 if hit0 else 1
        ok, msg = dict(CHECKS)[cid](dst)
        others = [oid for oid, ofn in CHECKS if oid != cid and ofn(dst)[0] is False]
        hit = (ok is False)
        print("inject %s: اتمسك=%s%s · %s" % (cid, hit, (" · أضرار: " + ",".join(others)) if others else "", msg[:120]))
        return 0 if hit else 1
    finally:
        shutil.rmtree(tmp, ignore_errors=True)


def main(argv):
    if "--inject" in argv:
        return inject(argv[1], argv[argv.index("--inject") + 1])
    if len(argv) < 2:
        print(__doc__)
        return 2
    root = argv[1]
    only = argv[argv.index("--only") + 1] if "--only" in argv else None
    return run(root, only)


if __name__ == "__main__":
    sys.exit(main(sys.argv))
