#!/usr/bin/env python3
# -*- coding: utf-8 -*-
"""subset_fonts.py — يقصّ الخطوط على الحروف المستخدمة فعلًا في التطبيق.

القياس (2026-12-13، pyftsubset على 248 حرفًا مستخدمًا في كل أصول النصوص، والمصحف على 148 حرفًا في quran.js):

  خط                          قبل        بعد      مضغوط قبل   مضغوط بعد
  KFGQPCUthmanicScriptHAFS  301,356    193,172     147,769      101,808   ← **ممنوع يتحفظ** قبل تحقق بصري
  NotoNaskhArabicVar        307,592    129,704     158,113       69,994
  ReadexProVar              278,544    141,552     151,829       83,905
  DejaVuSans-Subset           2,864      1,976       1,825        1,171
  NotoSansEgyptianHieroglyphs 3,100        944       2,205          479
  ------------------------------------------------------------------------------
  الإجمالي                                            461,741      257,357   ⇒ −204,384 بايت

خط المصحف مش بيتقصّ افتراضيًا: أي حرف ناقص = صفحة مكسورة. للتجربة:
  python3 tools/subset_fonts.py --tree app/src/main/assets/fonts --include-mushaf
وبعدها لازم مقارنة صفحة كاملة قبل/بعد على الجهاز.

بعد أي قصّ: `python3 tools/pin_sync.py .` عشان بصمات Integrity.kt تتزامن.
"""
import argparse
import glob
import os
import shutil
import subprocess
import sys
import zlib

TEXT_EXT = ('.js', '.json', '.txt', '.tsv')


def used_chars(tree):
    chars = set()
    root = os.path.dirname(tree)
    for r, d, fs in os.walk(root):
        for x in fs:
            if os.path.splitext(x)[1].lower() in TEXT_EXT:
                chars |= set(open(os.path.join(r, x), encoding='utf-8', errors='ignore').read())
    return ''.join(sorted(chars)) + '0123456789'


def quran_chars(tree):
    p = os.path.join(os.path.dirname(tree), 'quran.js')
    return ''.join(sorted(set(open(p, encoding='utf-8', errors='ignore').read())))


def main():
    ap = argparse.ArgumentParser()
    ap.add_argument('--tree', default='app/src/main/assets/fonts')
    ap.add_argument('--include-mushaf', action='store_true')
    ap.add_argument('--dry-run', action='store_true')
    a = ap.parse_args()

    allc = used_chars(a.tree)
    qc = quran_chars(a.tree)
    tmp = '/tmp/usedchars.txt'
    open(tmp, 'w', encoding='utf-8').write(allc)
    qtmp = '/tmp/qurchars.txt'
    open(qtmp, 'w', encoding='utf-8').write(qc)
    print('chars used: %d  (quran: %d)' % (len(allc), len(qc)))

    before = after = 0
    for f in sorted(glob.glob(os.path.join(a.tree, '*.ttf'))):
        b = os.path.basename(f)
        if 'KFGQPC' in b and not a.include_mushaf:
            print('%-40s SKIP (مصحف — محتاج تحقق بصري)' % b)
            continue
        cs = qtmp if 'KFGQPC' in b else tmp
        out = f + '.subset'
        r = subprocess.run(['pyftsubset', f, '--output-file=' + out, '--text-file=' + cs,
                            '--layout-features=*', '--glyph-names', '--notdef-outline',
                            '--name-IDs=*', '--recalc-bounds'], capture_output=True, text=True)
        if r.returncode:
            print('FAIL %s: %s' % (b, r.stderr.strip()[:200]))
            continue
        o = open(f, 'rb').read()
        n = open(out, 'rb').read()
        cb, cn = len(zlib.compress(o, 9)), len(zlib.compress(n, 9))
        before += cb
        after += cn
        print('%-40s %8d -> %8d  (deflate %7d -> %7d)' % (b, len(o), len(n), cb, cn))
        if not a.dry_run:
            os.replace(out, f)
        else:
            os.remove(out)
    print('deflate total: %d -> %d  (saved %d)' % (before, after, before - after))
    print('الخطوة اللي بعدها: python3 tools/pin_sync.py .')
    return 0


if __name__ == '__main__':
    sys.exit(main())
