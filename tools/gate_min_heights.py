#!/usr/bin/env python3
# -*- coding: utf-8 -*-
"""G172 — أرضية ٣٤: كل `heightIn(min = X)` إما رقم مقروء من مصدره (≥٣٤) أو «غير مقيس» بالاسم.

**قاعدة ٧٧ (قرار main 2026-12-12):** `heightIn(min = متغيّر)` مش قياس. السطر ده بيقول
«فيه حد أدنى» ومش بيقول كام — فبوابة بتعدّه نجاح بتطمّن على رقم مجهول.
القياس هنا رقم مقروء من مصدره:
  · حرفي: `heightIn(min = dpx(48f))`
  · توكن: `heightIn(min = dpx(DesignTokens.ROW_MIN_DP))` ⇒ الرقم من `DesignSpec.kt`
  · `const val` في نفس الملف: `heightIn(min = dpx(KMAP_MIN_H_DP))` ⇒ ١٨٠
  · جدول المسافات: `dpx(ZadIdentity.space(10))` ⇒ `DesignTokens.SPACE[10]`
  · `if (cond) A else B` ⇒ الأصغر من الاتنين لو الاتنين مقروءين
وأي تعبير تاني (متغيّر وقت التشغيل، معامل دالة، حساب من نص) بيتسجّل **«غير مقيس» بالاسم**:
الملف والسطر والتعبير. مش PASS ومش FAIL — عشان ما يتعدّش نجاح ولا يتقفل بذنب مش مثبت.
"""
import os
import re

# 2026-12-12 (قرار main): أرضيتين مش واحدة —
#   التفاعلي (اللي بيتضغط) ⇒ ٤٤ نقطة، نفس حد G87؛ تحت كده عيب حقيقي.
#   الحاوية (صف نص محتواه بيكبر فوق الأرضية) ⇒ ٣٤ نقطة معلوماتية: بتتطبع بالاسم، مش بتحمرّ.
TOUCH_FLOOR = 44.0
FLOOR = 34.0
SITE = re.compile(r"heightIn\s*\(\s*min\s*=")
# 2026-12-12 (قرار main): **هدف لمس ≠ حاوية نص**. الأرضية بتنطبق على اللي بيتضغط؛
# صف نص محتواه بيكبر فوق الأرضية مش هدف لمس، و34dp ثابتة عليه كانت بتقص النص عند ٢٠٠٪ خط.
PRESS = re.compile(r"\.(?:clickable|zadClickable|combinedClickable|toggleable)\s*[({]")
EXC = "tools/MIN_HEIGHT_EXCEPTIONS.tsv"


def _rd(p):
    try:
        return open(p, encoding="utf-8", errors="replace").read()
    except OSError:
        return ""


def _kt_files(root):
    out = []
    for base, _dirs, files in os.walk(os.path.join(root, "app", "src")):
        for f in files:
            if f.endswith(".kt"):
                out.append(os.path.join(base, f))
    return sorted(out)


def _consts(root):
    """const val من DesignSpec.kt: الاسم ⇒ الرقم. وجدول SPACE لو موجود."""
    vals, space = {}, []
    p = os.path.join(root, "app", "src", "main", "java", "com", "zadmuslim", "app2", "DesignSpec.kt")
    t = _rd(p)
    for m in re.finditer(r"const\s+val\s+([A-Z][A-Z0-9_]*)\s*(?::\s*\w+)?\s*=\s*(-?[0-9]+(?:\.[0-9]+)?)f?", t):
        try:
            vals[m.group(1)] = float(m.group(2))
        except ValueError:
            pass
    sm = re.search(r"val\s+SPACE\s*=\s*intArrayOf\(([^)]*)\)", t)
    if sm:
        for x in sm.group(1).split(","):
            x = x.strip()
            if x:
                try:
                    space.append(float(x))
                except ValueError:
                    space.append(None)
    return vals, space


