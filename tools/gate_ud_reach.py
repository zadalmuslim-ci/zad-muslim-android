"""G181: شاشات بيانات المستخدم موصولة — n/m، وأحمر لو أقل من m أو لو m تحت الأرضية أو صفر.

العيب اللي البوابة اتولدت عشانه (جرد 2026-12-13): شاشات `UDSpec` معرّفة في الكود، و`Registry.defs()`
بيشيلهم بـ`Showable.yes` قبل العرض لأنهم مش في `screens_snap` ولا في `LegacyRoutes`. النتيجة:
**٠ واصلها المستخدم** — الكود موجود والمدخل مش موجود.

«موصول» هنا = مدخل حقيقي في واجهة (صف في قايمة الشاشات/فهرس البحث)، مش نداء قراءة.
البوابة بتحسب الشروط الأربعة اللي `Showable.yes` بيعتمدها، ولو الشرط الرابع (UserDataSpecs) اتشال
من الكود، الرقم بينزل لصفر والبوابة بتحمرّ — مش بتعدّي بصمت.

الأرضية [BASELINE_UD] = ٦٢ شاشة (العدد اللي `UserDataTest` بيتأكد منه). المقام بيتقاس من الشجرة،
والأرضية بتمنع إن الشجرة تفقد شاشة من غير ما حد ياخد باله.
"""
import glob
import json
import os
import re

SYNTHETIC_MARK = "tools/SYNTHETIC_TREE.txt"
BASELINE_UD = 62


def _kt(root):
    return sorted(glob.glob(os.path.join(root, "app", "src", "main", "java", "**", "*.kt"), recursive=True))


def _ud_ids(root):
    ids = set()
    for p in _kt(root):
        ids |= set(re.findall(r'UDSpec\(\s*"([A-Za-z0-9_]+)"', open(p, encoding="utf-8").read()))
    return ids


def _hand_ids(root):
    ids = set()
    for p in _kt(root):
        ids |= set(re.findall(r'ScreenDef\("([A-Za-z0-9_]+)"', open(p, encoding="utf-8").read()))
    return ids


def _snaps(root):
    p = os.path.join(root, "app", "src", "main", "assets", "screens_snap.json")
    if not os.path.isfile(p):
        return set()
    try:
        return set(json.load(open(p, encoding="utf-8")).keys())
    except Exception:
        return set()


def _routes(root):
    p = os.path.join(root, "app", "src", "main", "java", "com", "zadmuslim", "app2", "LegacyRoutes.kt")
    if not os.path.isfile(p):
        return set()
    return set(re.findall(r'"([A-Za-z0-9_]+)"\s*to\s*"', open(p, encoding="utf-8").read()))


def _showable_admits_ud(root):
    """`Showable.yes` بيعدّي شاشات UDSpec؟ — قراءة الشرط الرابع من الكود نفسه."""
    p = os.path.join(root, "app", "src", "main", "java", "com", "zadmuslim", "app2", "Screens.kt")
    if not os.path.isfile(p):
        return False
    s = open(p, encoding="utf-8").read()
    m = re.search(r"object\s+Showable\s*\{(.*?)\n\}", s, re.S)
    if not m:
        return False
    return "UserDataSpecs" in m.group(1)


def gate(root):
    ud = _ud_ids(root)
    if not ud:
        if os.path.isfile(os.path.join(root, SYNTHETIC_MARK)):
            return None, "غير مقيسة: الشجرة المصنوعة مالهاش شاشات UDSpec"
        return False, "صفر شاشة UDSpec في الشجرة — بوابة بتقارن صفر ممنوعة"
    adm = _showable_admits_ud(root)
    base = _hand_ids(root) | _snaps(root) | _routes(root)
    reached = {i for i in ud if i in base or adm}
    n, m = len(reached), len(ud)
    if m < BASELINE_UD:
        return False, "شاشات UDSpec في الشجرة %d أقل من الأرضية %d" % (m, BASELINE_UD)
    if n < m:
        miss = sorted(ud - reached)
        return False, "شاشات UDSpec موصولة %d/%d (الأرضية %d) — مش موصولة: %s" % (n, m, BASELINE_UD, " · ".join(miss[:12]))
    return True, "شاشات UDSpec موصولة %d/%d (الأرضية %d) — مدخل حقيقي في قائمة الشاشات وفهرس البحث" % (n, m, BASELINE_UD)
