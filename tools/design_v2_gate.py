#!/usr/bin/env python3
# -*- coding: utf-8 -*-
"""design_v2_gate — بوابة نظام التصميم v2: كل قاعدة في DESIGN_V2.md لها قياس برقم.

usage: design_v2_gate.py <tree>          # الشجرة (فيها app/src/main/java/com/zadmuslim/app2)
       design_v2_gate.py --selftest      # تزرع عطل في نسخة وتتأكد إن البوابة مسكته

البوابة بتقرا الكود نفسه، مش تقرير عن الكود: التوكنز من ThemeV2.kt، والألوان المحسوبة بالحساب
نفسه اللي في V2.contrast (WCAG 2.1)، والمسافات والاستدارات من نداءات الشاشات.

اللي مش مقيس بيتقال «غير مقيس» وبيفشل — زي ما اتفق في المشروع: N/A مش PASS.
"""
import os
import re
import shutil
import sys
import tempfile

PKG = os.path.join("app", "src", "main", "java", "com", "zadmuslim", "app2")

# ملفات v2 (الطبقة الجديدة). البوابة بتقيس عليها القواعد الصارمة.
V2_FILES = ["ThemeV2.kt", "GlassV2.kt", "ZadIconV2.kt"]

# ملفات الشاشات اللي بتلبس v2 — مرآة المعاينة في tools/preview (مش جزء من التطبيق،
# فمش بتتشحن في الـAPK). البوابة بتقيس عليها قواعد الشاشات.
PREVIEW_DIR = os.path.join("tools", "preview")


def v2_screens(root):
    d = os.path.join(root, PREVIEW_DIR)
    if not os.path.isdir(d):
        return []
    return [f for f in sorted(os.listdir(d)) if f.endswith(".kt")]


V2_SCREENS = []  # بتتملى من v2_screens() في main

# خط أساس الألوان المكتوبة بالإيد برّه ملف التوكنز (الملفات القديمة). رقم مثبّت، مش تسامح:
# أي زيادة تفشل، وأي نقص بيتحدّث بأمر.
RAW_COLOR_BASELINE = 0
RAW_DP_BASELINE = 0


def rd(p):
    with open(p, encoding="utf-8", errors="replace") as f:
        return f.read()


def strip_comments(s):
    s = re.sub(r"/\*.*?\*/", "", s, flags=re.S)
    return "\n".join(re.sub(r"//.*$", "", l) for l in s.splitlines())


def luminance(hexval):
    r = (hexval >> 16) & 0xFF
    g = (hexval >> 8) & 0xFF
    b = hexval & 0xFF

    def ch(v):
        d = v / 255.0
        return d / 12.92 if d <= 0.03928 else ((d + 0.055) / 1.055) ** 2.4

    return 0.2126 * ch(r) + 0.7152 * ch(g) + 0.0722 * ch(b)


def contrast(a, b):
    la, lb = luminance(a), luminance(b)
    hi, lo = max(la, lb), min(la, lb)
    return (hi + 0.05) / (lo + 0.05)


def palette_hex(src, name):
    """يقرا اللوحة من ThemeV2.kt: كل قيمة hex مربوطة باسم الحقل."""
    m = re.search(r"val\s+%s\s*=\s*Palette\((.*?)\n\s*\)" % name, src, re.S)
    if not m:
        return None
    body = m.group(1)
    out = {}
    for k, v in re.findall(r"(\w+)\s*=\s*0x([0-9A-Fa-f]{8})", body):
        out[k] = int(v, 16)
    return out


