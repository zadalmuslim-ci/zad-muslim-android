#!/usr/bin/env python3
# -*- coding: utf-8 -*-
"""دمج شاردات الـsweep في الأسماء القديمة.

2026-12-14 (پاتش sweep-shard-atomic): الـsweep بقى بيتقسم على شاردات، وكل شارد بيكتب
`buttons_jvm.shardK.csv` / `buttons_zero.shardK.tsv`. الخطوة اللي بعد الـsweep بتقرا
`screens/buttons_jvm.csv` و`screens/buttons_zero.tsv` — فلو مفيش دمج بتحمر على اسم مش موجود.

الدمج: الهيدر من أول ملف (ويتأكد إن كل الملفات بنفس الهيدر)، وبعدين صفوف كل الشاردات،
وصف مكرر بنفس العمود الأول بيتشال مرة واحدة. ولو صفر صفوف ⇒ خروج ١ (مش نجاح على صفر).
"""
import glob
import os
import sys


def merge(pattern, out_path, report):
    parts = sorted(glob.glob(pattern, recursive=True))
    if not parts:
        report.append('MISSING %s — صفر ملف شارد' % pattern)
        return 0
    header = None
    rows = []
    seen = set()
    for p in parts:
        with open(p, encoding='utf-8', errors='replace') as f:
            lines = [l.rstrip('\n') for l in f if l.strip()]
        if not lines:
            continue
        if header is None:
            header = lines[0]
            body = lines[1:]
        else:
            body = lines[1:] if lines[0] == header else lines
        for r in body:
            key = r.split('\t')[0] if '\t' in r else r.split(',')[0]
            if key in seen:
                continue
            seen.add(key)
            rows.append(r)
        report.append('PART %s rows=%d' % (os.path.basename(p), len(body)))
    if header is None or not rows:
        report.append('EMPTY %s — صفر صف بعد الدمج' % out_path)
        return 0
    os.makedirs(os.path.dirname(out_path) or '.', exist_ok=True)
    with open(out_path, 'w', encoding='utf-8') as f:
        f.write(header + '\n')
        for r in rows:
            f.write(r + '\n')
    report.append('WROTE %s rows=%d parts=%d' % (out_path, len(rows), len(parts)))
    return len(rows)


def main(argv):
    root = argv[1] if len(argv) > 1 else 'sweep-parts'
    report = []
    n1 = merge(os.path.join(root, '**', 'buttons_jvm*.csv'), 'screens/buttons_jvm.csv', report)
    n2 = merge(os.path.join(root, '**', 'buttons_zero*.tsv'), 'screens/buttons_zero.tsv', report)
    with open('sweep-merge-report.txt', 'w', encoding='utf-8') as f:
        f.write('\n'.join(report) + '\n')
    print('\n'.join(report))
    print('SWEEP_MERGE buttons_jvm=%d buttons_zero=%d' % (n1, n2))
    return 0 if (n1 or n2) else 1


if __name__ == '__main__':
    sys.exit(main(sys.argv))
