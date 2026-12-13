#!/usr/bin/env python3
# -*- coding: utf-8 -*-
"""سنة وفاة المؤلف: من المصدر، مش من التخمين — ومن ملاحظة حرّة في `note`.

المشكلة: الكتالوج مالوش حقل سنة. السنة مدفونة في `note` كنص حرّ («ت 774هـ»)، وصفوف
كتير `note` بتاعها فاضي أو بلا رقم، فالسنة مش موجودة في البيانات أصلًا.

الحل المقيس هنا: المصدر نفسه شايل سنة الوفاة في اسم ملف OpenITI — `0774IbnKathir.…`
(سنة هجرية بأربع أرقام قبل اسم المؤلف). دي بيانات المصدر، مش استنتاج: بتتقرا من `lic`.
والسنة اللي في `note` بتبقى شاهد تاني، والاتفاق/الاختلاف بيتسجّل.

الطبقات:
  L1  `year_file`  = بادئة اسم ملف OpenITI (مصدر، قابل للتوليد في CI)
  L2  `year_note`  = أول «ت NNNهـ» في note
  L3  الحكم: AGREE · DISAGREE · FILE_ONLY · NOTE_ONLY · MULTI_AUTHOR · NONE
الاختلاف مش بيتحلّ بالتخمين: بيتكتب في التقرير ويتحاكم بمصدر تراجم.

الاستخدام: python3 tools/catalogue_years.py [--src /tmp/oi_meta.tsv]
كود الخروج: ٠ = تقرير اتكتب · ١ = فيه صف بلا سنة خالص (بيتطبع بالاسم)
"""
import argparse, collections, json, os, re, sys

HERE = os.path.dirname(os.path.dirname(os.path.abspath(__file__)))
CAT = os.path.join(HERE, 'app', 'src', 'main', 'assets', 'oi_books.json')
AR = '٠١٢٣٤٥٦٧٨٩'
NOTE_Y = re.compile(r'ت\s*([٠-٩0-9]{2,4})\s*هـ')
FILE_Y = re.compile(r'(\d{4})[A-Z][A-Za-z]+\.')


def ar2en(s):
    return ''.join(str(AR.index(c)) if c in AR else c for c in s)


def main():
    ap = argparse.ArgumentParser()
    ap.add_argument('--src', default='')
    a = ap.parse_args()
    books = json.load(open(CAT, encoding='utf-8'))['books']
    rows = []
    for x in books:
        note = ar2en(str(x.get('note') or ''))
        lic = str(x.get('lic') or '')
        ny = sorted(set(NOTE_Y.findall(note)))
        fy = sorted(set(FILE_Y.findall(lic)))
        yn = ny[0] if len(ny) == 1 else ''
        yf = fy[0] if len(fy) == 1 else ''
        if len(ny) > 1:
            v = 'MULTI_AUTHOR'
        elif yn and yf:
            v = 'AGREE' if yn.lstrip('0') == yf.lstrip('0') else 'DISAGREE'
        elif yf:
            v = 'FILE_ONLY'
        elif yn:
            v = 'NOTE_ONLY'
        else:
            v = 'NONE'
        # قاعدة المالك (2026-12-14): note أولاً، وبادئة اسم الملف احتياطي، والاختلاف يتسجّل مش يتخفي.
        if yn and yf and yn.lstrip('0') == yf.lstrip('0'):
            used, src = yn, 'note=file'
        elif yn:
            used, src = yn, 'note'
        elif yf:
            used, src = yf, 'file'
        else:
            used, src = '', 'none'
        rows.append(dict(key=x['key'], name=x.get('name', ''), cat=x.get('cat', ''),
                         year_file=yf, year_note=yn, year_used=used, year_source=src, verdict=v))
    out = os.path.join(HERE, 'tools', 'CATALOGUE_YEARS.tsv')
    with open(out, 'w', encoding='utf-8') as f:
        f.write('key\tcat\tname\tyear_used\tyear_source\tyear_file\tyear_note\tverdict\n')
        for r in rows:
            f.write('%s\t%s\t%s\t%s\t%s\t%s\t%s\t%s\n' % (r['key'], r['cat'], r['name'], r['year_used'],
                                                              r['year_source'], r['year_file'], r['year_note'], r['verdict']))
    c = collections.Counter(r['verdict'] for r in rows)
    have = len(rows) - c['NONE']
    print('كتبت %s · صفوف=%d · بسنة=%d · بلا سنة=%d' % (out, len(rows), have, c['NONE']))
    import collections as _c
    print('  مصدر السنة: ' + ' · '.join('%s=%d' % (k, n) for k, n in _c.Counter(r['year_source'] for r in rows).most_common()))
    for k in ('AGREE', 'DISAGREE', 'FILE_ONLY', 'NOTE_ONLY', 'MULTI_AUTHOR', 'NONE'):
        if c[k]:
            print('  %-12s %d' % (k, c[k]))
    for r in rows:
        if r['verdict'] in ('DISAGREE', 'MULTI_AUTHOR'):
            print('  %-12s %-28s ملف=%s ملاحظة=%s' % (r['verdict'], r['key'][:28], r['year_file'], r['year_note']))
    print('  بلا سنة: ' + ', '.join(r['key'] for r in rows if r['verdict'] == 'NONE'))
    return 1 if c['NONE'] else 0


if __name__ == '__main__':
    sys.exit(main())
