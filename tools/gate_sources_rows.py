#!/usr/bin/env python3
# -*- coding: utf-8 -*-
"""G343 — بوابة: كل كتاب في الشجرة له صف في SOURCES.md، وكل صف له ملف موجود.
  python3 tools/gate_sources_rows.py
"""
# كسر التعادل في الأزواج المكررة (قرار main 2026-12-13، مسجّل هنا عشان ما يضيعش في رسالة):
#   ١) المفتاح الموجود في oi_books.json يكسب.
#   ٢) لو الاتنين موجودين: اللي عنده أقسام أكتر.
#   ٣) لو نفس عدد الأقسام (نفس ملف المصدر): المفتاح في مساحة `o` + الأكثر مراجع في MANIFEST_ALL.
# المطبَّق: fb166>fbari · z004>olc · ojl>umm · ibnqytibb>ojs · okg>ibnqydawa · okh>ibnqywabil
#           umdat>oumd (٢٦ مرجع مقابل ٢) · ojr>z043 · ojb>z077
import os, re, sys
ROOT = os.path.dirname(os.path.dirname(os.path.abspath(__file__)))
D = os.path.join(ROOT, 'app/src/main/assets/vol/data/oi_lz')
SRC = os.path.join(ROOT, 'SOURCES.md')
def main():
    txt = open(SRC, encoding='utf-8').read()
    rows = {}
    for m in re.finditer(r'^\| ([^|]+?) \| ([^|]*?) \| ([^|]*?) \| ([^|]*?) \| (\d+) \| (\d+) \|$', txt, re.M):
        rows[m.group(1).strip()] = m
    parts = sorted({re.match(r'^(.*?)\d\d\.lzma$', f).group(1) for f in os.listdir(D)
                    if f.endswith('.lzma') and not f.endswith('_idx.lzma') and re.match(r'^.+\d\d\.lzma$', f)})
    no_row = [k for k in parts if k not in rows]
    no_file = [k for k in rows if not os.path.exists(os.path.join(D, k + '01.lzma'))]
    no_lic = [k for k, m in rows.items() if m.group(4).strip() in ('', '—', '-')]
    no_src = [k for k, m in rows.items() if m.group(3).strip() in ('', '—', '-')]
    print('parts=%d rows=%d' % (len(parts), len(rows)))
    for label, lst in (('بلا صف', no_row), ('صف بلا ملف', no_file), ('صف بلا رخصة', no_lic), ('صف بلا مصدر', no_src)):
        print('  %s: %d %s' % (label, len(lst), lst[:8]))
    if not parts or not rows:
        print('MISSING — صفر أجزاء أو صفر صفوف')
        return 2
    bad = bool(no_row or no_file or no_lic or no_src)
    print('FAIL' if bad else 'PASS')
    return 1 if bad else 0
if __name__ == '__main__':
    sys.exit(main())
