#!/usr/bin/env python3
# -*- coding: utf-8 -*-
"""apple_limits — الحدود الرقمية التلاتة اللي اتفق عليها من نهج آبل، مقيسة على الشجرة.

  L1 اللمس    : ٤٤×٤٤ نقطة على الأقل، وكل مسار ضغط بياخد الحد من توكن، ومكانه بعد الـclickable
                في سلسلة الموديفاير (لو الحد قبل الـclickable، مساحة اللمس تفضل صغيرة).
  L2 التباين  : ٤٫٥:١ للنص الصغير، ٣٫٠ للنص الكبير، محسوبة على نفس لوحة الأدوار اللي الشاشات
                بترسم بيها (inkOn/muted/blend)، + قاعدة إن التمييز (primary) ما يتلوّنش بيه نص صغير.
  L3 الحركة   : ٢٠٠–٣٠٠ مللي لكل انتقال، بمنحنى واحد. الضغط والاهتزاز الحركي مش انتقال، فبندهم
                لوحده (≤ ١٥٠ مللي)، والتتابع ≤ ٨٠.

usage:
  apple_limits.py <tree>                 # يقيس ويطبع L1/L2/L3
  apple_limits.py <tree> --only L2       # فحص واحد
  apple_limits.py <tree> --inject L1     # يزرع عطل في نسخة مؤقتة ويشترط إن L1 تفشل
  apple_limits.py --selftest             # الشجرة النظيفة تعدّي، وكل عطل مزروع يتمسك
"""
import glob
import os
import re
import shutil
import sys
import tempfile

PKG = os.path.join("app", "src", "main", "java", "com", "zadmuslim", "app2")


def rd(p):
    with open(p, encoding="utf-8", errors="replace") as f:
        return f.read()


def code_only(t):
    t = re.sub(r"/\*.*?\*/", "", t, flags=re.S)
    return "\n".join(re.sub(r"//.*$", "", l) for l in t.splitlines())


def find(root, name):
    hits = [p for p in glob.glob(os.path.join(root, "**", name), recursive=True)
            if "/build/" not in p.replace("\\", "/")]
    return hits[0] if hits else None


def kt_files(root):
    out = []
    for p in glob.glob(os.path.join(root, "**", "*.kt"), recursive=True):
        q = p.replace("\\", "/")
        if "/build/" in q or "/src/test/" in q:
            continue
        out.append(p)
    return out


# ------------------------------------------------------------------ حساب اللون (WCAG 2.1)

def _chan(h, i):
    return int(h[i:i + 2], 16) / 255.0


def luminance(hexv):
    h = hexv.lstrip("#")
    if len(h) != 6:
        raise ValueError("لون مش سداسي: %r" % hexv)

    def f(c):
        return c / 12.92 if c <= 0.03928 else ((c + 0.055) / 1.055) ** 2.4
    return 0.2126 * f(_chan(h, 0)) + 0.7152 * f(_chan(h, 2)) + 0.0722 * f(_chan(h, 4))


def contrast(a, b):
    la, lb = luminance(a), luminance(b)
    hi, lo = max(la, lb), min(la, lb)
    return (hi + 0.05) / (lo + 0.05)


def mix(hexv, t, toward_black):
    h = hexv.lstrip("#")
    out = []
    for i in (0, 2, 4):
        v = int(h[i:i + 2], 16)
        target = 0 if toward_black else 255
        out.append(int(round(v + (target - v) * t)))
    return "#%02X%02X%02X" % tuple(out)


def blend(fg, alpha, bg):
    f, b = fg.lstrip("#"), bg.lstrip("#")
    out = []
    for i in (0, 2, 4):
        v = int(f[i:i + 2], 16) * alpha + int(b[i:i + 2], 16) * (1 - alpha)
        out.append(int(round(v)))
    return "#%02X%02X%02X" % tuple(out)


def ink_on(ink, ground, minimum):
    """نفس inkOn في Themes22.kt: اللون زي ما هو لو عدّى، وإلا أقرب درجة منه بتعدّي (بسكشن)."""
    if contrast(ink, ground) >= minimum:
        return ink
    toward_black = luminance(ground) > 0.5
    lo, hi = 0.0, 1.0
    for _ in range(24):
        mid = (lo + hi) / 2.0
        if contrast(mix(ink, mid, toward_black), ground) >= minimum:
            hi = mid
        else:
            lo = mid
    return mix(ink, hi, toward_black)


