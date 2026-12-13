#!/usr/bin/env python3
# -*- coding: utf-8 -*-
"""assets_uncatalogued.py — أي ملف كتب في الأصول بلا مفتاح في الكتالوج، وأي تغيير في النص القرآني.

**القاعدة (2026-12-14، بعد بلاغ غلط مني):** الكتالوج بيمسّك **بالبادئة** مش باسم الملف.
`dimashq02.lzma` بيخص المفتاح `dimashq`. أي فحص بيقارن الاسم الكامل بيفشل ويطلّع كل كتاب
مقسّم مجلدات كأنه «مش في الكتالوج». القاعدة هنا: أطول مفتاح الكتالوج بادئةً لاسم الملف.

**والملفات الحرجة** (النص القرآني · التفاسير · الأحاديث) بتتقاس بالحجم والبصمة، وأي تغيير
بيطلع في السطر، مش بيتخبّى في فرق إجمالي.

  python3 tools/assets_uncatalogued.py [TREE] [--tsv PATH]
كود الخروج: 0 لو مفيش ملف بلا مفتاح، 1 لو فيه.
"""
import hashlib
import json
import os
import sys

CRITICAL_PREFIX = ('had_', 'taf', 'tafsir')
CRITICAL_EXACT = ('quran.js', 'quran_pages.json', 'mushaf_pages.pack')


def catalog_keys(assets):
    p = os.path.join(assets, 'oi_books.json')
    if not os.path.isfile(p):
        return []
    d = json.load(open(p, encoding='utf-8'))
    books = d if isinstance(d, list) else d.get('books', [])
    return sorted({str(b['key']) for b in books if b.get('key')}, key=len, reverse=True)


def owner(fn, keys):
    base = fn[:-5] if fn.endswith('.lzma') else fn
    if base.endswith('_idx'):
        return base[:-4] + '_idx'
    for k in keys:
        if base.startswith(k):
            return k
    return None


def main(argv):
    tree = argv[0] if argv else '.'
    tsv = None
    if '--tsv' in argv:
        tsv = argv[argv.index('--tsv') + 1]
    assets = os.path.join(tree, 'app/src/main/assets')
    keys = catalog_keys(assets)
    lz = os.path.join(assets, 'vol/data/oi_lz')
    rows = []
    volumes = []
    if os.path.isdir(lz):
        for f in sorted(os.listdir(lz)):
            if not f.endswith('.lzma') or f.endswith('_idx.lzma'):
                continue
            volumes.append(f)
            if owner(f, keys) is None:
                rows.append((os.path.getsize(os.path.join(lz, f)), 'vol/data/oi_lz/' + f))
    crit = []
    for dp, _dn, fn in os.walk(assets):
        for f in fn:
            if f in CRITICAL_EXACT or f.startswith(CRITICAL_PREFIX):
                p = os.path.join(dp, f)
                h = hashlib.sha256(open(p, 'rb').read()).hexdigest()
                crit.append((os.path.relpath(p, assets), os.path.getsize(p), h))
    print('مجلدات=%d · مفاتيح الكتالوج=%d · بلا مفتاح=%d · بايت=%d' % (
        len(volumes), len(keys), len(rows), sum(s for s, _ in rows)))
    for s, p in sorted(rows, reverse=True):
        print('  %d\t%s' % (s, p))
    print('ملفات حرجة=%d · بايت=%d' % (len(crit), sum(s for _p, s, _h in crit)))
    if tsv:
        with open(tsv, 'w', encoding='utf-8') as f:
            f.write('kind\tpath\tbytes\tsha256\n')
            for s, p in sorted(rows, reverse=True):
                f.write('UNCATALOGUED\t%s\t%d\t\n' % (p, s))
            for p, s, h in sorted(crit):
                f.write('CRITICAL\t%s\t%d\t%s\n' % (p, s, h))
    return 1 if rows else 0


if __name__ == '__main__':
    sys.exit(main(sys.argv[1:]))
