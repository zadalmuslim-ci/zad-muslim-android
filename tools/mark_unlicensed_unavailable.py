#!/usr/bin/env python3
# -*- coding: utf-8 -*-
"""يعلّم كتب بلا رخصة موثّقة كـ`unavailable` — تفضل في الكتالوج، وتخرج من الشحنة.

قرار المالك 2026-12-13: أي كتاب بلا مصدر مرخّص **يتشال من الشحنة** لحد ما تثبت رخصة تسمح
بإعادة التوزيع. **مش بيتحذف**: الصف يفضل في `oi_books.json` بـ`unavailable: true` وسطر في
`note` بيقول السبب — فأول ما الرخصة تثبت يرجع بضربة واحدة.

  python3 tools/mark_unlicensed_unavailable.py . --keys hisn --why "بلا مصدر مرخّص"          # dry-run
  python3 tools/mark_unlicensed_unavailable.py . --keys hisn --why "…" --write
"""
import argparse
import io
import json
import os
import sys

BOOKS = os.path.join("app", "src", "main", "assets", "oi_books.json")


def main():
    ap = argparse.ArgumentParser()
    ap.add_argument('root', nargs='?', default='.')
    ap.add_argument('--keys', required=True)
    ap.add_argument('--why', default='بلا مصدر مرخّص — خارج الشحنة لحد ما الرخصة تثبت (قرار المالك 2026-12-13)')
    ap.add_argument('--write', action='store_true')
    ap.add_argument('--restore', action='store_true',
                    help='يرجّع الكتب للشحنة (يشيل unavailable) بعد ما الرخصة تتوثق')
    a = ap.parse_args()
    p = os.path.join(a.root, BOOKS)
    raw = io.open(p, encoding='utf-8').read()
    data = json.loads(raw)
    keys = [k.strip() for k in a.keys.split(',') if k.strip()]
    changed, already = [], []
    for b in data['books']:
        if a.restore and b.get('key') in keys:
            if not b.get('unavailable'):
                already.append(b['key'])
                continue
            if a.write:
                b.pop('unavailable', None)
            changed.append(b['key'])
            continue
        if b.get('key') in keys:
            if b.get('unavailable'):
                already.append(b['key'])
                continue
            if a.write:
                b['unavailable'] = True
                note = b.get('note') or ''
                if a.why not in note:
                    b['note'] = (note + '؛ ' if note else '') + a.why
            changed.append(b['key'])
    if a.write and changed:
        io.open(p, 'w', encoding='utf-8').write(json.dumps(data, ensure_ascii=False, indent=1) + '\n')
    print('هيتغيّر=%d (%s) · متعَلّم أصلًا=%d (%s) · %s' % (
        len(changed), ' '.join(changed) or '—', len(already), ' '.join(already) or '—',
        'اتكتب' if a.write else 'dry-run — مفيش كتابة'))
    return 0


if __name__ == '__main__':
    sys.exit(main())
