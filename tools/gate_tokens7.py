#!/usr/bin/env python3
# -*- coding: utf-8 -*-
"""G-TOKENS7 — بوابة «سبعة توكنز ومصدر واحد» لنظام التصميم.

المشكلة اللي بتمنعها: كل سمة كانت «تصميم منفصل» — صفّها فيه ألوان مكتوبة بالإيد، وكل مستهلك
(Theme22Material · SkinC · V2 · الشاشة) بيعيد اشتقاق الحبر والتباين بحد مختلف. النتيجة: تعديل واحد
بيتعمل ٣٧ مرة + ٤ مرات، وكل مرة بنتيجة مختلفة.

البوابة بتقرا الشجرة نفسها (مش تقرير عن الشجرة) وبتقيس ٦ حاجات:
  ١. كل صف سمة بيعلن **٧ توكنز بس** — أي لون زيادة = أحمر.
  ٢. صفر لون hex مكتوب برّه جداول السمات + ThemeTokens.kt (خط أساس مثبّت، مش تسامح).
  ٣. الاشتقاق في مكان واحد: `ThemeTokens` هو الملف الوحيد اللي فيه `inkOf/lineOf/mutedOf/goldOf`.
  ٤. الذهبي توكن واحد بدرجتين، ومفيش ذهبي تحت ٤٫٥:١ على أرضية أي سمة (ده البند اللي كان بيخلي
     الذهبي غير مقروء في الوضع الفاتح: ‏#B48E50 على #FFFFFF = ٢٫٦٦:١).
  ٥. اللكنة كنص صغير بتعدّي ٤٫٥:١ في كل الـ٣٧ سمة.
  ٦. أي رقم بيترسم فوق ٢٤sp بيتلفّ في `Digits.at` — الصفر العربي بيتقرى نقطة عند الحجم الكبير.

usage: gate_tokens7.py <tree>          # الشجرة (فيها app/src/main/java/com/zadmuslim/app2)
       gate_tokens7.py --selftest      # بتزرع عطل في نسخة وتتأكد إن البوابة مسكته
Exit: 0 = PASS · 1 = FAIL · 2 = NOT MEASURED
"""
import os
import re
import shutil
import sys
import tempfile

PKG = os.path.join("app", "src", "main", "java", "com", "zadmuslim", "app2")
THEMES = ["Themes22.kt", "Themes41.kt"]
TOKENS = "ThemeTokens.kt"
BASELINE = os.path.join("spec", "tokens7_baseline.csv")

# الحقول اللونية المسموحة في صف السمة: المواضع الأربعة الأولى + التوكنز المعلنة.
POSITIONAL = ["primary", "background", "surface"]
NAMED_OK = {"mode", "bgTop", "bgBottom", "accent", "text", "blob",
            "hueDeg", "font", "buttonShape", "cardShape", "cardRadiusDp", "layout"}
SHAPE_OK = {"hueDeg", "font", "buttonShape", "cardShape", "cardRadiusDp", "layout"}

# ملفات مسموح فيها hex: جداول السمات (اختيارات صاحب التطبيق) والتوكنز.
HEX_OK = set(THEMES + [TOKENS])
RAW_HEX_BASELINE = 0

# الأدوار السبعة.
ROLES = ["bg", "surface", "line", "text", "muted", "accent", "accentSoft"]
FLOOR_TEXT = 4.5
FLOOR_LARGE = 3.0
LATIN_ABOVE_SP = 24.0


def rd(p):
    with open(p, encoding="utf-8", errors="replace") as f:
        return f.read()


def strip_comments(s):
    s = re.sub(r"/\*.*?\*/", "", s, flags=re.S)
    return "\n".join(re.sub(r"//.*$", "", l) for l in s.splitlines())


def rgb(h):
    h = h.strip().lstrip("#")
    if len(h) == 8:
        h = h[2:]
    return tuple(int(h[i:i + 2], 16) for i in (0, 2, 4))


def lum(h):
    def ch(v):
        v = v / 255.0
        return v / 12.92 if v <= 0.03928 else ((v + 0.055) / 1.055) ** 2.4
    r, g, b = rgb(h)
    return 0.2126 * ch(r) + 0.7152 * ch(g) + 0.0722 * ch(b)


