#!/usr/bin/env python3
# -*- coding: utf-8 -*-
"""يفحص معرّفات المصادر في الكتالوج: أي معرّف فيه جزء متكرّر (A.B.A.B. أو X.X).

العيب ده مش «مصدر مش موجود»: المعرّف مكتوب غلط، فالطلب 404 والأداة تحسبه غياب مصدر.
مقيس 2026-12-14: ٤ مدخلات من ٢٧٧ فيها بادئة مكرّرة (`bk110` · `tm140` · `oumd` · `umdat`)،
والتلات معرّفات المختلفة منهم نزلوا فعلًا بعد التطبيع.

  python3 tools/audit_catalogue_ids.py --root . [--tsv out.tsv]
كود الخروج: ٠ = صفر معرّف مكرّر · ١ = فيه · ٢ = مفيش كتالوج (MISSING).
"""
import argparse
import json
import os
import re
import sys

PAT = re.compile(r'\b\d{4}[A-Za-z][A-Za-z0-9]*(?:\.[A-Za-z0-9]+)+-ara\d(?:\.completed)?')


def source_id(book):
    lic = book.get('lic') or ''
    for mk in ('الملف:', 'معرّف OpenITI:'):
        i = lic.find(mk)
        if i >= 0:
            m = PAT.search(lic, i)
            if m:
                return m.group(0)
    m = PAT.search(lic)
    return m.group(0) if m else ''


def main():
    ap = argparse.ArgumentParser()
    ap.add_argument('--root', default='.')
    ap.add_argument('--tsv', default='')
    a = ap.parse_args()
    p = os.path.join(a.root, 'app/src/main/assets/oi_books.json')
    if not os.path.isfile(p):
        print('MISSING — مفيش oi_books.json')
        return 2
    books = json.load(open(p, encoding='utf-8')).get('books') or []
    rows = []
    withid = 0
    for b in books:
        sid = source_id(b)
        if not sid:
            continue
        withid += 1
        parts = sid.split('.')
        kind = ''
        if len(parts) >= 4 and parts[0] == parts[2] and parts[1] == parts[3]:
            kind = 'A.B.A.B.'
        else:
            for i in range(len(parts) - 1):
                if parts[i] == parts[i + 1] and len(parts[i]) > 2:
                    kind = 'X.X'
                    break
        if kind:
            rows.append((b['key'], sid, kind))
    if a.tsv:
        with open(a.tsv, 'w', encoding='utf-8') as f:
            f.write('book\tsource_id\tkind\n')
            for r in rows:
                f.write('\t'.join(r) + '\n')
    print('كتب بمعرّف مصدر=%d · معرّفات مكرّرة=%d' % (withid, len(rows)))
    for r in rows:
        print('  %-14s %-9s %s' % r)
    return 0 if not rows else 1


if __name__ == '__main__':
    sys.exit(main())
