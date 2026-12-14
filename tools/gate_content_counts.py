#!/usr/bin/env python3
# -*- coding: utf-8 -*-
"""G_CONTENT_COUNTS — `tools/content_counts.tsv` لازم يكون مطابق للمحتوى المشحون.

ليه (أمر main 2026-12-14): التستات بقت بتقارن أعداد المحتوى بمساواة صارمة مع ملف مولّد
(`tools/gen_content_counts.py` → `tools/content_counts.tsv`) بدل أرقام مكتوبة بالإيد.
**ومولّد محدش بيشغّله هو مصدر رقم بايت**: لو المحتوى اتغيّر والملف لأ، التست بيقارن
بماضٍ مش بحاضر، ويفضل أخضر وهو بيقيس غلط — وده بالظبط العطل اللي البوابة دي بتمنعه.

البوابة بتشغّل نفس أمر الـcheck اللي المؤلف شغّله، وبتحكم على كود الخروج بس.
"""
import os
import subprocess
import sys

GEN = os.path.join('tools', 'gen_content_counts.py')


def gate(root='.'):
    gen = os.path.join(root, GEN)
    if not os.path.exists(gen):
        return False, 'مفيش tools/gen_content_counts.py — المولّد مش موجود'
    tsv = os.path.join(root, 'tools', 'content_counts.tsv')
    if not os.path.exists(tsv):
        return False, 'مفيش tools/content_counts.tsv — التستات بتقارن بملف مش موجود'
    r = subprocess.run([sys.executable, gen, root, '--check'], capture_output=True, text=True)
    out = ((r.stdout or '') + (r.stderr or '')).strip().splitlines()
    head = out[0] if out else '(بلا مخرجات)'
    if r.returncode != 0:
        diff = ' · '.join(out[1:4])
        return False, 'الملف متأخر عن المحتوى: ' + head + ((' · ' + diff) if diff else '')
    rows = sum(1 for _ in open(tsv, encoding='utf-8'))
    if rows == 0:
        return False, 'الملف فاضي — صفر عدّادات مش نجاح'
    return True, 'المولّد مطابق · %d عدّاد · %s' % (rows, head)


def main(argv):
    root = argv[argv.index('--tree') + 1] if '--tree' in argv else '.'
    ok, msg = gate(root)
    print(('PASS - ' if ok else 'FAIL - ') + 'G_CONTENT_COUNTS: ' + msg)
    return 0 if ok else 1


if __name__ == '__main__':
    sys.exit(main(sys.argv[1:]))