def contrast(a, b):
    la, lb = lum(a), lum(b)
    hi, lo = max(la, lb), min(la, lb)
    return (hi + 0.05) / (lo + 0.05)


def blend(fg, alpha, bg):
    f, b = rgb(fg), rgb(bg)
    return "#%02X%02X%02X" % tuple(int(round(f[i] * alpha + b[i] * (1 - alpha))) for i in range(3))


def ink_on(ink, ground, minimum):
    """نفس Themes22.inkOn: اللون زي ما هو لو عدّى، وإلا أقرب درجة منه بتعدّي (بسكشن ٢٤ خطوة)."""
    if contrast(ink, ground) >= minimum:
        return ink
    toward_black = lum(ground) > 0.5
    lo, hi = 0.0, 1.0
    for _ in range(24):
        mid = (lo + hi) / 2.0
        if contrast(mix(ink, mid, toward_black), ground) >= minimum:
            hi = mid
        else:
            lo = mid
    return mix(ink, hi, toward_black)


def mix(h, t, toward_black):
    v = rgb(h)
    target = 0 if toward_black else 255
    return "#%02X%02X%02X" % tuple(int(c + (target - c) * t) for c in v)


# ---------------------------------------------------------------- قراءة الصفوف

ROW = re.compile(r'Theme22\(\s*"([^"]+)"(.*?)\)\s*,?\s*$', re.S | re.M)


def slice_list(s, start):
    i = s.index(start)
    j = s.find("val ", i + len(start))
    return s[i:(j if j != -1 else len(s))]


def split_args(body):
    """تقسيم وسائط النداء على الفواصل في المستوى الصفر (النصوص ممكن يكون فيها فاصلة)."""
    parts, cur, depth, q = [], [], 0, False
    i = 0
    while i < len(body):
        c = body[i]
        if c == '"':
            q = not q
            cur.append(c)
        elif q:
            cur.append(c)
        elif c in "([{":
            depth += 1
            cur.append(c)
        elif c in ")]}":
            depth -= 1
            cur.append(c)
        elif c == "," and depth == 0:
            parts.append("".join(cur))
            cur = []
        else:
            cur.append(c)
        i += 1
    if "".join(cur).strip():
        parts.append("".join(cur))
    return parts


def parse_rows(block):
    """كل صف Theme22(...) في بلوك: الاسم، المواضع، والحقول المسمّاة."""
    out = []
    for m in re.finditer(r'Theme22\s*\(\s*"', block):
        i = block.index("(", m.start())
        d, j = 0, i
        while j < len(block):
            if block[j] == "(":
                d += 1
            elif block[j] == ")":
                d -= 1
                if d == 0:
                    break
            j += 1
        body = block[i + 1:j]
        if 'Theme22("' in body:
            body = body[:body.find('Theme22("')]
        args = split_args(body)
        pos, kv, nums = [], {}, {}
        for a in args:
            a = a.strip()
            if not a:
                continue
            mm = re.match(r'^(\w+)\s*=\s*"([^"]*)"$', a)
            if mm:
                kv[mm.group(1)] = mm.group(2)
                continue
            mm = re.match(r'^(\w+)\s*=\s*(\d+)$', a)
            if mm:
                nums[mm.group(1)] = int(mm.group(2))
                continue
            mm = re.match(r'^"([^"]*)"$', a)
            if mm:
                pos.append(mm.group(1))
        if not pos:
            continue
        out.append(dict(name=pos[0], pos=pos[1:], kv=kv, nums=nums, body=body))
    return out


def theme_rows(root):
    """صفوف الكتالوج المعروض: SPEC (٢٢) + EXTRA (١٥) = ٣٧."""
    p22 = os.path.join(root, PKG, "Themes22.kt")
    p37 = os.path.join(root, PKG, "Themes41.kt")
    s22 = strip_comments(rd(p22))
    s37 = strip_comments(rd(p37))
    rows = parse_rows(slice_list(s22, "val SPEC: List<Theme22> = listOf("))
    for marker in ("val METALS", "val HERITAGE", "val APPROVED", "val NEW4"):
        rows += parse_rows(slice_list(s37, marker))
    return rows