def _file_consts(text):
    out = {}
    for m in re.finditer(r"const\s+val\s+([A-Za-z_][A-Za-z0-9_]*)\s*(?::\s*\w+)?\s*=\s*(-?[0-9]+(?:\.[0-9]+)?)f?", text):
        try:
            out[m.group(1)] = float(m.group(2))
        except ValueError:
            pass
    return out


def _strip_dpx(expr):
    e = expr.strip()
    while True:
        m = re.match(r"^dpx\s*\((.*)\)$", e, re.S)
        if not m:
            return e
        e = m.group(1).strip()


def _resolve(expr, tokens, space, fconsts):
    """الرقم اللي التعبير بيقول عليه، أو None لو مش مقروء من الشجرة."""
    e = _strip_dpx(expr)
    e = e.strip().rstrip(",")
    # `.toFloat()`/`.toInt()` بتغيّر النوع مش الرقم — بتتشال قبل القراءة
    e = re.sub(r"\.to(?:Float|Int|Double)\(\)\s*$", "", e).strip()
    if re.fullmatch(r"-?[0-9]+(?:\.[0-9]+)?f?", e):
        return float(e.rstrip("f"))
    m = re.fullmatch(r"DesignTokens\.([A-Za-z0-9_]+)", e)
    if m:
        return tokens.get(m.group(1))
    m = re.fullmatch(r"(?:ZadIdentity\.space|DesignTokens\.SPACE)\s*[\(\[]\s*([0-9]+)\s*[\)\]]", e)
    if m:
        i = int(m.group(1))
        if 0 <= i < len(space):
            return space[i]
        return None
    if re.fullmatch(r"[A-Za-z_][A-Za-z0-9_]*", e):
        return fconsts.get(e)
    m = re.match(r"^if\s*\((.*?)\)\s*(.+?)\s+else\s+(.+)$", e, re.S)
    if m:
        a = _resolve(m.group(2), tokens, space, fconsts)
        b = _resolve(m.group(3), tokens, space, fconsts)
        if a is not None and b is not None:
            return min(a, b)
    return None


def _arg(text, i):
    """التعبير اللي بعد `min =` لحد القوس المتوازن — مع مراعاة الأقواس جوه التعبير."""
    depth = 1
    j = i
    while j < len(text):
        c = text[j]
        if c == "(":
            depth += 1
        elif c == ")":
            depth -= 1
            if depth == 0:
                return text[i:j]
        j += 1
    return text[i:]


def _interactive(text, i):
    """الموضع تفاعلي لو سلسلة الموديفاير حواليه فيها نداء ضغط (clickable/zadClickable/…).
    النافذة: من آخر `}` قبله لحد أول `}` بعده — نفس حدود العبارة اللي الموديفاير بيتكتب فيها."""
    head = text[max(0, i - 1200):i]
    head = head.rsplit("}", 1)[-1]
    tail = text[i:i + 1200]
    tail = tail.split("}", 1)[0]
    return bool(PRESS.search(head + tail))


WRAP = re.compile(r"minimumInteractiveComponentSize\(\s*\)|zadClickable\b")


def _wrapped(text, i):
    """الموضع مغلَّف بحد أدنى للمس: `minimumInteractiveComponentSize()` أو `zadClickable`
    (اللي جسمها `sizeIn(min = TOUCH_TARGET_DP)` في ZadDesign.kt).

    2026-12-12 (قرار main): الأرضية الفعّالة = max(القيمة الخام, 48) لما الغلاف **بعد**
    `heightIn` في نفس السلسلة — لأن Compose بيطبّق القيد الأخير. والغلاف **قبل** `heightIn`
    مش بيعدّي: القيمة الخام هي الفعّالة. من غير القاعدة دي البوابة بتحمرّ على شجرة سليمة
    (WhereAmIScreen.kt كان ٣٤dp خام وجوه غلاف بيرفعها ٤٨).
    """
    head = text[max(0, i - 1200):i]
    head = head.rsplit("}", 1)[-1]
    tail = text[i:i + 1200]
    tail = tail.split("}", 1)[0]
    return bool(WRAP.search(head + tail))