# ------------------------------------------------------------------ قراءة الشجرة

def tokens(root):
    p = find(root, "DesignSpec.kt")
    if not p:
        return None
    s = code_only(rd(p))
    out = {}

    def num(name, kind=float):
        m = re.search(r'\b%s\s*=\s*([\d.]+)' % name, s)
        return kind(m.group(1)) if m else None
    for n in ("TOUCH_TARGET_DP", "ROW_MIN_DP", "ROW_TWO_LINE_MIN_DP", "NAV_PILL_HEIGHT",
              "PRESS_DOWN_MS", "PRESS_RELEASE_MS", "PRESS_A_MS", "PRESS_B_MS", "PRESS_C_MS",
              "ENTER_A_MS", "ENTER_B_MS", "ENTER_C_MS", "SWITCH_A_MS", "SWITCH_B_MS", "SWITCH_C_MS",
              "STAGGER_A_MS", "STAGGER_B_MS", "STAGGER_C_MS", "STAGGER_STEP_MS",
              "DAY_OPEN_MS", "BOOK_OPEN_MS", "THEME_REVEAL_MS", "REDUCE_MOTION_MAX_MS",
              "INK_MIN_A", "INK_MIN_B", "INK_MIN_C", "RAISE_A_MIX", "RAISE_B_MIX", "RAISE_C_MIX",
              "MUTED_CAP_A", "MUTED_CAP_B", "MUTED_CAP_C",
              "MUTED_TARGET_A", "MUTED_TARGET_B", "MUTED_TARGET_C",
              "CONTRAST_TEXT_SMALL_MIN", "CONTRAST_LARGE_MIN",
              "MIN_TEXT_SP", "BIG_LABEL_SP", "BIG_HEADLINE_SP", "BIG_VALUE_SP", "BIG_TOUCH_DP"):
        v = num(n)
        if v is not None:
            out[n] = v
    return out or None


def themes(root):
    out = []
    for name in ("Themes22.kt", "Themes41.kt"):
        p = find(root, name)
        if not p:
            continue
        s = rd(p)
        for m in re.finditer(r'(?:Themes22\.)?Theme22\(', s):
            if re.search(r'(?:class|fun)\s+$', s[max(0, m.start() - 12):m.start()]):
                continue
            i = m.end()
            d, j = 1, i
            while j < len(s) and d:
                if s[j] == '(':
                    d += 1
                elif s[j] == ')':
                    d -= 1
                j += 1
            body = s[i:j - 1]
            pos = re.findall(r'"([^"]*)"', body)
            kv = dict(re.findall(r'(\w+)\s*=\s*"([^"]*)"', body))
            if len(pos) < 4:
                continue
            out.append(dict(name=pos[0], primary=pos[1], background=pos[2], surface=pos[3],
                            text=kv.get("text", "#141A18"),
                            bgTop=kv.get("bgTop", pos[2]), bgBottom=kv.get("bgBottom", pos[2])))
    seen, uniq = set(), []
    for t in out:
        if t["name"] in seen:
            continue
        seen.add(t["name"])
        uniq.append(t)
    return uniq


def motion(root):
    p = find(root, "ZadMotion.kt")
    if not p:
        return None
    s = code_only(rd(p))
    out = {}
    for m in re.finditer(r'const val (\w+)\s*=\s*([\d.]+)', s):
        out[m.group(1)] = float(m.group(2))
    for m in re.finditer(r'const val (\w+)\s*=\s*(\w+)', s):
        k, v = m.group(1), m.group(2)
        if k not in out and v in out:
            out[k] = out[v]
    out["_easing_defs"] = len(re.findall(r'EASING\s*=\s*CubicBezierEasing\(', s))
    return out or None


# ------------------------------------------------------------------ L1 اللمس

# 2026-12-13: البدائل مرتّبة **الأطول الأول** — البديل الأقصر اللي بيحصل جوه الأطول (زي
# `minHeightDp` جوه `tileMinHeightDp`) بياكل الحالة لو اتجرّب قبله. الترتيب جزء من المعنى، مش شكل.
MIN_TOKENS = ("ROW_TWO_LINE_MIN_DP", "TOUCH_TARGET_DP", "NAV_PILL_HEIGHT", "DOCK_HEIGHT_DP",
              "tileMinHeightDp", "minHeightDp", "ROW_MIN_DP")
