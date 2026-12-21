#!/usr/bin/env python3
# -*- coding: utf-8 -*-
"""gen_mawarith_ayat.py — نصوص الآيات في `com.zad.mawarith/Sources.kt` تتولّد من quran.js المشحون.

ليه (٢١ ديسمبر ٢٠٢٦): الكود كان فيه نص مكتوب بالإيد لنفس الآيات، وطلع **مبتور**: ق:4:11 بتقف عند
«فَلِأُمِّهِ السُّدُسُ» والآية كمّلة «مِن بَعْدِ وَصِيَّةٍ يُوصِي بِهَا أَوْ دَيْنٍ» — يعني التطبيق
بيعرض جزء الآية كأنه الآية في مسألة ميراث. الحل الجذري: مصدر واحد. النص بيتولّد من نفس الملف
اللي التطبيق بيشحنه، فمستحيل يختلفوا.

  python3 tools/gen_mawarith_ayat.py            # يكتب المقطع
  python3 tools/gen_mawarith_ayat.py --check    # يقارن بس، rc=1 لو مختلف
"""
import json
import os
import sys

ROOT = os.path.dirname(os.path.dirname(os.path.abspath(__file__)))
QURAN = os.path.join(ROOT, 'app', 'src', 'main', 'assets', 'quran.js')
SRC = os.path.join(ROOT, 'app', 'src', 'main', 'java', 'com', 'zad', 'mawarith', 'Sources.kt')
START = '// ==== AYAT_BLOCK_START'
END = '// ==== AYAT_BLOCK_END'

# (ثابت الكوتلن، السورة، الآية، العنوان)
AYAT = [
    ('Q4_11', 4, 11, 'سورة النساء — الآية 11'),
    ('Q4_12', 4, 12, 'سورة النساء — الآية 12'),
    ('Q4_176', 4, 176, 'سورة النساء — الآية 176'),
    ('Q4_7', 4, 7, 'سورة النساء — الآية 7'),
    ('Q4_33', 4, 33, 'سورة النساء — الآية 33'),
]


def load_quran(path=QURAN):
    d = open(path, encoding='utf-8').read()
    i = d.index('DB.quran=')
    return json.loads(d[i + len('DB.quran='):].rstrip().rstrip(';'))


def verse(quran, surah, ayah):
    s = quran[surah - 1]
    if s['n'] != surah:
        raise ValueError('ترتيب السور مختلف عند %d' % surah)
    return s['v'][ayah - 1]


def kq(s):
    out = []
    for ch in s:
        if ch == '\\':
            out.append('\\\\')
        elif ch == '"':
            out.append('\\"')
        elif ch == '$':
            out.append('\\$')
        elif ch == '\u00a0':
            out.append('\\u00a0')
        elif ch == '\n':
            out.append('\\n')
        else:
            out.append(ch)
    return ''.join(out)


def block(quran):
    lines = [START + ' — مولّد من app/src/main/assets/quran.js · tools/gen_mawarith_ayat.py']
    for const, surah, ayah, title in AYAT:
        lines.append('        add(%s, SrcKind.AYAH, "%s (نص المصحف المشحون · رواية حفص)", "%s", Verified.PRIMARY, QURAN_URL)'
                     % (const, title, kq(verse(quran, surah, ayah))))
    lines.append('        ' + END)
    return '\n'.join(lines)


def main():
    check = '--check' in sys.argv
    if not os.path.isfile(QURAN):
        print('NOT_MEASURED — الملف غير موجود: %s' % QURAN)
        return 2
    src = open(SRC, encoding='utf-8').read()
    a = src.find(START)
    b = src.find(END)
    if a < 0 or b < 0 or b < a:
        print('FAIL — مفيش علامات المقطع في Sources.kt')
        return 1
    b = src.index('\n', b)
    new = src[:a] + block(load_quran()) + src[b:]
    if check:
        if new == src:
            print('AYAT_BLOCK_OK — المقطع مطابق لما يولّده quran.js')
            return 0
        print('FAIL — المقطع مختلف عن مخرَج المولّد')
        return 1
    open(SRC, 'w', encoding='utf-8').write(new)
    print('AYAT_BLOCK_WRITTEN — %d آية من quran.js' % len(AYAT))
    return 0


if __name__ == '__main__':
    sys.exit(main())
