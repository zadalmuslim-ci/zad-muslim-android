#!/usr/bin/env python3
# -*- coding: utf-8 -*-
"""G342 — تدقيق المقامات: الإعلان إلزامي، ومفيش استنتاج.

**ليه:** `verifyServed` كان بيعدّ ١٩٨ ملف و`PeriodicCheck` ١٩٩ والحارس الحقيقي ١٢٤٢ — كل فحص بيسأل
مجموعة أصول، وكل مجموعة مختلفة، والباقي بيتخدم بلا فحص. العيب مش في بوابة: **مفيش حد بيسأل عن المقام**.

**أول حالة اختبار حقيقية للبوابة دي (2026-12-14):** النسخة الأولى كانت **بتستنتج** مقام كل بوابة من
النصوص في كودها، فطلعت ١٠ بوابات حمرا — وطلعت **إيجابيات كاذبة**: كانت بتلمّ ملفات الكاناري
(`zzcanary.js` · `x.js` · `bomb.gz`) وتحسبها «نطاق العدّ»، و**حمّرت على نفسها** لأن جسمها فيه
`Integrity.FILES` كنمط بتدور عليه. الرقم الغلط ده كان هيتبعت كـ«١٠ بوابات تصلّح حاجة مش موجودة».
**القاعدة اللي طلعت منه: بوابة بتخمّن مقام غيرها مش بوابة — زي بوابة بتعيد تنفيذ منطق التسجيل.**

**التصميم:** البوابة **مش بتستنتج حاجة**. كل بوابة بتلمس الأصول (أي ذكر لـ`assets` أو
`Integrity.*FILES` في جسم دالتها أو في ملفها) **لازم** يكون عندها سطر إعلان:

    # DENOM: <المجموعة> = <العدد> — <السبب>

وإذا كان العدد أقل من الكون، السطر لازم يكمّل بـ`| else: <فين الباقي بيتحقق>`.
**إعلان بلا «فين الباقي بيتحقق» = «غيابه طبيعي» بشكل جديد** — وهو اللي شيلناه من `PACK_ONLY`.

  python3 tools/gate_denominators.py <tree>
  python3 tools/gate_denominators.py --selftest
كود الخروج: ٠ = كل بوابة بتلمس الأصول معلنة إعلانًا كاملًا · ١ = فيه بوابة بلا إعلان أو بإعلان ناقص.
"""
import os
import re
import sys
import tempfile

# DENOM: البوابات المسجّلة في tools/gates.py = 136 — G342 بتدقّق إعلانات البوابات، مش بتعدّ أصول | else: الأصول المشحونة بتعدّها البوابات المعلنة نفسها

ASSETS = os.path.join('app', 'src', 'main', 'assets')
GATES = os.path.join('tools', 'gates.py')
GATE_DIR = os.path.join('tools', 'gate')
PIN_MAP = re.compile(r'Integrity\.(FILES|VOL_FILES|HADITH_FILES)')
DECL = re.compile(r'#\s*DENOM:\s*(.+?)\s*=\s*(\d+)\s*—\s*([^|\n]+)(?:\|\s*else:\s*([^\n]+))?')
ENTRY = re.compile(r'GATES\.append\(\("(G\d+)",\s*"([^"]*)"')


def universe(root):
    d = os.path.join(root, ASSETS)
    if not os.path.isdir(d):
        return None
    n = 0
    for _dp, _dn, files in os.walk(d):
        n += len(files)
    return n


def gate_sources(root):
    """لكل بوابة: جسم دالتها (+ ملفها في tools/gate). الكاناري مش نطاق عدّ — الدرس من أول تشغيل."""
    gp = os.path.join(root, GATES)
    if not os.path.isfile(gp):
        return None
    text = open(gp, encoding='utf-8', errors='replace').read()
    out = {}
    for m in ENTRY.finditer(text):
        gid = m.group(1)
        rest = text[m.end():]
        fn = re.match(r'[^\n]*?\b(_g\d+|[A-Za-z_][A-Za-z0-9_]*)\s*\)', rest)
        name = fn.group(1) if fn else '_g' + gid[1:]
        d = re.search(r'^def ' + re.escape(name) + r'\(', text, re.M)
        body = ''
        if d:
            tail = text[d.start():]
            stop = len(tail)
            for pat in (r'\nGATES\.append\(', r'\nCANARY\[', r'\ndef '):
                k = re.search(pat, tail[1:])
                if k:
                    stop = min(stop, k.start() + 1)
            body = tail[:stop]
        extra = ''
        for mm in re.finditer(r"['\"]([A-Za-z0-9_]+\.py)['\"]", body):
            for cand in (os.path.join(root, GATE_DIR, mm.group(1)), os.path.join(root, 'tools', mm.group(1))):
                if os.path.isfile(cand):
                    extra += open(cand, encoding='utf-8', errors='replace').read()
        # دالة الاختبار الذاتي فيها نماذج `# DENOM:` للتجربة — مش إعلان البوابة.
        cut = body.find('\ndef selftest(')
        if cut > 0:
            body = body[:cut]
        cut2 = extra.find('\ndef selftest(')
        if cut2 > 0:
            extra = extra[:cut2]
        out[gid] = body + extra
    return out


