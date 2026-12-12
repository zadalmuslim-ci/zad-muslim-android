#!/usr/bin/env python3
# -*- coding: utf-8 -*-
"""مراجعة صفوف second-copy الـ14: مين الهدف، هل الهدف ظاهر، وهل المتن المشحون نفس العمل."""
import json
import lzma
import os
import re

CAT = 'app/src/main/assets/oi_books.json'
A = 'app/src/main/assets'
d = json.load(open(CAT, encoding='utf-8'))
by = {b['key']: b for b in d['books']}


def hid(b):
    return b.get('hidden') is True or str(b.get('hidden')) == 'true'


led = {}
for line in open('tools/HIDDEN.tsv', encoding='utf-8'):
    if line.startswith('#') or not line.strip():
        continue
    c = line.rstrip('\n').split('\t')
    if c[0] == 'key':
        continue
    led[c[0]] = c


def head_of(path, lz=False):
    p = os.path.join(A, path)
    if not os.path.isfile(p):
        return '(مش موجود)'
    if lz:
        raw = lzma.decompress(open(p, 'rb').read(), format=lzma.FORMAT_ALONE).decode('utf-8', 'replace')
    else:
        raw = open(p, encoding='utf-8').read()
    raw = re.sub(r'\s+', ' ', raw)
    return raw[:150]


rows = [k for k, v in led.items() if v[2] == 'second-copy']
print('second-copy rows:', len(rows))
for k in sorted(rows):
    v = led[k]
    targets = v[3].split('→', 1)[1].split(',')
    info = []
    for t in targets:
        tb = by.get(t)
        if tb is None:
            info.append('%s=(مش في الكتالوج)' % t)
            continue
        info.append('%s=%s%s' % (t, 'ظاهر' if not hid(tb) else 'مخفي',
                                 '' if not hid(tb) else '(%s)' % led.get(t, ['', '', '?'])[2]))
    own = v[5]
    print('%-58s | %-28s | هدف: %s | متنه: %s' % (k[:56], by[k]['name'][:26], ' · '.join(info), own or '—'))

print('\n--- الصفوف اللي متنها مشحون: هو نفس عمل الهدف؟')
for k in ['data:أسباب النزول', 'data:الأربعون النووية',
          'data:المقدمة الجزرية في التجويد لابن الجزري (المتوفى ٨٣٣هـ)',
          'data:أبواب الطهارة من «شرح العمدة في الفقه» لشيخ الإسلام ابن تيمية (ت ٧٢٨هـ']:
    v = led[k]
    f = v[5].split(';')[0]
    print('\n%s\n  ملفه: %s\n  أوله: %s' % (k, f, head_of(f)))
    t = v[3].split('→', 1)[1].split(',')[0]
    tb = by[t]
    if tb.get('src') == 'direct':
        tf = (tb.get('files') or [''])[0]
        print('  الهدف %s ملفه: %s\n  أوله: %s' % (t, tf, head_of(tf)))
    else:
        key = tb['key']
        p = 'vol/data/oi_lz/%s01.lzma' % key
        print('  الهدف %s ملفه: %s\n  أوله: %s' % (t, p, head_of(p, lz=True)))
