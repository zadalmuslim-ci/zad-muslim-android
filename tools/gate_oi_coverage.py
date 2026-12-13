#!/usr/bin/env python3
# -*- coding: utf-8 -*-
"""G341 — G-COVER — كل مفتاح في assets/MISSING_BOOKS.txt له جزء مبني أو استبعاد مكتوب بسببه.
السبب الجذري: نطاقات بناء متداخلة سابت ١٢ كتاب بلا جزء، والعدّاد قال ٢٧٥ صف فبان كأنه كامل.
  python3 tools/gate_oi_coverage.py [--selftest]
صفر مدخلات = MISSING مش PASS.
"""
import argparse, os, sys
ROOT = os.path.dirname(os.path.dirname(os.path.abspath(__file__)))
D = os.path.join(ROOT, 'app/src/main/assets/vol/data/oi_lz')
MB = os.path.join(ROOT, 'app/src/main/assets/MISSING_BOOKS.txt')
EXC = os.path.join(ROOT, 'tools/OI_EXCLUSIONS.tsv')
def run(d=D, keys=None):
    keys = [l.strip() for l in open(MB, encoding='utf-8') if l.strip()] if keys is None else keys
    exc = {}
    if os.path.exists(EXC):
        for l in open(EXC, encoding='utf-8'):
            if l.startswith('#') or not l.strip(): continue
            p = l.rstrip('\n').split('\t')
            if len(p) >= 2: exc[p[0]] = p[1]
    miss = [k for k in keys if not os.path.exists(os.path.join(d, k + '01.lzma')) and k not in exc]
    return len(keys), len(exc), miss
def main():
    ap = argparse.ArgumentParser(); ap.add_argument('--selftest', action='store_true'); a = ap.parse_args()
    if a.selftest:
        import tempfile
        tmp = tempfile.mkdtemp()
        keys = ['admuf', 'ansab']
        n, e, miss = run(d=tmp, keys=keys)
        print('CANARY: مجلد بلا أجزاء ⇒ keys=%d missing=%d %s' % (n, len(miss), miss))
        return 0 if miss else 1
    n, e, miss = run()
    print('G-COVER keys=%d excluded=%d missing=%d' % (n, e, len(miss)))
    for k in miss[:10]: print('  MISSING', k)
    if n == 0: print('MISSING — قايمة المفاتيح فاضية'); return 2
    print('PASS' if not miss else 'FAIL')
    return 0 if not miss else 1
if __name__ == '__main__':
    sys.exit(main())
