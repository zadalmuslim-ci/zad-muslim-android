#!/usr/bin/env python3
# -*- coding: utf-8 -*-
"""G712 — أقسام بمتن فاضي: تقرير أولًا، وبوابة لو اتشغّلت بـ--strict.

التعريفان جنب بعض، والفرق بينهم هو اللي بيتقال:
  · D1 «متن فاضي» — الرقم الخام: أي قسم متنـه فاضي. **مش عيب لوحده**: في كتب التراجم القسم ممكن
    يكون عنوان بنية («حرف الألف» · «باب كذا») أو إحالة، والنص ممكن يكون في العنوان (٩٩.٩٪ من الحالات).
  · D2 «عنوان مش بنية ونصه < ٦٠ حرف ومتنه فاضي» — ده العيب الحقيقي: المستخدم بيشوف سطر عنوان
    وتحته ورق. الحد ٦٠ هو نفس حد `OiSectionJoin.PARA` في التطبيق: العنوان ≥ ٦٠ حرف بيتعرض متن،
    فالحالات اللي تحت ٦٠ هي اللي بتفضل عنوان ومتنها فاضي.
  · D3 «عنوان فاضي ومتن فاضي» — صفحة بيضاء فعلًا. دي الوحيدة اللي مالهاش أي تفسير.

    python3 tools/gate_oi_empty_sections.py [tree]            # تقرير — كود الخروج ٠
    python3 tools/gate_oi_empty_sections.py [tree] --strict   # بوابة — تفشل لو D2 أو D3 > ٠
    python3 tools/gate_oi_empty_sections.py [tree] --json
"""
import glob
import json
import lzma
import os
import re
import sys

GID = 'G712'
STRUCT = re.compile(r'^\s*(?:[\(\[]?\s*)?(?:حرف|باب|فصل|كتاب|مقدمة|الخاتمة|خاتمة|ذكر من اسمه|الجزء|جزء|القسم|قسم)\b')
PARA = 60  # نفس OiSectionJoin.PARA في التطبيق
DIRS = ('app/src/main/assets/data/oi_lz', 'app/src/main/assets/vol/data/oi_lz')


def books(root):
    for base in DIRS:
        d = os.path.join(root, base)
        for f in sorted(glob.glob(os.path.join(d, '*.lzma'))):
            name = os.path.basename(f)
            if '_idx' in name:
                continue
            try:
                raw = lzma.decompress(open(f, 'rb').read(), format=lzma.FORMAT_AUTO).decode('utf-8', 'replace')
                m = re.search(r'DB\.oi\["([^"]+)"\]=', raw)
                if not m:
                    continue
                yield name, m.group(1), json.loads(raw[m.end():].rstrip().rstrip(';'))
            except Exception:
                continue


def scan(root):
    d1 = d2 = d3 = tot = nb = 0
    per = {}
    blanks = []
    for name, key, arr in books(root):
        nb += 1
        tot += len(arr)
        c2 = 0
        for i, s in enumerate(arr):
            t = (s[0] or '').strip()
            b = (s[1] or '').strip()
            if b:
                continue
            d1 += 1
            if not t:
                d3 += 1
                blanks.append({'file': name, 'key': key, 'section': i})
            elif not STRUCT.match(t) and len(t) < PARA:
                d2 += 1
                c2 += 1
        if c2:
            per[name] = c2
    return {'books': nb, 'sections': tot, 'D1': d1, 'D2': d2, 'D3': d3,
            'books_D2': len(per), 'top': sorted(per.items(), key=lambda x: -x[1])[:10],
            'blanks': blanks}


def main():
    args = [a for a in sys.argv[1:] if not a.startswith('--')]
    flags = [a for a in sys.argv[1:] if a.startswith('--')]
    root = args[0] if args else '.'
    r = scan(root)
    if '--json' in flags:
        print(json.dumps(r, ensure_ascii=False))
    else:
        print('كتب=%d · أقسام=%d' % (r['books'], r['sections']))
        print('D1 متن فاضي (خام)                = %d' % r['D1'])
        print('D2 عنوان مش بنية ونصه<%d ومتنه فاضي = %d في %d كتابًا' % (PARA, r['D2'], r['books_D2']))
        print('D3 عنوان ومتن فاضيين (صفحة بيضاء)  = %d' % r['D3'])
        for n, c in r['top']:
            print('   %-28s %d' % (n, c))
    if '--strict' in flags:
        bad = r['D2'] or r['D3']
        print('VERDICT %s' % ('FAIL' if bad else 'PASS'))
        return 1 if bad else 0
    print('REPORT (مش إلزامية — قول --strict لما تبقى بوابة)')
    return 0


if __name__ == '__main__':
    sys.exit(main())
