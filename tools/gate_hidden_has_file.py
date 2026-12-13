#!/usr/bin/env python3
# -*- coding: utf-8 -*-
"""G342 — G-HIDDEN — كتاب مخفي وملفه موجود = FAIL. الإخفاء مش أداة معالجة.
الاستثناء الوحيد: المفاتيح المتروكة في أزواج مكررة (مسجّلة هنا بسببها).
  python3 tools/gate_hidden_has_file.py [--selftest]
"""
import argparse, json, os, sys
ROOT = os.path.dirname(os.path.dirname(os.path.abspath(__file__)))
D = os.path.join(ROOT, 'app/src/main/assets/vol/data/oi_lz')
DUP = {'fbari': 'مكرر fb166', 'olc': 'مكرر z004', 'umm': 'مكرر ojl', 'ojs': 'مكرر ibnqytibb',
       'ibnqydawa': 'مكرر okg', 'okh': 'مكرر ibnqywabil', 'oumd': 'مكرر umdat', 'z043': 'مكرر ojr',
       'z077': 'مكرر ojb'}
def run(cat_path=None, d=D):
    cat_path = cat_path or os.path.join(ROOT, 'app/src/main/assets/oi_books.json')
    books = json.load(open(cat_path, encoding='utf-8'))['books']
    bad = [b['key'] for b in books
           if b.get('hidden') and not b.get('alias') and b['key'] not in DUP
           and os.path.exists(os.path.join(d, b['key'] + '01.lzma'))]
    return len(books), len(DUP), bad
def main():
    ap = argparse.ArgumentParser(); ap.add_argument('--selftest', action='store_true'); a = ap.parse_args()
    if a.selftest:
        import tempfile
        tmp = tempfile.mkdtemp(); os.makedirs(os.path.join(tmp, 'd'), exist_ok=True)
        open(os.path.join(tmp, 'd', 'admuf01.lzma'), 'wb').write(b'x')
        cp = os.path.join(tmp, 'cat.json')
        json.dump({'books': [{'key': 'admuf', 'hidden': True}]}, open(cp, 'w'))
        n, e, bad = run(cat_path=cp, d=os.path.join(tmp, 'd'))
        print('CANARY: كتاب مخفي وملفه موجود ⇒ bad=%d %s' % (len(bad), bad))
        return 0 if bad else 1
    n, e, bad = run()
    print('G-HIDDEN books=%d duplicate_exceptions=%d bad=%d' % (n, e, len(bad)))
    for k in bad[:10]: print('  FAIL', k)
    if n == 0: print('MISSING — كتالوج فاضي'); return 2
    print('PASS' if not bad else 'FAIL')
    return 0 if not bad else 1
if __name__ == '__main__':
    sys.exit(main())