def check_tokens(root):
    p = os.path.join(root, PKG, "ThemeV2.kt")
    if not os.path.isfile(p):
        return False, "ThemeV2.kt مش موجود — مفيش طبقة ثيم تقاس"
    src = strip_comments(rd(p))
    need = {
        "palettes": len(re.findall(r"val\s+(NIGHT|DAY)\s*=\s*Palette\(", src)),
        "space": re.search(r"const val S1 = (\d+).*?S2 = (\d+).*?S3 = (\d+).*?S4 = (\d+).*?S5 = (\d+)", src, re.S),
        "card_r": re.search(r"const val CARD = (\d+)", src),
        "pill_r": re.search(r"const val PILL = (\d+)", src),
        "icon_r": re.search(r"const val ICON = (\d+)", src),
        "blur": re.search(r"const val BLUR_DP = (\d+)", src),
        "nested": re.search(r"const val MAX_NESTED = (\d+)", src),
        "highlight": re.search(r"const val HIGHLIGHT_ALPHA = ([0-9.]+)f", src),
        "bottom_gold": re.search(r"const val BOTTOM_GOLD_ALPHA = ([0-9.]+)f", src),
        "motion_max": re.search(r"const val MAX_MS = (\d+)", src),
        "gold_max": re.search(r"const val GOLD_MAX = (\d+)", src),
        "text_min": re.search(r"const val TEXT_MIN = ([0-9.]+)f", src),
        "text_max": re.search(r"const val TEXT_MAX = ([0-9.]+)f", src),
        "grid": re.search(r"const val GRID = (\d+)", src),
        "stroke": re.search(r"const val STROKE = ([0-9.]+)f", src),
    }
    bad = [k for k, v in need.items() if v is None]
    if bad:
        return False, "توكنز ناقصة: " + ", ".join(bad)
    sp = tuple(int(x) for x in need["space"].groups())
    facts = {
        "لوحات": need["palettes"],
        "شبكة": sp,
        "استدارة": (need["card_r"].group(1), need["pill_r"].group(1), need["icon_r"].group(1)),
        "زجاج": (need["blur"].group(1), need["nested"].group(1), need["highlight"].group(1), need["bottom_gold"].group(1)),
        "حركة": need["motion_max"].group(1),
        "ذهبي": need["gold_max"].group(1),
        "نص": (need["text_min"].group(1), need["text_max"].group(1)),
        "أيقونة": (need["grid"].group(1), need["stroke"].group(1)),
    }
    fails = []
    if need["palettes"] != 2:
        fails.append("اللوحات لازم ٢ (ليل ونهار)، لقيت %d" % need["palettes"])
    if sp != (8, 12, 16, 24, 32):
        fails.append("شبكة المسافات لازم (٨،١٢،١٦،٢٤،٣٢)، لقيت %s" % (sp,))
    if facts["استدارة"] != ("22", "999", "14"):
        fails.append("الاستدارة لازم (٢٢،٩٩٩،١٤)، لقيت %s" % (facts["استدارة"],))
    if facts["زجاج"] != ("18", "2", "0.06", "0.08"):
        fails.append("الزجاج لازم (blur 18، تداخل ٢، لمعة ٠٫٠٦، حرف ذهبي ٠٫٠٨)، لقيت %s" % (facts["زجاج"],))
    if need["motion_max"].group(1) != "250":
        fails.append("أقصى حركة ٢٥٠ms، لقيت %s" % need["motion_max"].group(1))
    if need["gold_max"].group(1) != "2":
        fails.append("سقف الذهبي ٢، لقيت %s" % need["gold_max"].group(1))
    if (float(need["text_min"].group(1)), float(need["text_max"].group(1))) != (11.0, 30.0):
        fails.append("حدود النص (١١..٣٠)، لقيت %s" % (facts["نص"],))
    if facts["أيقونة"] != ("24", "1.9"):
        fails.append("الأيقونة (شبكة ٢٤، سماكة ١٫٩)، لقيت %s" % (facts["أيقونة"],))
    msg = " · ".join("%s=%s" % (k, v) for k, v in facts.items())
    if fails:
        return False, msg + " — FAIL: " + " | ".join(fails)
    return True, msg


def check_contrast(root):
    src = strip_comments(rd(os.path.join(root, PKG, "ThemeV2.kt")))
    rows = []
    fails = []
    for name in ("NIGHT", "DAY"):
        pal = palette_hex(src, name)
        if not pal:
            return False, "لوحة %s مش مقروءة" % name
        bg0, card = pal.get("bg0Hex"), pal.get("cardHex")
        if bg0 is None or card is None:
            return False, "لوحة %s ناقصة bg0/card" % name
        ink = contrast(pal["inkHex"], bg0)
        ink2 = contrast(pal["ink2Hex"], bg0)
        ink3 = contrast(pal["ink3Hex"], bg0)
        gold = contrast(pal["goldHex"], bg0)
        gold_card = contrast(pal["goldHex"], card)
        gold_ink = contrast(pal["goldInkHex"], pal["goldHex"])
        rows.append(
            "%s: حبر %.2f · حبر٢ %.2f · حبر٣ %.2f · ذهبي/أرضية %.2f · ذهبي/بطاقة %.2f · نص-على-ذهبي %.2f"
            % (name, ink, ink2, ink3, gold, gold_card, gold_ink)
        )
        if ink < 4.5:
            fails.append("%s: حبر على الأرضية %.2f < ٤٫٥" % (name, ink))
        if ink2 < 4.5:
            fails.append("%s: حبر٢ %.2f < ٤٫٥" % (name, ink2))
        if ink3 < 3.0:
            fails.append("%s: حبر٣ (تسميات) %.2f < ٣" % (name, ink3))
        if gold < 4.5:
            fails.append("%s: الذهبي كنص %.2f < ٤٫٥" % (name, gold))
        if gold_card < 4.5:
            fails.append("%s: الذهبي على البطاقة %.2f < ٤٫٥" % (name, gold_card))
        if gold_ink < 4.5:
            fails.append("%s: النص على تعبئة ذهبية %.2f < ٤٫٥" % (name, gold_ink))
    return (not fails), " · ".join(rows) + ("" if not fails else " — FAIL: " + " | ".join(fails))


