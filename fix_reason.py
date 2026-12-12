#!/usr/bin/env python3
# -*- coding: utf-8 -*-
"""تصحيح الدليل: «corpus-only» كانت بتقول إن المتن في zad_corpus.pack — والمانيفست خطة مش محتوى.
بقى «no-text-in-tree»: مفيش ملف متن في الشجرة، والمسار في tools/MANIFEST_ALL.tsv مجرد أثر."""
import io
import sys

LED = 'tools/HIDDEN.tsv'
NOTE = ('مفيش ملف متن في الشجرة: لا في أصول الـAPK ولا في corpus/archive. المسار مذكور في '
        'tools/MANIFEST_ALL.tsv (باك اتبنى بره الشجرة) — والمانيفست خطة، والملف نفسه مش هنا، '
        'فمفيش متن يتفتح. الصف مخفي لحد ما المتن يدخل الشجرة.')

rows = []
for line in open(LED, encoding='utf-8'):
    if line.startswith('#'):
        rows.append(line)
        continue
    c = line.rstrip('\n').split('\t')
    if c[0] == 'key':
        rows.append(line)
        continue
    if len(c) >= 7 and c[2] == 'corpus-only':
        c[2] = 'no-text-in-tree'
        c[3] = c[3].replace('pack→', 'manifest→', 1)
        c[6] = NOTE
    rows.append('\t'.join(c) + '\n')

out = ''.join(rows)
out = out.replace('# reason: alias · second-copy · screen · corpus-only · archive-only',
                  '# reason: alias · second-copy · screen · no-text-in-tree · archive-only')
io.open(LED, 'w', encoding='utf-8').write(out)
print('ledger rewritten:', sum(1 for l in out.splitlines() if '\tno-text-in-tree\t' in l), 'rows')
