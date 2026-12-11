#!/usr/bin/env python3
"""G-THEME-FIELDS: كل حقل فى Themes22.Theme22 لازم يكون مفروض (مقروء) فى الشاشة أو فى دالة بترسم.
الحقل اللى بيتخزن ومحدش بيقراه هو نفس عيب dstAuto.

تلات حاجات لازم تكون صح، وكل واحدة ليها كاناري فى --selftest:
  1. التعليقات بتتشال قبل الفحص: حقل مذكور فى `//` أو `/* */` **مش** حقل مقروء.
     قبل كده كان تعليق سطر قراءة الحقل يكفّي البوابة تسكت (اتقاس 2026-12-10: تعليق `t.blob` = PASS).
  2. كل حقل من الاتناشر لازم يتحمر لو محدش قراه — ولا حقل بيتخطّى.
  3. الشاشة نفسها لازم تقرا الحقول اللى بتترسم فيها. الحقول اللى بتتقرا فى دالة الرسم بس
     بتتطبع بالاسم (مش بتتسكّت): الحقل اللى بيبان فى السطر هو اللى حد يقدر يقرر فيه.

Usage: gate_theme_fields.py <tree> [--selftest]
Exit: 0 = كل الحقول مفروضة · 1 = حقل مش مفروض · 2 = ملف الشاشة أو السمات مش موجود
"""
import os
import re
import sys

FIELDS = ["bgTop", "bgBottom", "accent", "text", "blob", "hueDeg", "font",
          "buttonShape", "cardShape", "cardRadiusDp", "layout"]
# حقل الشاشة مش بتقراه لكن مسجّل هنا بسبب مكتوب = استثناء مسجّل ومطبوع (زي ALLOWED بتاع المصحف).
# الحقل اللي الشاشة مش بتقراه ومش مسجّل هنا = أحمر، حتى لو دالة الرسم بتقراه.
# السبب لازم يكون مقروء من الكود نفسه: كل سطر هنا لازم يتحقّق منه فى الشجرة.
DRAW_ONLY_EXCEPTIONS = {
    "font": "الشاشة بتحوّل الخط في shapeFor -> fontKey، ومفيش TextStyle على الشاشة بياخد t.font",
}

SCREEN = "app/src/main/java/com/zadmuslim/app2/Themes22Screen.kt"
THEMES = "app/src/main/java/com/zadmuslim/app2/Themes22.kt"


def strip_comments(text):
    """// و /* */ مع احترام النصوص: `//` جوّه string مش تعليق."""
    out, i, n, state = [], 0, len(text), None
    while i < n:
        c = text[i]
        nxt = text[i + 1] if i + 1 < n else ''
        if state is None:
            if c == '/' and nxt == '/':
                j = text.find('\n', i)
                i = n if j == -1 else j
                continue
            if c == '/' and nxt == '*':
                j = text.find('*/', i + 2)
                i = n if j == -1 else j + 2
                continue
            if c == '"':
                state = 'str'; out.append(c); i += 1; continue
            if c == "'":
                state = 'char'; out.append(c); i += 1; continue
            out.append(c); i += 1; continue
        out.append(c)
        if c == '\\' and i + 1 < n:
            out.append(text[i + 1]); i += 2; continue
        if (state == 'str' and c == '"') or (state == 'char' and c == "'"):
            state = None
        i += 1
    return ''.join(out)


def read(root, rel):
    p = os.path.join(root, rel)
    return open(p, encoding="utf-8").read() if os.path.exists(p) else None


def shape_for_of(themes):
    """جسم نداء Shape22(...) جوه shapeFor، بأقواس متوازنة.

    قبل كده كان regex بياخد لحد أول `\n    }` في الملف — يعني ممكن ياخد بلوكات بعد الدالة،
    فأي حقل مذكور في أي حاجة بعدها كان بيتحسب «مقروء في دالة الرسم»."""
    m = re.search(r"fun shapeFor\(t: Theme22\)[^{]*", themes)
    if not m:
        return ""
    i = themes.find("(", m.end())
    if i == -1:
        return ""
    depth, j = 0, i
    while j < len(themes):
        if themes[j] == "(":
            depth += 1
        elif themes[j] == ")":
            depth -= 1
            if depth == 0:
                break
        j += 1
    return themes[m.start():j + 1]


def check(root):
    raw_scr, raw_th = read(root, SCREEN), read(root, THEMES)
    if raw_scr is None or raw_th is None:
        return None, "ملف ناقص: %s" % (SCREEN if raw_scr is None else THEMES), []
    scr = strip_comments(raw_scr)
    shape_for = shape_for_of(strip_comments(raw_th))
    rows, missing = [], []
    for f in FIELDS:
        in_scr = re.search(r"\.%s\b" % f, scr) is not None
        in_shape = bool(re.search(r"\.%s\b" % f, shape_for) or re.search(r"\b%s\b" % f, shape_for))
        rows.append((f, in_scr, in_shape))
        if not (in_scr or in_shape):
            missing.append(f)
    reads_spec = "Themes22.SPEC" in scr
    if not reads_spec:
        missing.append("SPEC")
    both = [f for f, a, b in rows if a and b]
    scr_only = [f for f, a, b in rows if a and not b]
    draw_only = [f for f, a, b in rows if b and not a]
    allowed = [f for f in draw_only if f in DRAW_ONLY_EXCEPTIONS]
    unexplained = [f for f in draw_only if f not in DRAW_ONLY_EXCEPTIONS]
    for f in unexplained:
        if f not in missing:
            missing.append(f)
    msg = ("حقول_غير_مفروضة=%d %s | بيقرا_SPEC=%s | الشاشة_والرسم=%d · الشاشة_بس=%d · "
           "دالة_رسم_بس=%d %s | استثناء_مسجّل=%d %s"
           % (len(missing), missing, reads_spec, len(both), len(scr_only),
              len(draw_only), draw_only, len(allowed), allowed))
    return missing, msg, allowed