PRIMITIVE_FILE = "ZadDesign.kt"
CLICK = re.compile(r'(?<!fun )\.(?:zadClickable|clickable)\(')


BODY_LIMIT = 800


def _body(t, i):
    """جسم `{...}` متوازن يبدأ من i — بدل نافذة ثابتة بتعمي البوابة على الأجسام الطويلة."""
    depth = 0
    j = i
    while j < len(t):
        c = t[j]
        if c == "{":
            depth += 1
        elif c == "}":
            depth -= 1
            if depth == 0:
                return t[i:j + 1]
        j += 1
    return t[i:]


def l1(root):
    tk = tokens(root)
    if not tk:
        return None, "DesignSpec.kt مش موجود — حد اللمس غير مقيس"
    touch = tk.get("TOUCH_TARGET_DP")
    rowmin = tk.get("ROW_MIN_DP")
    if touch is None:
        return False, "مفيش TOUCH_TARGET_DP في التوكنز"
    bad = []
    if touch < 44:
        bad.append("TOUCH_TARGET_DP=%d أقل من ٤٤" % touch)
    if rowmin is not None and rowmin < touch:
        bad.append("ROW_MIN_DP=%.0f أقل من حد اللمس %d" % (rowmin, touch))
    sites, guarded, bare, too_long = 0, 0, [], []
    seen_sites = set()   # نفس الموضع مايتعدّش مرتين — رقم منفوخ بيتعلم الناس تتخطاه
    for p in kt_files(root):
        t = code_only(rd(p))
        base = os.path.basename(p)
        if base == PRIMITIVE_FILE:
            # جوه zadClickable نفسه مفيش حد: الحد بيتحط عند النداء (٤ مواضع)، والبوابة بتقيسهم.
            continue
        for m in CLICK.finditer(t):
            if "fun " in t[max(0, m.start() - 30):m.start()]:
                continue
            _ln = t.count("\n", 0, m.start()) + 1
            _site = "%s:%d" % (base, _ln)
            if _site in seen_sites:
                continue
            seen_sites.add(_site)
            sites += 1
            # 2026-12-12: نافذة ٨٠٠ حرف كانت بتعمي البوابة على أي جسم أطول — زرار «اختبر
            # الإشعار» عدّى وهو فيه العيب. دلوقتي: الجسم المتوازن كامل، ولو عدّى الحد ⇒ يتبلّغ.
            tail = _body(t, m.end()) if t[m.end():m.end() + 1] == "{" else t[m.end():m.end() + BODY_LIMIT]
            if len(tail) > BODY_LIMIT:
                too_long.append(_site)
                continue
            hit = re.search(r'(?:defaultMinSize|heightIn|sizeIn)\([^;]{0,200}?(%s)' % "|".join(MIN_TOKENS),
                            tail, flags=re.S)
            if hit:
                guarded += 1
            else:
                bare.append(_site)
    # العدّاد بيتطبع دايمًا، حتى لو صفر: العمى المُعلن أحسن من العمى الصامت.
    _skip = "SKIPPED body_too_long=%d%s" % (len(too_long), (" (" + ", ".join(too_long[:5]) + ")") if too_long else "")
    if bare:
        bad.append("مسارات ضغط بلا توكن لمس بعد الـclickable: " + ", ".join(bare[:5]))
    if bad:
        return False, (" | ".join(bad)[:300] + " · " + _skip)
    if sites == 0:
        return None, "مفيش أي مسار ضغط في الشجرة — اللمس غير مقيس"

    return True, ("حد اللمس=%ddp · مسارات ضغط=%d · كلها بتاخد التوكن بعد الـclickable · %s"
                  % (touch, sites, _skip))


# ------------------------------------------------------------------ L2 التباين

SMALL_ROLES = ("CAPTION", "LABEL", "BODY")