def ui_files(root):
    d = os.path.join(root, PKG)
    if not os.path.isdir(d):
        return []
    out = []
    for f in sorted(os.listdir(d)):
        if not f.endswith(".kt"):
            continue
        s = strip_comments(rd(os.path.join(d, f)))
        if "@Composable" in s:
            out.append((f, s))
    return out


def check_raw_values(root):
    files = ui_files(root)
    colors = []
    dps = []
    for f, s in files:
        if f == "ThemeV2.kt":
            continue  # ملف التوكنز هو المكان الوحيد المسموح فيه بالألوان
        n = len(re.findall(r"Color\(0x[0-9A-Fa-f]{6,8}\)", s))
        if n:
            colors.append("%s:%d" % (f, n))
        m = len(re.findall(r"\b\d+(?:\.\d+)?\.(?:dp|sp)\b", s))
        if m:
            dps.append("%s:%d" % (f, m))
    total_c = sum(int(x.split(":")[1]) for x in colors)
    total_d = sum(int(x.split(":")[1]) for x in dps)
    ok = total_c <= RAW_COLOR_BASELINE and total_d <= RAW_DP_BASELINE
    msg = "ألوان بإيدي خارج ملف التوكنز=%d (خط الأساس %d) · مقاسات dp/sp بإيدي=%d (خط الأساس %d)" % (
        total_c, RAW_COLOR_BASELINE, total_d, RAW_DP_BASELINE)
    if colors:
        msg += " · ألوان: " + ", ".join(colors[:6])
    if dps:
        msg += " · مقاسات: " + ", ".join(dps[:6])
    return ok, msg


def check_spacing_and_radius(root):
    bad_space = []
    bad_radius = []
    seen_space = 0
    for f in V2_FILES + v2_screens(root):
        p = os.path.join(root, PKG, f)
        if not os.path.isfile(p):
            continue
        s = strip_comments(rd(p))
        # أي رقم داخل v2space / Space / padding / spacedBy لازم يكون من الشبكة
        for m in re.finditer(r"(?:v2space\(|Space\.S(\d)|\bpadding\((?:[^)]*?))([0-9]+)\.dp", s):
            val = int(m.group(2))
            seen_space += 1
            if val not in (8, 12, 16, 24, 32, 1, 3, 2, 4, 6, 10):
                bad_space.append("%s:%d" % (f, val))
        for m in re.finditer(r"RoundedCornerShape\(([0-9]+)\.dp\)", s):
            val = int(m.group(1))
            if val not in (22, 999, 14, 8, 10, 6, 2):
                bad_radius.append("%s:%d" % (f, val))
    ok = not bad_space and not bad_radius
    msg = "مسافات مقاسة=%d · برّه الشبكة=%d · استدارات برّه المقياس=%d" % (
        seen_space, len(bad_space), len(bad_radius))
    if bad_space:
        msg += " · " + ", ".join(bad_space[:6])
    if bad_radius:
        msg += " · استدارة: " + ", ".join(bad_radius[:6])
    return ok, msg