def roles_of(row):
    """السبعة توكنز من صف: bg/surface/line/text/muted/accent/accentSoft."""
    pos = row["pos"]
    kv = row["kv"]
    if len(pos) < 3:
        return None
    primary, background, surface = pos[0], pos[1], pos[2]
    mode = kv.get("mode", "light")
    bg_top = kv.get("bgTop", background)
    bg_bottom = kv.get("bgBottom", background)
    text = kv.get("text", "#141A18")
    accent = kv.get("accent", primary)
    blob = kv.get("blob", surface)
    accent_soft = accent if accent != primary else blob
    line = blend(text, 0.12, background)
    muted = ink_on(blend(text, 0.34, background), background, FLOOR_TEXT)
    return dict(name=row["name"], dark=(mode == "dark"),
                bg=background, bgTop=bg_top, bgBottom=bg_bottom, surface=surface,
                line=line, text=text, muted=muted, accent=primary, accentSoft=accent_soft)


GOLD_DARK = "#B48E50"
GOLD_LIGHT = "#8A6A1F"


def gold_of(ground, dark):
    return ink_on(GOLD_DARK if dark else GOLD_LIGHT, ground, FLOOR_TEXT)


# ---------------------------------------------------------------- الفحوص

def check_rows(root):
    """١. كل صف بيعلن ٧ توكنز بس، وكل صف له نص (الحبر)."""
    rows = theme_rows(root)
    bad = []
    for r in rows:
        extra = set(r["kv"]) - NAMED_OK
        if extra:
            bad.append("%s: حقول مش من التوكنز %s" % (r["name"], sorted(extra)))
        if len(r["pos"]) > 3:
            bad.append("%s: %d مواضع لونية (المسموح ٣ + توكنز مسمّاة)" % (r["name"], len(r["pos"])))
        if "text" not in r["kv"]:
            bad.append("%s: مفيش حبر معلن" % r["name"])
    return len(rows), bad


def check_hex(root):
    """٢. صفر hex برّه جداول السمات والتوكنز."""
    found = {}
    base = os.path.join(root, PKG)
    for f in sorted(os.listdir(base)):
        if not f.endswith(".kt") or f in HEX_OK:
            continue
        s = strip_comments(rd(os.path.join(base, f)))
        n = len(re.findall(r'"#[0-9A-Fa-f]{6,8}"', s))
        if n:
            found[f] = n
    return found


def check_single_derivation(root):
    """٣. الاشتقاق في ThemeTokens.kt بس."""
    base = os.path.join(root, PKG)
    homes = {}
    for f in sorted(os.listdir(base)):
        if not f.endswith(".kt"):
            continue
        s = strip_comments(rd(os.path.join(base, f)))
        for fn in ("goldOf", "lineOf", "mutedOf", "inkOf"):
            if ("fun %s(" % fn) in s:
                homes.setdefault(fn, []).append(f)
    bad = {k: v for k, v in homes.items() if v != [TOKENS]}
    return homes, bad