def roles_for(t, tk):
    """نفس ZadIdentity.roles: الأرضية والاتجاهات التلاتة."""
    dirs = [("A", tk.get("INK_MIN_A", 7.0), tk.get("RAISE_A_MIX", 0.0),
             tk.get("MUTED_CAP_A", 0.70), tk.get("MUTED_TARGET_A", 4.5)),
            ("B", tk.get("INK_MIN_B", 10.0), tk.get("RAISE_B_MIX", 0.06),
             tk.get("MUTED_CAP_B", 0.84), tk.get("MUTED_TARGET_B", 7.0)),
            ("C", tk.get("INK_MIN_C", 8.0), tk.get("RAISE_C_MIX", 0.04),
             tk.get("MUTED_CAP_C", 0.80), tk.get("MUTED_TARGET_C", 5.5))]
    out = []
    for tag, ink_min, raise_mix, muted_cap, muted_target in dirs:
        surface = t["surface"]
        raised = surface if raise_mix <= 0 else blend("#FFFFFF", raise_mix, surface)
        ground = surface if contrast(t["text"], surface) <= contrast(t["text"], raised) else raised
        ink = ink_on(t["text"], ground, ink_min)
        primary = ink_on(t["primary"], ground, 3.0)
        primary_ink = ink_on(t["primary"], ground, 4.5)
        a = 0.30
        while a < muted_cap and contrast(blend(ink, a, ground), ground) < muted_target:
            a += 0.02
        a = muted_cap if a >= muted_cap else a
        out.append(dict(dir=tag, ground=ground, ink=ink, primary=primary, primary_ink=primary_ink,
                        muted=blend(ink, a, ground),
                        c_ink=contrast(ink, ground), c_primary=contrast(primary, ground),
                        c_primary_ink=contrast(primary_ink, ground),
                        c_muted=contrast(blend(ink, a, ground), ground)))
    return out


def big_clear_case(root, tk, th, small_min):
    """وضع «كبير وواضح»: أصغر خط في الوضع الكبير مقابل أصغر خط عادي · اللمس · تباين نصوص الوضع الكبير.

    الخلفية في الوضع الكبير هي `p.bg` والأزرار `p.surface` — يعني التباين نفسه بيتقاس على الأرضيتين
    دول لكل سمة، مش على «الوضع العادي» بس.
    """
    out = {"problems": [], "numbers": {}}
    src = None
    for p in kt_files(root):
        if p.endswith("BigClearMode.kt"):
            src = code_only(rd(p))
            break
    if src is None:
        out["problems"].append("BigClearMode.kt مش موجود — الوضع الكبير غير مقيس")
        return out
    big_label = tk.get("BIG_LABEL_SP")
    min_text = tk.get("MIN_TEXT_SP")
    big_touch = tk.get("BIG_TOUCH_DP")
    touch = tk.get("TOUCH_TARGET_DP")
    out["numbers"] = {"min_text_sp": min_text, "big_label_sp": big_label,
                      "touch_dp": touch, "big_touch_dp": big_touch}
    if not all((big_label, min_text, big_touch, touch)):
        out["problems"].append("توكنز الوضع الكبير ناقصة (BIG_LABEL_SP/BIG_TOUCH_DP/MIN_TEXT_SP/TOUCH_TARGET_DP)")
        return out
    if big_label < 2 * min_text:
        out["problems"].append("أصغر خط في الوضع الكبير %dsp مش ضعف العادي %dsp" % (big_label, min_text))
    if big_touch < 2 * touch:
        out["problems"].append("هدف اللمس في الوضع الكبير %ddp مش ضعف العادي %ddp" % (big_touch, touch))
    # كل نص في الشاشة لازم يمر على bigStyle (مفيش نمط عادي بيتسرّب)
    if "fun bigStyle(" not in src:
        out["problems"].append("bigStyle مش موجودة — نصوص الوضع الكبير مش موحّدة")
    # تباين نصوص الوضع الكبير: الحبر والخافت على bg وsurface لكل سمة
    worst = 99.0
    worst_at = ""
    for t in th:
        for ground_name, ground in (("bg", t["background"]), ("surface", t["surface"])):
            for role, ink, mn in (("نص", ink_on(t["text"], t["background"], small_min), small_min),
                                  ("نص خفيف", ink_on(t["text"], t["background"], 3.0), 3.0)):
                c = contrast(ink, ground)
                if c < worst:
                    worst, worst_at = c, "%s/%s/%s" % (t["name"], ground_name, role)
                if c < mn:
                    out["problems"].append("%s/%s/%s = %.2f < %.1f" % (t["name"], ground_name, role, c, mn))
    out["numbers"]["worst_big_contrast"] = round(worst, 2)
    out["numbers"]["worst_big_contrast_at"] = worst_at
    return out