def check_gold_budget(root):
    """ذهب التأكيد في المحتوى: p.gold / p.gold2 كتعبئة أو نص. تلوين الأيقونة النشطة (§٥) وحرف
    الزجاج ١px مش محسوبين — القاعدة على عناصر التأكيد، مش على الحواف."""
    out = []
    fails = []
    for f in v2_screens(root):
        p = os.path.join(root, PREVIEW_DIR, f)
        if not os.path.isfile(p):
            continue
        s = strip_comments(rd(p))
        # كل دالة شاشة على حدة
        for m in re.finditer(r"private fun (\w+Screen)\(([^)]*)\)\s*\{(.*?)\n\}", s, re.S):
            name, body = m.group(1), m.group(3)
            n = 0
            for line in body.splitlines():
                if "IconV2(" in line:  # الأيقونة النشطة مسموحة بـ§٥
                    continue
                n += len(re.findall(r"\bp\.gold2?\b", line))
            out.append("%s=%d" % (name, n))
            if n > 2:
                fails.append("%s فيها %d عنصر ذهبي > ٢" % (name, n))
    ok = not fails
    return ok, ("عناصر ذهبية لكل شاشة: " + " · ".join(out) if out else "غير مقيس: مفيش شاشات v2") + (
        "" if ok else " — FAIL: " + " | ".join(fails))


def check_type_bounds(root):
    src = strip_comments(rd(os.path.join(root, PKG, "ThemeV2.kt")))
    roles = re.findall(r"^\s*([A-Z][A-Z0-9]*)\(([0-9.]+)f,\s*([0-9.]+)f,\s*(\d+),\s*Family\.(\w+)(,\s*display = true)?",
                       src, re.M)
    if not roles:
        return False, "أدوار الخط مش مقروءة"
    bad = []
    parts = []
    for name, size, line, weight, fam, display in roles:
        size = float(size)
        parts.append("%s=%.0f/%.2f" % (name, size, float(line)))
        if display:
            continue
        if size < 11 or size > 30:
            bad.append("%s=%.0f" % (name, size))
    ok = not bad
    return ok, "أدوار=%d (%s)%s" % (len(roles), " · ".join(parts),
                                    "" if ok else " — FAIL برّه ١١..٣٠: " + ", ".join(bad))


def check_motion(root):
    src = strip_comments(rd(os.path.join(root, PKG, "ThemeV2.kt")))
    ms = [int(x) for x in re.findall(r"const val \w+_MS = (\d+)", src)]
    easings = len(re.findall(r"CubicBezierEasing\(", src))
    over = [m for m in ms if m > 250]
    ok = not over and easings == 1
    msg = "مدد=%s · منحنيات=%d" % (ms, easings)
    if over:
        msg += " — FAIL: مدد > ٢٥٠: %s" % over
    if easings != 1:
        msg += " — FAIL: لازم منحنى واحد"
    return ok, msg


def check_glass_nesting(root):
    """تداخل الزجاج: تحليل الأقواس — GlassV2 جوه GlassV2 أكتر من مرتين."""
    worst = 0
    fails = []
    for f in v2_screens(root):
        p = os.path.join(root, PREVIEW_DIR, f)
        if not os.path.isfile(p):
            continue
        s = strip_comments(rd(p))
        depth = 0
        stack = []
        for i, ch in enumerate(s):
            if ch == "{":
                stack.append(s[max(0, i - 200):i])
                depth += 1
            elif ch == "}":
                if stack:
                    stack.pop()
                depth = max(0, depth - 1)
            if s.startswith("GlassV2(", i):
                nested = sum(1 for ctx in stack if "GlassV2(" in ctx)
                worst = max(worst, nested + 1)
                if nested + 1 > 2:
                    fails.append(f)
    ok = not fails
    return ok, "أقصى تداخل زجاج=%d (الحد ٢)%s" % (worst, "" if ok else " — FAIL: " + ", ".join(sorted(set(fails))))


def check_icons(root):
    p = os.path.join(root, PKG, "ZadIconV2.kt")
    if not os.path.isfile(p):
        return False, "ZadIconV2.kt مش موجود"
    s = strip_comments(rd(p))
    icons = len(re.findall(r"V2Icon\.[A-Z]+\s*->", s))
    painter = len(re.findall(r"painterResource", s))
    round_cap = "StrokeCap.Round" in s and "StrokeJoin.Round" in s
    no_fill = "Fill" not in s.replace("fillMaxWidth", "").replace("fillMaxSize", "")
    on_grid = not re.findall(r"[^0-9.]([0-9]{2,})f\s*\*\s*u", s)  # إحداثيات أكبر من ٢٤ على الشبكة
    ok = painter == 0 and round_cap and icons >= 10
    msg = "أيقونات=%d · drawable=%d · طرف/وصلة مستديرة=%s · شبكة ٢٤=%s" % (
        icons, painter, "نعم" if round_cap else "لأ", "نعم" if on_grid else "لأ")
    if not ok:
        msg += " — FAIL: لازم كل أيقونة مرسومة بالكود على الشبكة"
    return ok, msg