def selftest():
    import shutil, tempfile
    THEMES_SRC = '''package x
class Theme22(val bgTop: Int, val bgBottom: Int, val accent: Int, val text: Int, val blob: Int,
             val hueDeg: Int, val font: String, val buttonShape: String, val cardShape: String,
             val cardRadiusDp: Int, val layout: String)
fun shapeFor(t: Theme22): Shape22 = Shape22(
    radiusDp = if (t.cardRadiusDp >= 999) 999 else t.cardRadiusDp,
    borderDp = if (t.cardShape.contains("بحد")) 1 else 0,
    fontKey = when { t.font.contains("Kufi") -> "kufi"; else -> "serif" },
    buttonStyle = when { t.buttonShape.contains("بحد") -> "outlined"; else -> "raised" }
)
'''
    SCREEN_SRC = '''package x
fun Screen(t: Theme22) {
    Box(color = t.bgTop)
    Box(color = t.bgBottom)
    Text("x", color = t.accent)
    Text("y", color = t.text)
    Box(hex(t.blob))
    Ring(t.hueDeg)
    Text(t.cardShape + t.cardRadiusDp + t.buttonShape)
    Text(t.layout)
    val all = Themes22.SPEC
}
'''
    def tree(screen=SCREEN_SRC, themes=THEMES_SRC):
        d = tempfile.mkdtemp()
        p = os.path.join(d, os.path.dirname(SCREEN))
        os.makedirs(p)
        open(os.path.join(d, SCREEN), 'w', encoding='utf-8').write(screen)
        open(os.path.join(d, THEMES), 'w', encoding='utf-8').write(themes)
        return d

    ok = True
    cases = []

    def run_case(name, d, want_fail_field):
        missing, msg, _dr = check(d)
        got = want_fail_field in (missing or []) if want_fail_field else not missing
        good = got and (missing is not None)
        cases.append((name, good, msg))
        shutil.rmtree(d, ignore_errors=True)

    run_case('a clean tree passes', tree(), None)

    # عطل لكل حقل: نشيله من الشاشة ومن دالة الرسم، لازم البوابة تسمّيه
    for f in FIELDS:
        d = tree()
        for rel in (SCREEN, THEMES):
            p = os.path.join(d, rel)
            lines = open(p, encoding='utf-8').read().split('\n')
            keep = [L for L in lines if not re.search(r"\.%s\b" % f, L)]
            open(p, 'w', encoding='utf-8').write('\n'.join(keep))
        run_case('field %s removed everywhere fails' % f, d, f)

    # العيب اللي كان بيمر: الحقل مذكور فى تعليق بس
    d = tree(screen=SCREEN_SRC.replace('    Box(hex(t.blob))\n', '    // Box(hex(t.blob))\n'))
    run_case('a field read only inside a comment fails', d, 'blob')

    # الحقل مقروء في دالة الرسم بس ومفيش له استثناء مسجّل => أحمر
    d = tree(screen=SCREEN_SRC.replace('    Box(hex(t.blob))\n', ''))
    run_case('a draw-only field with no recorded reason fails', d, 'blob')

    # font مقروء في الرسم بس لكنه مسجّل => يعدّي، وبيتطبع ALLOWED
    missing_font, msg_font, allowed_font = check(tree())
    good = (not missing_font) and allowed_font == ['font']
    cases.append(('a recorded draw-only exception passes and is printed', good, msg_font))

    # SPEC مش مقروء
    d = tree(screen=SCREEN_SRC.replace('    val all = Themes22.SPEC\n', ''))
    run_case('Themes22.SPEC not read fails', d, 'SPEC')

    for name, good, msg in cases:
        ok = ok and good
        print('SELFTEST %s %s | %s' % ('ok  ' if good else 'FAIL', name, msg))
    print('SELFTEST RESULT ' + ('PASS' if ok else 'FAIL'))
    return 0 if ok else 1


def main(root):
    missing, msg, allowed = check(root)
    if missing is None:
        print('G-THEME-FIELDS NOT MEASURED — %s' % msg)
        return 2
    print('G-THEME-FIELDS %s %s' % ('PASS' if not missing else 'FAIL', msg))
    for f in allowed:
        print('ALLOWED %s: الشاشة مش بتقراه — مسجّل استثناء بسبب: %s' % (f, DRAW_ONLY_EXCEPTIONS[f]))
    return 0 if not missing else 1


if __name__ == "__main__":
    args = sys.argv[1:]
    if '--selftest' in args:
        sys.exit(selftest())
    sys.exit(main(args[0] if args and not args[0].startswith('--') else '.'))