def l2(root):
    tk = tokens(root)
    if not tk:
        return None, "DesignSpec.kt مش موجود — التباين غير مقيس"
    th = themes(root)
    if not th:
        return None, "مفيش لوحات سمات في الشجرة — التباين غير مقيس"
    small_min = tk.get("CONTRAST_TEXT_SMALL_MIN", 4.5)
    large_min = tk.get("CONTRAST_LARGE_MIN", 3.0)
    worst = {"ink": (99, ""), "muted": (99, ""), "primary": (99, ""), "primaryInk": (99, "")}
    bad = []
    for t in th:
        for r in roles_for(t, tk):
            for k, ck in (("ink", "c_ink"), ("muted", "c_muted"), ("primary", "c_primary"),
                          ("primaryInk", "c_primary_ink")):
                if r[ck] < worst[k][0]:
                    worst[k] = (r[ck], "%s/%s" % (t["name"], r["dir"]))
            if r["c_ink"] < small_min:
                bad.append("%s/%s: الحبر %.2f" % (t["name"], r["dir"], r["c_ink"]))
            if r["c_muted"] < small_min:
                bad.append("%s/%s: الحبر الباهت %.2f" % (t["name"], r["dir"], r["c_muted"]))
            if r["c_primary"] < large_min:
                bad.append("%s/%s: التمييز %.2f" % (t["name"], r["dir"], r["c_primary"]))
            if r["c_primary_ink"] < small_min:
                bad.append("%s/%s: حبر التمييز %.2f" % (t["name"], r["dir"], r["c_primary_ink"]))
    # قاعدة الكود: التمييز (٣٫٠:١) ما يتلوّنش بيه نص صغير؛ النص الصغير ياخد primaryInk
    leaked = []
    for p in kt_files(root):
        t = code_only(rd(p))
        for m in re.finditer(r'ZadType\((?:[^()]|\([^()]*\))*?\)', t, flags=re.S):
            call = m.group(0)
            role = re.search(r'Role\.(\w+)', call)
            if role and role.group(1) in SMALL_ROLES and re.search(r'p\.primary\b', call):
                leaked.append("%s:%d" % (os.path.basename(p), t.count("\n", 0, m.start()) + 1))
    if leaked:
        bad.append("نص صغير بلون التمييز (٣٫٠:١ بدل ٤٫٥): " + ", ".join(leaked[:5]))

    # 2026-12-13: الأرضيات اللي كانت بره القياس — `paper` (تدرّج أعلى الخلفية) و`gold` (تعبئة الشيبس
    # اللي النص بيقعد فوقها). الحبر بيتحسب على `background` بس، والاتنين مش هما. مقيس على الشجرة:
    # ٥ سمات بتكتب نص على الذهبي تحت ٤٫٥ (ليمون ٣٫٠١ · ربيع ٣٫٣٩ · يشم ٣٫٥١ · محيط ٤٫٠٠ · ليل ٤٫٤٦)،
    # والذهبي كنص على `surface` ٢٫٧٠ في ليمون. الحد للذهب هو حد النص العادي لأنه تعبئة نص.
    gold_min = tk.get("CONTRAST_TEXT_SMALL_MIN", 4.5)
    extra_worst = {"paper": (99, ""), "goldBg": (99, ""), "goldOnSurface": (99, "")}
    for t in th:
        paper = t.get("bgTop") or t["background"]
        gold = ink_on(t["primary"], t["background"], gold_min)
        ink = ink_on(t["text"], t["background"], small_min)
        muted = ink_on(t["text"], t["background"], large_min)
        c_paper = contrast(ink, paper)
        c_paper_muted = contrast(muted, paper)
        c_gold_bg = contrast(t["background"], gold)      # النص اللي بيترسم على التعبئة هو bg
        c_gold_on_surface = contrast(gold, t["surface"])  # الذهبي كنص/أيقونة
        for key, val in (("paper", min(c_paper, c_paper_muted)), ("goldBg", c_gold_bg),
                         ("goldOnSurface", c_gold_on_surface)):
            if val < extra_worst[key][0]:
                extra_worst[key] = (val, t["name"])
        if min(c_paper, c_paper_muted) < small_min:
            bad.append("%s: الحبر على الورق %.2f" % (t["name"], min(c_paper, c_paper_muted)))
        if c_gold_bg < gold_min:
            bad.append("%s: النص على تعبئة الذهبي %.2f" % (t["name"], c_gold_bg))
        if c_gold_on_surface < large_min:
            bad.append("%s: الذهبي كنص على السطح %.2f" % (t["name"], c_gold_on_surface))

    # ---- وضع «كبير وواضح»: نفس الشاشة بأرقام أكبر — النسبة واللمس والتباين في الوضع الكبير.
    big = big_clear_case(root, tk, th, small_min)
    if big.get("problems"):
        bad.extend(big["problems"])
    if bad:
        return False, " | ".join(bad[:4])[:300]
    if big.get("numbers"):
        bn = big["numbers"]
        extra_line = (" · ورق=%.2f ذهبي=%.2f ذهبي/سطح=%.2f · كبير: %ssp/%ssp · %sdp/%sdp · تباين=%.2f"
                               % (extra_worst["paper"][0], extra_worst["goldBg"][0],
                                  extra_worst["goldOnSurface"][0], bn.get("min_text_sp"),
                                  bn.get("big_label_sp"), bn.get("touch_dp"), bn.get("big_touch_dp"),
                                  bn.get("worst_big_contrast", 0.0)))
    return True, ("سمات=%d × ٣ اتجاهات · أسوأ حبر %.2f (%s) · باهت %.2f · تمييز %.2f · حبر التمييز %.2f%s"
                  % (len(th), worst["ink"][0], worst["ink"][1], worst["muted"][0],
                     worst["primary"][0], worst["primaryInk"][0],
                     extra_line if big.get("numbers") else ""))