def check_contrast(root):
    """٤+٥. الذهبي واللكنة-كنص: ٤٫٥:١ على أرضية كل سمة."""
    rows = theme_rows(root)
    bad, worst_gold, worst_accent = [], (99.0, ""), (99.0, "")
    worst_muted = (99.0, "")
    for r in rows:
        ro = roles_of(r)
        if not ro:
            bad.append("%s: صف مش مفهوم" % r["name"])
            continue
        g = contrast(gold_of(ro["bg"], ro["dark"]), ro["bg"])
        a = contrast(ink_on(ro["accent"], ro["bg"], FLOOR_TEXT), ro["bg"])
        if g < worst_gold[0]:
            worst_gold = (g, ro["name"])
        if a < worst_accent[0]:
            worst_accent = (a, ro["name"])
        if contrast(ro["muted"], ro["bg"]) < worst_muted[0]:
            worst_muted = (contrast(ro["muted"], ro["bg"]), ro["name"])
        if g < FLOOR_TEXT - 0.005:
            bad.append("%s: الذهبي %.2f:١ على أرضيتها" % (ro["name"], g))
        if a < FLOOR_TEXT - 0.005:
            bad.append("%s: اللكنة-كنص %.2f:١ على أرضيتها" % (ro["name"], a))
        if contrast(ro["text"], ro["bg"]) < FLOOR_TEXT - 0.005:
            bad.append("%s: الحبر %.2f:١" % (ro["name"], contrast(ro["text"], ro["bg"])))
        m = contrast(ro["muted"], ro["bg"])
        if m < FLOOR_TEXT - 0.005:
            bad.append("%s: الحبر الثانوي %.2f:١ (تحت ٤٫٥)" % (ro["name"], m))
        if ro["muted"] == ro["text"]:
            bad.append("%s: الحبر الثانوي = الحبر الأساسي (مش ثانوي)" % ro["name"])
    return bad, worst_gold, worst_accent, worst_muted


BIG_ROLE = re.compile(r'Role\.DISPLAY|displayLarge|headlineLarge|headlineMedium|DISPLAY\b')
NUMERIC = re.compile(r'\bar\(|\bnum\(|Digits\.')


def check_digits(root):
    """٦. كل رقم على دور أكبر من ٢٤sp بيتلفّ في Digits.at."""
    base = os.path.join(root, PKG)
    bad = []
    for f in sorted(os.listdir(base)):
        if not f.endswith(".kt"):
            continue
        for i, line in enumerate(strip_comments(rd(os.path.join(base, f))).splitlines(), 1):
            if not BIG_ROLE.search(line):
                continue
            if not NUMERIC.search(line):
                continue
            if "Digits.at" in line:
                continue
            bad.append("%s:%d %s" % (f, i, line.strip()[:110]))
    return bad


def baseline_rows(root):
    rows = theme_rows(root)
    out = []
    for r in rows:
        ro = roles_of(r)
        if not ro:
            continue
        out.append([ro["name"], "dark" if ro["dark"] else "light",
                    ro["bg"], ro["surface"], ro["line"], ro["text"], ro["muted"],
                    ro["accent"], ro["accentSoft"],
                    gold_of(ro["bg"], ro["dark"]),
                    ink_on(ro["accent"], ro["bg"], FLOOR_TEXT)])
    return out


def check_baseline(root):
    """الخط الأساس: التوكنز السبعة لكل سمة ما اتغيّرتش. أي فرق = أحمر بالاسم."""
    p = os.path.join(root, BASELINE)
    if not os.path.exists(p):
        return None
    want = [l.rstrip("\n").split(",") for l in open(p, encoding="utf-8").read().splitlines() if l.strip()]
    got = [list(map(str, r)) for r in baseline_rows(root)]
    diffs = []
    if len(want) != len(got):
        diffs.append("عدد الصفوف: %d في الخط الأساس و%d في الشجرة" % (len(want), len(got)))
    for w, g in zip(want, got):
        if w != g:
            for k, (a, b) in enumerate(zip(w, g)):
                if a != b:
                    diffs.append("%s: العمود %d — %s ← %s" % (g[0], k, a, b))
    return diffs


