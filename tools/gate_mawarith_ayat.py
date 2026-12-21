#!/usr/bin/env python3
# -*- coding: utf-8 -*-
"""gate_mawarith_ayat.py — أي آية بتتعرض في حاسبة الميراث لازم تطابق `quran.js` ١٠٠٪.

ليه (٢١ ديسمبر ٢٠٢٦، مقاس): نص الآيات في `com.zad.mawarith/Sources.kt` كان مكتوب بالإيد، وطلع
ق:4:11 = 181/269 حرف من الآية (٦٧٪) — أي ٨٨ حرف ناقص، والآية بتقف عند «فَلِأُمِّهِ السُّدُسُ».
تطبيق بيعرض جزء آية كأنه الآية في مسألة ميراث = عيب بيوصل للمستخدم. البوابة دي بتمنع رجوعه:
المقارنة حرف بحرف بمصدر واحد (quran.js المشحون)، مش نسبة مقبولة.

  python3 tools/gate_mawarith_ayat.py            # على الشجرة
  python3 tools/gate_mawarith_ayat.py --root DIR
  python3 tools/gate_mawarith_ayat.py --canary   # يزرع أعطال ويتأكد إنها اتلقطت

rc: 0 = PASS · 1 = FAIL · 2 = NOT_MEASURED (مدخل غايب — مش فشل ومش نجاح)
"""
import json
import os
import re
import sys

HERE = os.path.dirname(os.path.abspath(__file__))
SRC_REL = os.path.join('app', 'src', 'main', 'java', 'com', 'zad', 'mawarith', 'Sources.kt')
QURAN_REL = os.path.join('app', 'src', 'main', 'assets', 'quran.js')


def root_from_argv():
    a = sys.argv[1:]
    for i, x in enumerate(a):
        if x == '--root' and i + 1 < len(a):
            return a[i + 1]
    for x in a:
        if not x.startswith('-') and os.path.isdir(x):
            return x
    return os.path.dirname(HERE)


def unescape(s):
    out = []
    i = 0
    while i < len(s):
        c = s[i]
        if c == '\\' and i + 1 < len(s):
            n = s[i + 1]
            if n == 'u' and i + 6 <= len(s):
                out.append(chr(int(s[i + 2:i + 6], 16)))
                i += 6
                continue
            out.append({'n': '\n', 't': '\t', '"': '"', '\\': '\\', '$': '$'}.get(n, n))
            i += 2
            continue
        out.append(c)
        i += 1
    return ''.join(out)


def load_quran(path):
    d = open(path, encoding='utf-8').read()
    i = d.index('DB.quran=')
    return json.loads(d[i + len('DB.quran='):].rstrip().rstrip(';'))


def verse(quran, ref):
    parts = ref.split(':')
    surah, ayah = parts[-2], parts[-1]
    return quran[int(surah) - 1]['v'][int(ayah) - 1]


def parse(src):
    """يرجّع [(const, ref, text, verified)] لكل آية مسجلة في Sources.kt."""
    refs = dict(re.findall(r'const val (Q\d+_\d+) = "(ق:\d+:\d+)"', src))
    pat = re.compile(r'add\((Q\d+_\d+),\s*SrcKind\.AYAH,\s*"((?:[^"\\]|\\.)*)",\s*"((?:[^"\\]|\\.)*)",\s*Verified\.(\w+)[^)]*\)')
    out = []
    for m in pat.finditer(src):
        out.append((m.group(1), refs.get(m.group(1), ''), unescape(m.group(3)), m.group(4)))
    return out


def compare(ayat, quran):
    """يرجّع (مطابق، رسايل الفشل). آية واحدة مختلفة = فشل كامل — مفيش نسبة مقبولة."""
    bad = []
    ok = 0
    for const, ref, text, ver in ayat:
        if not ref:
            bad.append('%s: مفيش مرجع آية في الثابت' % const)
            continue
        if ver != 'PRIMARY':
            bad.append('%s: درجته %s مش PRIMARY' % (const, ver))
        want = verse(quran, ref)
        if text == want:
            ok += 1
        else:
            n = 0
            while n < min(len(text), len(want)) and text[n] == want[n]:
                n += 1
            bad.append('%s (%s): %d/%d حرف — أول اختلاف عند %d' % (const, ref, n, len(want), n))
    return ok, bad


def main():
    root = root_from_argv()
    qp = os.path.join(root, QURAN_REL)
    sp = os.path.join(root, SRC_REL)
    if not os.path.isfile(qp):
        print('NOT_MEASURED — الملف غير موجود: %s' % QURAN_REL)
        return 2
    if not os.path.isfile(sp):
        print('NOT_MEASURED — الملف غير موجود: %s' % SRC_REL)
        return 2
    src = open(sp, encoding='utf-8').read()
    quran = load_quran(qp)
    ayat = parse(src)

    if '--canary' in sys.argv:
        caught = 0
        total = 3
        # ١) حرف واحد اتغيّر
        c = list(ayat)
        const, ref, text, ver = c[0]
        c[0] = (const, ref, text[:10] + ('\u064e' if text[10:11] != '\u064e' else '\u064f') + text[11:], ver)
        if compare(c, quran)[1]:
            caught += 1
        # ٢) نص آية اتحط مكان آية تانية
        c = list(ayat)
        c[0] = (c[0][0], c[0][1], c[1][2], c[0][3])
        if compare(c, quran)[1]:
            caught += 1
        # ٣) نص مبتور (الحالة اللي البوابة اتعملت عشانها)
        c = list(ayat)
        c[0] = (c[0][0], c[0][1], c[0][2][:len(c[0][2]) // 2], c[0][3])
        if compare(c, quran)[1]:
            caught += 1
        if caught == total:
            print('CANARY PASS — %d/%d عطل مزروع اتلقط (حرف · آية مكان آية · نص مبتور)' % (caught, total))
            return 0
        print('CANARY FAIL — %d/%d اتلقط' % (caught, total))
        return 1

    if not ayat:
        print('FAIL — صفر آية مسجلة في Sources.kt (بوابة بلا مدخلات مش بوابة)')
        return 1
    ok, bad = compare(ayat, quran)
    for b in bad:
        print('FAIL ' + b)
    if bad or ok != len(ayat):
        print('gate_mawarith_ayat = 0 — %d/%d — مطابقة حرف بحرف مع quran.js — measured' % (ok, len(ayat)))
        return 1
    print('gate_mawarith_ayat = %d — %d/%d — كل آية معروضة مطابقة حرف بحرف لـquran.js — measured' % (ok, ok, len(ayat)))
    return 0


if __name__ == '__main__':
    sys.exit(main())