# ------------------------------------------------------------------ L3 الحركة

TRANSITIONS = ("DUR_SLOW_MS", "ENTER_MS", "ENTER_A_MS", "ENTER_B_MS", "ENTER_C_MS",
               "SWITCH_A_MS", "SWITCH_B_MS", "SWITCH_C_MS",
               "DAY_OPEN_MS", "BOOK_OPEN_MS", "THEME_REVEAL_MS")
PRESSES = ("DUR_FAST_MS", "PRESS_DOWN_MS", "PRESS_RELEASE_MS", "PRESS_A_MS", "PRESS_B_MS", "PRESS_C_MS")
STAGGERS = ("STAGGER_MS", "STAGGER_STEP_MS", "STAGGER_A_MS", "STAGGER_B_MS", "STAGGER_C_MS")


def l3(root):
    tk = tokens(root)
    mo = motion(root)
    if not tk and not mo:
        return None, "مفيش توكنز حركة في الشجرة"
    vals = dict(tk or {})
    vals.update({k: v for k, v in (mo or {}).items() if not k.startswith("_")})
    bad = []
    seen = []
    for k in TRANSITIONS:
        if k in vals:
            seen.append("%s=%d" % (k, vals[k]))
            if not (200 <= vals[k] <= 300):
                bad.append("%s=%d برّه ٢٠٠–٣٠٠" % (k, vals[k]))
    for k in PRESSES:
        if k in vals and vals[k] > 250:
            bad.append("%s=%d فوق ٢٥٠ (ضغط مش انتقال)" % (k, vals[k]))
    for k in STAGGERS:
        if k in vals and vals[k] > 80:
            bad.append("%s=%d فوق ٨٠ (تتابع مش انتقال)" % (k, vals[k]))
    if not seen:
        return None, "مفيش مدة انتقال واحدة في التوكنز — الحركة غير مقيسة"
    # مدة مكتوبة بالإيد في أي شاشة بدل التوكن
    raw = []
    for p in kt_files(root):
        base = os.path.basename(p)
        if base in ("ZadMotion.kt", "DesignSpec.kt", "ThemeV2.kt"):
            continue
        t = code_only(rd(p))
        for m in re.finditer(r'(?:tween|fadeIn|fadeOut|slideInHorizontally|slideOutHorizontally|animate\w*)\(\s*(\d{2,4})\b', t):
            raw.append("%s:%d=%sms" % (base, t.count("\n", 0, m.start()) + 1, m.group(1)))
    if raw:
        bad.append("مدد مكتوبة بالإيد بدل التوكن: " + ", ".join(raw[:4]))
    # منحنى واحد
    easings = set()
    for p in kt_files(root):
        t = code_only(rd(p))
        for m in re.finditer(r'CubicBezierEasing\(([^)]*)\)', t):
            easings.add(re.sub(r'\s', '', m.group(1)))
    if len(easings) > 1:
        bad.append("أكتر من منحنى: %d" % len(easings))
    if bad:
        return False, " | ".join(bad)[:300]
    return True, "انتقالات: %s · منحنى واحد · صفر مدة مكتوبة بالإيد" % " · ".join(seen)