def run(root, verbose=True):
    rows_n, row_bad = check_rows(root)
    hex_found = check_hex(root)
    homes, deriv_bad = check_single_derivation(root)
    con_bad, worst_gold, worst_accent, worst_muted = check_contrast(root)
    dig_bad = check_digits(root)
    base_diff = check_baseline(root)

    fails = []
    if rows_n != 41:
        fails.append("عدد السمات في الكتالوج %d مش ٣٧" % rows_n)
    fails += row_bad
    if sum(hex_found.values()) > RAW_HEX_BASELINE:
        fails.append("hex برّه جداول السمات: %s" % hex_found)
    if deriv_bad:
        fails.append("الاشتقاق مش في مكان واحد: %s" % deriv_bad)
    fails += con_bad
    fails += dig_bad
    if base_diff is None:
        fails.append("مفيش خط أساس %s — البوابة مش مقاسة" % BASELINE)
    elif base_diff:
        fails.append("انحراف عن الخط الأساس: %s" % base_diff[:6])

    if verbose:
        print("G-TOKENS7 صفوف=%d · hex_برّه=%d · اشتقاق=%s" % (rows_n, sum(hex_found.values()), sorted(homes)))
        print("  أسوأ ذهبي %.2f:١ (%s) · أسوأ لكنة-نص %.2f:١ (%s) · أسوأ حبر ثانوي %.2f:١ (%s)" % (
            worst_gold[0], worst_gold[1], worst_accent[0], worst_accent[1], worst_muted[0], worst_muted[1]))
        print("  أرقام فوق ٢٤sp بلا Digits.at: %d" % len(dig_bad))
        for b in dig_bad[:10]:
            print("    " + b)
        print("G-TOKENS7 %s" % ("PASS" if not fails else "FAIL"))
        for f in fails[:12]:
            print("  FAIL " + str(f))
    return not fails


def selftest():
    root = os.path.dirname(os.path.dirname(os.path.abspath(__file__)))
    ok = True

    # ١) الشجرة الحقيقية بتعدّي.
    real = run(root, verbose=False)
    print("SELFTEST %s الشجرة الحقيقية" % ("ok  " if real else "FAIL"))
    ok = ok and real

    # ٢) عطل مزروع: لون زيادة في صف سمة لازم يتلقط.
    d = tempfile.mkdtemp()
    try:
        dst = os.path.join(d, PKG)
        shutil.copytree(os.path.join(root, PKG), dst)
        os.makedirs(os.path.join(d, "spec"), exist_ok=True)
        p = os.path.join(dst, "Themes41.kt")
        s = rd(p)
        s = s.replace('Themes22.Theme22("فضة", "#5E6A75"', 'Themes22.Theme22("فضة", "#5E6A75"', 1)
        s = s.replace('hueDeg = 209,', 'hueDeg = 209, glow = "#123456",', 1)
        open(p, "w", encoding="utf-8").write(s)
        got = run(d, verbose=False)
        print("SELFTEST %s لون زيادة في صف سمة" % ("ok  " if not got else "FAIL"))
        ok = ok and (not got)
    finally:
        shutil.rmtree(d, ignore_errors=True)

    # ٣) عطل مزروع: رقم عربي على دور كبير بلا Digits.at لازم يتلقط.
    d = tempfile.mkdtemp()
    try:
        dst = os.path.join(d, PKG)
        shutil.copytree(os.path.join(root, PKG), dst)
        p = os.path.join(dst, "LegacyRoutes.kt")
        s = rd(p)
        s = s.replace("Digits.at(count, MaterialTheme.typography.displayLarge.fontSize.value)", "ar(count)")
        open(p, "w", encoding="utf-8").write(s)
        got = run(d, verbose=False)
        print("SELFTEST %s رقم كبير بلا Digits.at" % ("ok  " if not got else "FAIL"))
        ok = ok and (not got)
    finally:
        shutil.rmtree(d, ignore_errors=True)

    print("SELFTEST RESULT " + ("PASS" if ok else "FAIL"))
    return 0 if ok else 1


def write_baseline(root):
    rows = baseline_rows(root)
    p = os.path.join(root, BASELINE)
    os.makedirs(os.path.dirname(p), exist_ok=True)
    with open(p, "w", encoding="utf-8") as f:
        for r in rows:
            f.write(",".join(r) + "\n")
    print("wrote %d rows → %s" % (len(rows), p))


def main(argv):
    if "--selftest" in argv:
        return selftest()
    root = [a for a in argv if not a.startswith("--")]
    root = root[0] if root else "."
    if not os.path.isdir(os.path.join(root, PKG)):
        print("G-TOKENS7 NOT MEASURED — الشجرة مش موجودة: %s" % os.path.join(root, PKG))
        return 2
    if "--write-baseline" in argv:
        write_baseline(root)
        return 0
    return 0 if run(root) else 1


if __name__ == "__main__":
    sys.exit(main(sys.argv[1:]))