def audit(root):
    uni = universe(root)
    if uni is None:
        return None, 'مفيش مجلد أصول في الشجرة — الكون مش مقيس'
    srcs = gate_sources(root)
    if srcs is None:
        return None, 'مفيش tools/gates.py — البوابات مش مقيسة'
    touch = []
    for gid, text in sorted(srcs.items()):
        if 'assets' not in text and not PIN_MAP.search(text):
            continue
        touch.append(gid)
    if not touch:
        return None, 'مفيش بوابة بتلمس الأصول — غير مقيس'
    declared, missing, partial = [], [], []
    for gid in touch:
        m = DECL.search(srcs[gid])
        if not m:
            missing.append(gid)
            continue
        n = int(m.group(2))
        why = m.group(3).strip()
        els = (m.group(4) or '').strip()
        if n < uni and not els:
            partial.append(gid)
            continue
        declared.append((gid, n, why, els))
    if missing or partial:
        bits = []
        if missing:
            bits.append('بلا إعلان: ' + ', '.join(missing))
        if partial:
            bits.append('إعلان ناقص (مفيش «فين الباقي بيتحقق»): ' + ', '.join(partial))
        return False, '%d بوابة بتلمس الأصول من %d · معلنة %d · %s' % (len(touch), len(srcs), len(declared), ' · '.join(bits))
    return True, ('%d بوابة بتلمس الأصول · كلها معلنة (%d) · الكون %d ملف' % (len(touch), len(declared), uni))


def selftest():
    ok = True
    with tempfile.TemporaryDirectory() as td:
        os.makedirs(os.path.join(td, ASSETS, 'data'))
        for i in range(3):
            open(os.path.join(td, ASSETS, 'data', 'f%d.js' % i), 'w').write('x')
        open(os.path.join(td, ASSETS, 'root.js'), 'w').write('x')
        os.makedirs(os.path.join(td, 'tools'))
        gp = os.path.join(td, 'tools', 'gates.py')

        def write(txt):
            open(gp, 'w', encoding='utf-8').write(txt)

        # ١) بوابة بتلمس الأصول بلا إعلان ⇒ حمرا
        write('GATES.append(("G1", "x", _g1))\ndef _g1(root):\n    return "app/src/main/assets"\n')
        g, msg = audit(td)
        print('== بلا إعلان: %s — %s' % ('CAUGHT' if not g else 'MISSED', msg))
        ok = ok and not g
        # ٢) إعلان على الكون كله ⇒ خضرا
        write('GATES.append(("G2", "x", _g2))\ndef _g2(root):\n'
              '    # DENOM: assets/* = 4 — البوابة بتعدّ كل ملف مشحون\n    return "app/src/main/assets"\n')
        g, msg = audit(td)
        print('== إعلان الكون: %s — %s' % ('PASS' if g else 'RED', msg))
        ok = ok and g
        # ٣) إعلان على جزء بلا «فين الباقي» ⇒ حمرا
        write('GATES.append(("G3", "x", _g3))\ndef _g3(root):\n'
              '    # DENOM: data/*.js = 3 — نصوص data بس\n    return "app/src/main/assets/data"\n')
        g, msg = audit(td)
        print('== إعلان ناقص: %s — %s' % ('CAUGHT' if not g else 'MISSED', msg))
        ok = ok and not g
        # ٤) إعلان جزء مكمّل بـelse ⇒ خضرا
        write('GATES.append(("G4", "x", _g4))\ndef _g4(root):\n'
              '    # DENOM: data/*.js = 3 — نصوص data بس | else: البايتات بيتحقق منها G76\n'
              '    return "app/src/main/assets/data"\n')
        g, msg = audit(td)
        print('== إعلان مكمّل: %s — %s' % ('PASS' if g else 'RED', msg))
        ok = ok and g
        # ٥) بوابة مش بتلمس الأصول ⇒ تتخطى
        write('GATES.append(("G5", "x", _g5))\ndef _g5(root):\n    return 1\n')
        g, msg = audit(td)
        print('== مش بتلمس الأصول: %s — %s' % ('SKIP' if g is None or g else 'RED', msg))
        ok = ok and (g is None or g)
    print('== النتيجة: %s' % ('كل الحالات صح' if ok else 'البوابة نفسها بايظة'))
    return 0 if ok else 1


if __name__ == '__main__':
    if '--selftest' in sys.argv:
        sys.exit(selftest())
    root = sys.argv[1] if len(sys.argv) > 1 else '.'
    good, why = audit(root)
    print(('PASS ' if good else ('N/A ' if good is None else 'FAIL ')) + why)
    sys.exit(0 if good else 1)