CHECKS = [("L1", "اللمس ٤٤", l1), ("L2", "التباين ٤٫٥", l2), ("L3", "الحركة ٢٠٠–٣٠٠", l3)]


def run(root, only=None):
    rows, bad = [], 0
    for cid, name, fn in CHECKS:
        if only and cid != only:
            continue
        try:
            ok, msg = fn(root)
        except Exception as e:  # noqa: BLE001
            ok, msg = False, "الفحص وقع: %s" % e
        if ok is None or not ok:
            bad += 1
        rows.append((cid, name, ok, msg))
    for cid, name, ok, msg in rows:
        state = "N/A" if ok is None else ("PASS" if ok else "FAIL")
        print("%s %s %s — %s" % (cid, state, name, msg))
    print("# PASS=%d FAIL=%d" % (sum(1 for r in rows if r[2] is True),
                                 sum(1 for r in rows if r[2] is not True)))
    return 1 if bad else 0


# ------------------------------------------------------------------ الحقن

def _inject_l1(root):
    p = find(root, "DesignSpec.kt")
    s = rd(p)
    s2 = re.sub(r'TOUCH_TARGET_DP\s*=\s*(\d+)', 'TOUCH_TARGET_DP = 32', s, count=1)
    with open(p, "w", encoding="utf-8") as f:
        f.write(s2)


def _inject_l2(root):
    """نص صغير بلون التمييز: العطل اللي كان في HomeScreen فعلًا."""
    p = find(root, "HomeScreen.kt") or os.path.join(root, PKG, "HomeScreen.kt")
    os.makedirs(os.path.dirname(p), exist_ok=True)
    with open(p, "a", encoding="utf-8") as f:
        f.write('\n@Composable\nprivate fun _injectedBad(d: ZadIdentity.Direction, p: ZadIdentity.Palette) {\n'
                '    ZadType("نص", ZadIdentity.Role.LABEL, d, p.primary)\n}\n')


def _inject_l3(root):
    p = find(root, "ZadMotion.kt")
    s = rd(p)
    s2 = re.sub(r'DUR_SLOW_MS\s*=\s*\d+', 'DUR_SLOW_MS = 420', s, count=1)
    with open(p, "w", encoding="utf-8") as f:
        f.write(s2)


INJECT = {"L1": _inject_l1, "L2": _inject_l2, "L3": _inject_l3}


def inject(root, cid):
    """ينسخ الشجرة، يزرع عطل واحد، ويشترط إن الفحص بتاعه يفشل لوحده."""
    tmp = tempfile.mkdtemp(prefix="apple-inj-")
    try:
        dst = os.path.join(tmp, "t")
        shutil.copytree(os.path.join(root, "app"), os.path.join(dst, "app"))
        INJECT[cid](dst)
        results = {}
        for c, _, fn in CHECKS:
            try:
                ok, _msg = fn(dst)
            except Exception:  # noqa: BLE001
                ok = False
            results[c] = ok
        hit = results.get(cid) is not True
        others = [c for c, ok in results.items() if c != cid and ok is not True]
        print("inject %s: اتمسك=%s%s" % (cid, hit, (" · أضرار جانبية: " + ",".join(others)) if others else ""))
        return 0 if hit else 1
    finally:
        shutil.rmtree(tmp, ignore_errors=True)


def selftest():
    """شجرة نظيفة (الملفات الحقيقية لو موجودة جنب الأداة) + عطل مزروع لكل فحص."""
    here = os.path.dirname(os.path.abspath(__file__))
    root = os.path.dirname(here)  # جذر الشجرة اللي فيها tools/
    if not os.path.isdir(os.path.join(root, PKG)):
        print("مفيش شجرة حقيقية جنب الأداة — الاختبار الذاتي محتاج الشجرة")
        return 2
    rc = run(root)
    bad = 0
    for cid, _, _ in CHECKS:
        bad += inject(root, cid)
    print("# حقن: %d/%d اتمسك" % (len(CHECKS) - bad, len(CHECKS)))
    return 0 if (rc == 0 and bad == 0) else 1


# ------------------------------------------------------------------ شجرة اختبار مستقلة

