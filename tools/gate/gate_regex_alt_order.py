#!/usr/bin/env python3
# -*- coding: utf-8 -*-
"""G442 — ترتيب بدائل الـregex: الأطول الأول.

**العيب اللي البوابة بتمنعه:** `(?:minHeightDp|tileMinHeightDp)` — البديل الأقصر بياخد الحالة قبل ما
الأطول يتجرّب، فالمطابقة تنتهي عند الحد الأقصر والباقي يفضل نص. نفس العيب في `apple_limits.py`:
`minHeightDp` كان بعد `tileMinHeightDp` في التوكنز، و`sizeIn` قبل `defaultMinSize` في الـalternation.
النتيجة مش خطأ صريح — النتيجة **حارس بيتحسب غلط**، وده أخطر.

**القاعدة:** أي مجموعة بدائل في نص regex داخل `tools/apple_limits.py`: ممنوع بديل يكون **جزءًا من**
بديل لاحق. الجزء = substring (أقوى من البادئة، ويغطّي `minHeightDp` جوه `tileMinHeightDp`).

**النطاق:** الملف اللي أنا مسؤوله. الملفات التانية مسؤولية أصحابها؛ البوابة ما تحمرّش عليهم.

الاستخدام:
  python3 tools/gate/gate_regex_alt_order.py --tree .
  python3 tools/gate/gate_regex_alt_order.py --tree . --selftest
"""
import argparse
import pathlib
import re
import shutil
import sys
import tempfile

TARGET = "tools/apple_limits.py"
# شجرة السيلفتست المصنوعة مفيهاش ملفات الأدوات (فيها `tools/SYNTHETIC_TREE.txt`) ⇒ NA مسموحة هناك.
# على شجرة حقيقية الملف موجود — وغيابه عيب، مش «غير مقيسة».
SYNTHETIC_MARK = "tools/SYNTHETIC_TREE.txt"
# نص حرفي بصيغة r"..." أو r'...' فيه بدائل
LITERAL = re.compile(r'r"([^"\n]*)"|r\'([^\'\n]*)\'')
GROUP = re.compile(r'\(\?:([^()]*)\)')


def branches(text):
    """بدائل كل مجموعة `(?:...)` في النص."""
    out = []
    for m in GROUP.finditer(text):
        out.append([b for b in m.group(1).split("|") if b])
    return out


def shadowed(alts):
    """[(الأقصر, الأطول)] — بديل أقصر جاي قبل بديل أطول.

    القاعدة اللي طلبها التدقيق: **الأطول الأول**. البديل الأقصر اللي بيحصل جوه الأطول
    (`minHeightDp` جوه `tileMinHeightDp` · `clickable` جوه `zadClickable`) بياكل الحالة لو اتجرّب
    قبله، والترتيب جزء من المعنى مش شكل. المقارنة **بلا حساسية للحالة**.
    """
    bad = []
    for i, a in enumerate(alts):
        for b in alts[i + 1:]:
            if not a or not b or a == b:
                continue
            # العطل الحقيقي = **بادئة**: `TOUCH` قبل `TOUCH_TARGET_DP` بيمنع الأطول إنه يتطابق أبدًا.
            # وصنفه الأوسع = بديل بيحصل جوه بديل لاحق (`clickable` جوه `zadClickable`) — التدقيق
            # بيرفعه، وسدّه مجاني. ترتيب الطول لوحده مش عيب مطابقة، ومش بندخل فيه.
            if b.startswith(a) or a.lower() in b.lower():
                bad.append((a, b))
    return bad


def check(tree):
    p = pathlib.Path(tree) / TARGET
    if not p.is_file():
        if (pathlib.Path(tree) / SYNTHETIC_MARK).is_file():
            return None
        raise FileNotFoundError(TARGET)
    text = p.read_text(encoding="utf-8", errors="replace")
    out = []
    for m in LITERAL.finditer(text):
        lit = m.group(1) if m.group(1) is not None else m.group(2)
        for alts in branches(lit):
            for a, b in shadowed(alts):
                out.append("%s:%d «%s» جوه «%s»" % (TARGET, text.count("\n", 0, m.start()) + 1, a, b))
    # التوكنز المرتّبة في وقت التشغيل: نفس القاعدة على المجموعة
    tok = re.search(r'MIN_TOKENS\s*=\s*\(([^)]*)\)', text, flags=re.S)
    if tok:
        names = re.findall(r'"([^"]+)"', tok.group(1))
        for a, b in shadowed(names):
            out.append("%s MIN_TOKENS «%s» جوه «%s»" % (TARGET, a, b))
    return out


def verdict(tree):
    try:
        bad = check(tree)
    except FileNotFoundError:
        return False, ["الملف مش موجود على شجرة حقيقية: " + TARGET]
    if bad is None:
        return None, ["شجرة مصنوعة: " + TARGET + " مش موجود"]
    return (not bad), bad


# ==== تسجيل تلقائي في tools/gates.py ====
# مش بنلمس `gates.py` بالباتش: أي إدخال فوق `if __name__` بيتعارض مع باتشات تانية بتضيف في نفس
# المكان (باتش الترقيم بتاعي نفسه). المُحمِّل `_auto_register_gate_modules` في `gates.py` بيدوّر على
# `AUTO_REGISTER` في `tools/gate/gate_*.py` وبيسجّل قبل نقطة الدخول — فـG108 ساكت والدمج نظيف.
AUTO_REGISTER = True
GATE_ID = "G442"
NAME = "بدائل regex في apple_limits: مفيش بديل بياكل حالة بديل أطول"
CANARY = ("__files__", [
    ("tools/apple_limits.py",
     'MIN_TOKENS = ("TOUCH", "TOUCH_TARGET_DP")\n'
     'CLICK = re.compile(r"\\.(?:clickable|zadClickable)\\(")\n'),
])


def gate(root):
    """(ok, detail) لـgates.py — وNone معناها غير مقيسة، مش نجاح."""
    ok, bad = verdict(root)
    if ok is None:
        return None, bad[0] if bad else ("غير مقيسة: " + TARGET)
    if ok:
        return True, "shadowed_alternatives=0"
    return False, "; ".join(bad[:6])


def selftest():
    """كانارين: بدائل معكوسة ⇒ تحمر · الأطول الأول ⇒ تعدّي."""
    tmp = pathlib.Path(tempfile.mkdtemp())
    try:
        f = tmp / TARGET
        f.parent.mkdir(parents=True)
        f.write_text('MIN_TOKENS = ("TOUCH", "TOUCH_TARGET_DP")\nR = r"(?:sizeIn|defaultMinSize)\\("\n', encoding="utf-8")
        ok1, bad1 = verdict(tmp)
        caught = (ok1 is False) and len(bad1) >= 1
        f.write_text('MIN_TOKENS = ("TOUCH_TARGET_DP", "TOUCH")\nR = r"(?:defaultMinSize|heightIn)\\("\n', encoding="utf-8")
        ok2, bad2 = verdict(tmp)
        ordered_ok = (ok2 is True) and not bad2
        ok = caught and ordered_ok
        print("selftest: reversed_caught=%s ordered_passes=%s" % (caught, ordered_ok))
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
    print("shadowed_alternatives=%d" % len(bad))
    print("verdict=" + ("PASS" if ok else "FAIL"))
    return 0 if ok else 1


if __name__ == "__main__":
    sys.exit(main())
