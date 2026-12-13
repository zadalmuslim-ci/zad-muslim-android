#!/usr/bin/env python3
# -*- coding: utf-8 -*-
"""G342 — تدقيق المقامات: كل بوابة تعدّ من الكون الحقيقي، مش من قايمتها.

**ليه:** `verifyServed` كان بيعدّ ١٩٨ ملف، و`PeriodicCheck` ١٩٩، والحارس الحقيقي ١٢٤٢. كل فحص بيسأل
مجموعة أصول، وكل مجموعة مختلفة عن التانية — فالنتيجة إن ١٬٠٤٣ ملف بيتخدموا ويتصلحوا بلا فحص،
والبوابات خضرا. العيب مش في بوابة واحدة: العيب في إن **مفيش حد بيسأل عن المقام**.

**اللي البوابة بتقيسه (مكتوب صريح):** لكل بوابة مسجّلة في `tools/gates.py`، تاخد **نطاق المصادر اللي
بتفتحها** (مسارات الأصول المكتوبة في كود البوابة، أو خرائط البصمات اللي بتسألها)، وتقارنه بالكون:
عدد الملفات المشحونة تحت `app/src/main/assets`. بوابة نطاقها أصغر من الكون **وما أعلنتش مقامها**
= FAIL باسمها ونسبة تغطيتها.

**الإعلان:** بوابة بتقيس حاجة فرعية بطبيعتها بتعلن مقامها في سطر مقروء في ملفها:
`# DENOM: <المجموعة> = <العدد> — <السبب>`. الإعلان مادة في الشجرة، مش استثناء في الكود.

  python3 tools/gate_denominators.py <tree>
  python3 tools/gate_denominators.py --selftest
كود الخروج: ٠ = كل بوابة بتعدّ الكون أو معلنة · ١ = فيه بوابة بمقام أصغر من غير إعلان.
"""
import os
import re
import sys
import tempfile

ASSETS = os.path.join('app', 'src', 'main', 'assets')
GATES = os.path.join('tools', 'gates.py')
GATE_DIR = os.path.join('tools', 'gate')
ASSET_LIT = re.compile(r'app/src/main/assets([/A-Za-z0-9_.\-]*[A-Za-z0-9_])?')
PIN_MAP = re.compile(r'Integrity\.(FILES|VOL_FILES|HADITH_FILES)')
DECL = re.compile(r'#\s*DENOM:\s*(\S+)\s*=\s*(\d+)\s*—\s*(.+)')
ENTRY = re.compile(r'GATES\.append\(\("(G\d+)",\s*"([^"]*)"')


def universe(root):
    d = os.path.join(root, ASSETS)
    if not os.path.isdir(d):
        return None
    n = 0
    for _dp, _dn, files in os.walk(d):
        n += len(files)
    return n


def _scope_count(root, sub):
    d = os.path.join(root, ASSETS, sub.lstrip('/'))
    if not os.path.isdir(d):
        return None
    n = 0
    for _dp, _dn, files in os.walk(d):
        n += len(files)
    return n


def gate_sources(root):
    """لكل معرّف بوابة: **جسم دالة البوابة بس** (+ ملفها في tools/gate لو بيفوّض).

    2026-12-14: النسخة الأولى كانت بتاخد النص لحد `GATES.append` اللي بعده، فكانت بتلمّ **كتل الكاناري**
    (`zzcanary.js` · `x.js` · `bomb.gz`) وتحسبها «نطاق البوابة» — فطلعت ١٠ بوابات حمرا غلط. الكاناري
    بيزرع ملفات وهمية ليتأكد إن البوابة بتحمرّ؛ مش نطاق عدّها. النطاق = جسم الدالة.
    """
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
        out[gid] = body + extra
    return out


def audit(root):
    uni = universe(root)
    if uni is None:
        return None, 'مفيش مجلد أصول في الشجرة — الكون مش مقيس'
    srcs = gate_sources(root)
    if srcs is None:
        return None, 'مفيش tools/gates.py — البوابات مش مقيسة'
    short = []
    declared = 0
    for gid, text in sorted(srcs.items()):
        m = DECL.search(text)
        if m:
            declared += 1
            continue
        lits = [x.group(0) for x in ASSET_LIT.finditer(text)]
        maps = set(PIN_MAP.findall(text))
        if not lits and not maps:
            continue          # بوابة مش بتعدّ أصول أصلًا (كود · بوابات · إعدادات)
        if maps:
            if len(maps) < 3:
                short.append((gid, 'خرائط بصمة ناقصة: ' + ','.join(sorted(maps)), 0, uni))
            continue
        best = 0
        for lit in lits:
            sub = lit[len('app/src/main/assets'):]
            n = _scope_count(root, sub)
            if n is None:
                continue
            best = max(best, n)
        if best and best < uni:
            short.append((gid, 'نطاق ' + str(best) + ' ملف', best, uni))
    if short:
        msg = '%d بوابة بتعدّ أقل من الكون (%d ملف) من غير إعلان: %s' % (
            len(short), uni,
            ' · '.join('%s (%s)' % (g, why) for (g, why, _b, _u) in short[:8]))
        return False, msg
    return True, 'كل بوابة بتعدّ الكون (%d ملف) أو معلنة مقامها (معلنة=%d)' % (uni, declared)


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

        # كاناري ١: بوابة بتفتح مجلد فرعي بس ⇒ لازم تفشل
        write('GATES.append(("G1", "x", _g1))\n'
              'def _g1(root):\n'
              '    d = "app/src/main/assets/data"\n'
              '    return True\n')
        g, msg = audit(td)
        print('== نطاق فرعي: %s — %s' % ('CAUGHT' if not g else 'MISSED', msg))
        ok = ok and not g
        # كاناري ٢: نفس البوابة بإعلان مقام ⇒ لازم تعدّي
        write('GATES.append(("G1", "x", _g1))\n'
              'def _g1(root):\n'
              '    # DENOM: data/*.js = 3 — البوابة بتقيس نصوص data بس، والباقي بايتات\n'
              '    d = "app/src/main/assets/data"\n'
              '    return True\n')
        g, msg = audit(td)
        print('== بإعلان: %s — %s' % ('PASS' if g else 'RED', msg))
        ok = ok and g
        # كاناري ٣: بوابة على الكون كله ⇒ لازم تعدّي
        write('GATES.append(("G2", "y", _g2))\n'
              'def _g2(root):\n'
              '    d = "app/src/main/assets"\n'
              '    return True\n')
        g, msg = audit(td)
        print('== الكون كله: %s — %s' % ('PASS' if g else 'RED', msg))
        ok = ok and g
        # كاناري ٤: شجرة بلا أصول ⇒ غير مقيسة، مش PASS
        empty = os.path.join(td, 'empty')
        os.makedirs(empty)
        g, msg = audit(empty)
        print('== شجرة بلا أصول: %s — %s' % ('CAUGHT' if not g else 'MISSED', msg))
        ok = ok and not g
    print('== النتيجة: %s' % ('كل الحالات صح' if ok else 'البوابة نفسها بايظة'))
    return 0 if ok else 1


if __name__ == '__main__':
    if '--selftest' in sys.argv:
        sys.exit(selftest())
    root = sys.argv[1] if len(sys.argv) > 1 else '.'
    good, why = audit(root)
    print(('PASS ' if good else ('N/A ' if good is None else 'FAIL ')) + why)
    sys.exit(0 if good else 1)