FIX_SPEC = """object DesignTokens {
    const val TOUCH_TARGET_DP = 48
    const val ROW_MIN_DP = 48f
    const val ROW_TWO_LINE_MIN_DP = 60f
    const val NAV_PILL_HEIGHT = 48
    const val PRESS_DOWN_MS = 120; const val PRESS_RELEASE_MS = 240
    const val ENTER_A_MS = 300; const val ENTER_B_MS = 220; const val ENTER_C_MS = 280
    const val SWITCH_A_MS = 280; const val SWITCH_B_MS = 200; const val SWITCH_C_MS = 240
    const val DAY_OPEN_MS = 300; const val BOOK_OPEN_MS = 300; const val THEME_REVEAL_MS = 300
    const val STAGGER_A_MS = 50
    const val INK_MIN_A = 7.0; const val INK_MIN_B = 10.0; const val INK_MIN_C = 8.0
    const val RAISE_A_MIX = 0.0f; const val RAISE_B_MIX = 0.06f; const val RAISE_C_MIX = 0.04f
    const val MUTED_CAP_A = 0.70f; const val MUTED_CAP_B = 0.84f; const val MUTED_CAP_C = 0.80f
    const val MUTED_TARGET_A = 4.5f; const val MUTED_TARGET_B = 7.0f; const val MUTED_TARGET_C = 5.5f
    const val CONTRAST_TEXT_SMALL_MIN = 4.5f; const val CONTRAST_LARGE_MIN = 3.0f
}
"""

FIX_THEMES = """object Themes22 {
    class Theme22(val name: String, val primary: String, val background: String, val surface: String,
                  val mode: String = "light", val bgTop: String = background,
                  val bgBottom: String = background, val accent: String = primary,
                  val text: String = "#141A18")
    val ALL: List<Theme22> = listOf(
        Theme22("الزمرد", "#22774D", "#F5FAF7", "#E8F3ED"),
        Theme22("كسوة", "#C9A227", "#121214", "#121214", mode = "dark", text = "#F2EFE9"),
    )
}
"""

FIX_MOTION = """object ZadMotion {
    const val DUR_FAST_MS = 120
    const val DUR_SLOW_MS = 240
    const val ENTER_MS = DUR_SLOW_MS
    const val STAGGER_MS = 40
    const val MAX_STAGGER_STEPS = 6
    val EASING = CubicBezierEasing(0.2f, 0f, 0f, 1f)
}
"""

FIX_SCREEN = """@Composable
fun ZadRow(onClick: () -> Unit) {
    Row(Modifier.zadClickable(onClick = onClick).heightIn(min = dpx(DesignTokens.ROW_MIN_DP))) { }
}
"""


def fixture_tree():
    base = tempfile.mkdtemp(prefix="apple-fix-")
    d = os.path.join(base, PKG)
    os.makedirs(d, exist_ok=True)
    for name, text in (("DesignSpec.kt", FIX_SPEC), ("Themes22.kt", FIX_THEMES),
                       ("ZadMotion.kt", FIX_MOTION), ("ZadDesign.kt",
                        "fun Modifier.zadClickable(onClick: () -> Unit) = clickable(onClick = onClick)\n"),
                       ("Screens.kt", FIX_SCREEN)):
        with open(os.path.join(d, name), "w", encoding="utf-8") as f:
            f.write(text)
    return base


def inject_fixture(cid):
    """شجرة اختبار مستقلة: عطل واحد مزروع، والفحص بتاعه لازم يفشل لوحده."""
    base = fixture_tree()
    try:
        INJECT[cid](base)
        results = {}
        for c, _, fn in CHECKS:
            try:
                ok, _ = fn(base)
            except Exception:  # noqa: BLE001
                ok = False
            results[c] = ok
        hit = results.get(cid) is not True
        others = [c for c, ok in results.items() if c != cid and ok is not True]
        print("fixture inject %s: اتمسك=%s%s" % (cid, hit, (" · أضرار: " + ",".join(others)) if others else ""))
        return 0 if hit else 1
    finally:
        shutil.rmtree(base, ignore_errors=True)


def main(argv):
    if "--selftest" in argv:
        return selftest()
    args = [a for a in argv[1:] if not a.startswith("--")]
    if not args:
        print(__doc__)
        return 2
    root = args[0]
    if "--inject-fixture" in argv:
        return inject_fixture(argv[argv.index("--inject-fixture") + 1])
    if "--inject" in argv:
        return inject(root, argv[argv.index("--inject") + 1])
    only = argv[argv.index("--only") + 1] if "--only" in argv else None
    return run(root, only)


if __name__ == "__main__":
    sys.exit(main(sys.argv))