def _exceptions(root):
    """(file, expr) ⇒ سبب. الاستثناء بالاسم والسبب؛ الصف بلا سبب بيحمرّ."""
    out, nope = {}, []
    p = os.path.join(root, EXC)
    if not os.path.isfile(p):
        return out, nope
    for ln in _rd(p).split("\n"):
        if not ln.strip() or ln.lstrip().startswith("#"):
            continue
        f = ln.split("\t")
        if len(f) < 3 or not f[2].strip():
            nope.append(ln.split("\t")[0] if f else "?")
            continue
        out[(f[0].strip(), f[1].strip())] = f[2].strip()
    return out, nope


def check(root):
    tokens, space = _consts(root)
    files = _kt_files(root)
    if not files:
        # 2026-12-13: N/A مش نجاح — غياب المدخل = MISSING = FAIL.
        return False, "MISSING: مفيش ملفات .kt — مفيش حاجة تتقاس"
    exc, exc_bad = _exceptions(root)
    measured, low, unmeasured, exempt, containers = [], [], [], [], []
    wrapped_ok = []
    used_exc = set()
    for p in files:
        t = _rd(p)
        if "heightIn(" not in t:
            continue
        fconsts = _file_consts(t)
        for m in SITE.finditer(t):
            expr = _arg(t, m.end())
            ln = t.count("\n", 0, m.start()) + 1
            name = "%s:%d" % (os.path.basename(p), ln)
            val = _resolve(expr, tokens, space, fconsts)
            flat = " ".join(expr.split())
            hot = _interactive(t, m.start())
            wrapped = _wrapped(t, m.start())
            key = (os.path.basename(p), flat)
            if val is not None and val < (TOUCH_FLOOR if hot else FLOOR):
                if key in exc:
                    used_exc.add(key)
                    exempt.append("%s = %.0f" % (name, val))
                elif not hot:
                    containers.append("%s = %.0f" % (name, val))
                elif wrapped:
                    wrapped_ok.append("%s = %.0f (فعّال ٤٨ بالغلاف)" % (name, val))
                else:
                    low.append("%s = %.0f < %.0f (تفاعلي)" % (name, val, TOUCH_FLOOR))
            elif val is None:
                if key in exc:
                    used_exc.add(key)
                    exempt.append("%s غير مقيس (استثناء)" % name)
                elif hot:
                    unmeasured.append("%s %s" % (name, flat[:60]))
                else:
                    containers.append("%s غير مقيس (حاوية)" % name)
            else:
                measured.append("%s = %.0f" % (name, val))
    total = len(measured) + len(low) + len(unmeasured) + len(exempt) + len(containers)
    if total == 0:
        # صفر موضع = مفيش حاجة تتقاس. N/A صريح، مش PASS — نفس قاعدة G99/G83.
        # 2026-12-13: N/A مش نجاح — غياب المدخل = MISSING = FAIL.
        return False, "MISSING: صفر موضع heightIn(min=…) في الشجرة — مفيش حاجة تتقاس"
    head = ("مواضع=%d · مقيس=%d · تحت_الأرضية=%d · غير_مقيس(تفاعلي)=%d · استثناء=%d · حاوية=%d"
            % (total, len(measured), len(low), len(unmeasured), len(exempt), len(containers)))
    stale = [("%s · %s" % k) for k in exc if k not in used_exc]
    if exc_bad:
        return False, head + " · استثناء بلا سبب مسجّل: " + " · ".join(exc_bad[:5])
    if low:
        return False, head + " · " + " · ".join(low[:6])
    if not measured:
        return False, head + " · ولا موضع مقيس — كله متغيّرات (قاعدة ٧٧)"
    if stale:
        head += " · استثناء لا يقابل موضع: " + " · ".join(stale[:3])
    msg = head + " · أصغر مقيس=%.0f" % min(float(x.rsplit("=", 1)[1]) for x in measured)
    if unmeasured:
        msg += " · غير_مقيس بالأسماء: " + " · ".join(unmeasured[:8])
        if len(unmeasured) > 8:
            msg += " · +%d" % (len(unmeasured) - 8)
    return True, msg
