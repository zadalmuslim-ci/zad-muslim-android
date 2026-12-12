#!/usr/bin/env python3
# -*- coding: utf-8 -*-
"""بوابة FOOTNOTE_SPANS.tsv — القايمة مطابقة للمولّد، وكل span جوه حدوده، وصفر تداخل.

تفشل لو:
  · عدد الأسطر مختلف عن اللي المولّد بيطلّعه من نفس الشجرة (قايمة قديمة أو معدّلة بالإيد)
  · span خارج حدود متن القسم، أو from >= to
  · spanين متداخلين في نفس (key, vol, sec)
  · سطر مش موجود في الشجرة (كتاب/مجلد/قسم مش موجود)

  python3 tools/gate_footnote_spans.py <tree>
"""
import json, lzma, os, re, sys
sys.path.insert(0, os.path.dirname(os.path.abspath(__file__)))
from gen_footnote_spans import spans_in, rows_of

TSV = os.path.join('tools', 'FOOTNOTE_SPANS.tsv')


def main(root='.'):
    p = os.path.join(root, TSV)
    if not os.path.isfile(p):
        print('FAIL — مفيش %s' % TSV); return 1
    D = os.path.join(root, 'app/src/main/assets/vol/data/oi_lz')
    L = [l.rstrip('\n').split('\t') for l in open(p, encoding='utf-8') if l.strip()]
    if L[0][0] != 'key':
        print('FAIL — رأس الملف مش key'); return 1
    rows = L[1:]
    problems = []
    by = {}
    for c in rows:
        if len(c) != 6:
            problems.append('سطر ناقص الأعمدة: %s' % c[:2]); continue
        k, v, s, a, b = c[0], int(c[1]), int(c[2]), int(c[3]), int(c[4])
        by.setdefault((k, v, s), []).append((a, b))
    # خريطة (key, vol) → اسم الملف الحقيقي: الأصفار البادئة في الاسم مش بتتحوّل لرقم
    real = {}
    for fn in os.listdir(D):
        if fn.endswith('.lzma') and not fn.endswith('_idx.lzma'):
            mm = re.match(r'^(.+?)(\d+)\.lzma$', fn)
            if mm:
                real[(mm.group(1), int(mm.group(2)))] = os.path.join(D, fn)
    cache = {}
    for (k, v, s), rngs in by.items():
        f = real.get((k, v), '')
        if not os.path.isfile(f):
            problems.append('%s%d: الملف مش موجود' % (k, v)); continue
        if f not in cache:
            try:
                cache[f] = rows_of(f)
            except Exception as e:
                problems.append('%s: فك الملف فشل' % f); continue
        obj = cache[f]
        if s >= len(obj):
            problems.append('%s%d[%d]: القسم مش موجود' % (k, v, s)); continue
        body = obj[s][1] or ''
        rngs.sort()
        prev = -1
        for a, b in rngs:
            if a < 0 or b <= a or b > len(body):
                problems.append('%s%d[%d]: span خارج الحدود (%d..%d من %d)' % (k, v, s, a, b, len(body)))
            if a < prev:
                problems.append('%s%d[%d]: تداخل عند %d' % (k, v, s, a))
            prev = b
    # مطابقة المولّد
    files = {}
    for f in sorted(os.listdir(D)):
        if f.endswith('.lzma') and not f.endswith('_idx.lzma'):
            m = re.match(r'^(.+?)(\d+)\.lzma$', f)
            if m:
                files.setdefault(m.group(1), []).append((int(m.group(2)), f))
    fresh = 0
    for k in files:
        for v, f in sorted(files[k]):
            try:
                obj = rows_of(os.path.join(D, f))
            except Exception:
                continue
            for r in obj:
                fresh += len(spans_in(r[1] or ''))
    if fresh != len(rows):
        problems.append('العدد مختلف عن المولّد: الملف %d · المولّد %d' % (len(rows), fresh))
    print('G_FOOTNOTE_SPANS: %d span · %d كتاب · المولّد %d · مشاكل %d'
          % (len(rows), len({c[0] for c in rows}), fresh, len(problems)))
    for x in problems[:8]:
        print('  FAIL ' + x)
    print('RESULT: ' + ('FAIL' if problems else 'PASS'))
    return 1 if problems else 0


if __name__ == '__main__':
    sys.exit(main(sys.argv[1] if len(sys.argv) > 1 else '.'))