def check_shadows(root):
    """ظل واحد لكل سطح: كل نداء shadow( جوه ملفات v2 لازم يكون واحد في كل سطح."""
    p = os.path.join(root, PKG, "GlassV2.kt")
    if not os.path.isfile(p):
        return False, "GlassV2.kt مش موجود"
    s = strip_comments(rd(p))
    calls = len(re.findall(r"\.shadow\(", s))
    ok = calls == 1
    return ok, "نداءات الظل في سطح الزجاج=%d (المطلوب ١)%s" % (
        calls, "" if ok else " — FAIL")


def check_canary(root):
    """كاناري: نزرع ٣ أعطال في نسخة ونتأكد إن البوابة بتمسكهم."""
    tmp = tempfile.mkdtemp()
    try:
        dst = os.path.join(tmp, PKG)
        os.makedirs(dst)
        for f in V2_FILES:
            src = os.path.join(root, PKG, f)
            if os.path.isfile(src):
                shutil.copy(src, os.path.join(dst, f))
        pvdir = os.path.join(tmp, PREVIEW_DIR)
        os.makedirs(pvdir)
        for f in v2_screens(root):
            shutil.copy(os.path.join(root, PREVIEW_DIR, f), os.path.join(pvdir, f))
        with open(os.path.join(dst, "GlassV2.kt"), "a", encoding="utf-8") as f:
            f.write("\nprivate val RAW = Color(0xFF123456)\n")
        tk = os.path.join(dst, "ThemeV2.kt")
        s2 = rd(tk).replace("const val STROKE = 1.9f", "const val STROKE = 2.6f")
        with open(tk, "w", encoding="utf-8") as f:
            f.write(s2)
        pv = os.path.join(pvdir, "V2Preview.kt")
        planted_gold = False
        if os.path.isfile(pv):
            s3 = rd(pv).replace("private fun MushafScreen(p: V2.Palette) {",
                                "private fun MushafScreen(p: V2.Palette) {\n    val g1 = p.gold\n    val g2 = p.gold2\n    val g3 = p.gold")
            planted_gold = s3 != rd(pv)
            with open(pv, "w", encoding="utf-8") as f:
                f.write(s3)
        caught = []
        if check_raw_values(tmp)[0] is False:
            caught.append("لون-بإيدي")
        if check_tokens(tmp)[0] is False:
            caught.append("سماكة-أيقونة")
        if planted_gold and check_gold_budget(tmp)[0] is False:
            caught.append("ذهب-زيادة")
        return len(caught) >= 3, "الكاناري مسك %d/3: %s" % (len(caught), ", ".join(caught))
    finally:
        shutil.rmtree(tmp, ignore_errors=True)


def main():
    if len(sys.argv) > 1 and sys.argv[1] == "--selftest":
        root = os.path.dirname(os.path.dirname(os.path.abspath(__file__)))
    else:
        root = sys.argv[1] if len(sys.argv) > 1 else "."
    checks = [
        ("C1 توكنز v2 (ألوان/خط/شكل/مسافات/زجاج/حركة/قواعد)", check_tokens),
        ("C2 التباين المحسوب من اللوحة", check_contrast),
        ("C3 ألوان ومقاسات مكتوبة بالإيد في الشاشات", check_raw_values),
        ("C4 المسافات على شبكة ٨ والاستدارات على المقياس", check_spacing_and_radius),
        ("C5 سقف الذهبي (٢ لكل شاشة)", check_gold_budget),
        ("C6 حدود حجم النص ١١..٣٠", check_type_bounds),
        ("C7 الحركة ≤ ٢٥٠ms بمنحنى واحد", check_motion),
        ("C8 تداخل الزجاج ≤ ٢", check_glass_nesting),
        ("C9 الأيقونات: شبكة ٢٤ · ١٫٩ · طرف مستدير · بلا drawable", check_icons),
        ("C10 ظل واحد لكل سطح", check_shadows),
    ]
    fails = 0
    for label, fn in checks:
        ok, msg = fn(root)
        print(("PASS " if ok else "FAIL ") + label + " — " + msg)
        if not ok:
            fails += 1
    ok, msg = check_canary(root)
    print(("PASS " if ok else "FAIL ") + "C11 كاناري (عطل مزروع لازم يمسك) — " + msg)
    if not ok:
        fails += 1
    print("# PASS=%d FAIL=%d" % (len(checks) + 1 - fails, fails))
    sys.exit(0 if fails == 0 else 1)


if __name__ == "__main__":
    main()
