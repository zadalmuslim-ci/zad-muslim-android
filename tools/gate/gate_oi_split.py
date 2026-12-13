#!/usr/bin/env python3
# -*- coding: utf-8 -*-
"""G328: تقسيم أقسام oi مطابق للمصدر (الرقم كان G181 — وهو محجوز لبوابة «شاشات UDSpec موصولة»، فالبوابة دي عمرها ما اشتغلت) — بوابة عناوين وبوابة نسبة تقسيم.

**ليه:** `olr01` كان ٢٠٤٬٦٨٣ قسم مقابل ٣٣٬٨٦٥ عنوان في المصدر (٣×)، وعناوينه المطابقة للمصدر
**٠٫٠٪** — كل سطر متن اتحوّل قسمًا ونصه دخل خانة العنوان، فالقارئ كان بيشوف صفحات فاضية.
البوابتين دول بيمنعوا رجوع ده على أي كتاب.

  · بوابة العناوين: بصمة قائمة عناوين المشحون = بصمة الأساس (المولّدة من عناوين المصدر) — ١٠٠٪.
  · بوابة التقسيم: الأقسام ÷ عناوين المصدر بين ٠٫٩ و١٫١.

الأساس في `tools/OI_SPLIT_BASELINE.tsv` (بيتولّد مع البناء). الكاناري بيزرع عنوانًا غلط
ويتأكد إن البوابة بتمسكه — بوابة مش بتفشل على عطل مزروع مش بوابة.

usage: python3 tools/gate/gate_oi_split.py <tree> [--selftest]
"""
import hashlib
import json
import lzma
import os
import re
import sys

BASE = os.path.join('tools', 'OI_SPLIT_BASELINE.tsv')
PARTS = ('app/src/main/assets/vol/data/oi_lz', 'app/src/main/assets/data/oi_lz')
LO, HI = 0.9, 1.1


def load_part(path):
    d = lzma.decompress(open(path, 'rb').read(), format=lzma.FORMAT_AUTO).decode('utf-8', 'replace')
    m = re.search(r'DB\.oi\["[^"]+"\]=', d)
    if not m:
        return None
    i = d.index('[', m.end())
    return json.JSONDecoder().raw_decode(d[i:])[0]


def load_base(root):
    out = {}
    with open(os.path.join(root, BASE), encoding='utf-8') as f:
        head = [h.lstrip('# ').strip() for h in f.readline().rstrip('\n').split('\t')]
        idx = {n: k for k, n in enumerate(head)}
        for line in f:
            if line.startswith('#') or not line.strip():
                continue
            q = line.rstrip('\n').split('\t')
            out[q[idx['book']]] = q
    return out, idx


def check(root, mutate=None):
    base, idx = load_base(root)
    fails, checked = [], 0
    for book, q in base.items():
        path = None
        for p in PARTS:
            c = os.path.join(root, p, book + '01.lzma')
            if os.path.isfile(c):
                path = c
                break
        if path is None:
            fails.append('%s: مفيش جزء مشحون' % book)
            continue
        secs = load_part(path)
        if not secs:
            fails.append('%s: الجزء مش مقروء' % book)
            continue
        titles = [s[0] or '' for s in secs]
        if mutate == book:
            titles[0] = 'عنوان مزروع'
        h = hashlib.sha256('\n'.join(titles).encode('utf-8')).hexdigest()
        checked += 1
        if h != q[idx['titles_sha256']]:
            fails.append('%s: عناوين المشحون ≠ عناوين المصدر' % book)
        src = int(q[idx['source_headings']])
        ratio = len(secs) / float(src) if src else 0
        if not (LO <= ratio <= HI):
            fails.append('%s: نسبة التقسيم %.3f برّه %.1f–%.1f' % (book, ratio, LO, HI))
    return fails, checked


def main():
    args = [a for a in sys.argv[1:] if not a.startswith('--')]
    root = args[0] if args else '.'
    if '--selftest' in sys.argv:
        base, _ = load_base(root)
        book = sorted(base)[0] if base else ''
        bad1, _ = check(root)
        bad2, _ = check(root, mutate=book)
        good = (not bad1) and bool(bad2)
        print(('PASS' if good else 'FAIL') + ' — selftest: سليم=%d عطل · مزروع=%d عطل · كتاب=%s'
              % (len(bad1), len(bad2), book))
        return 0 if good else 1
    fails, n = check(root)
    head = 'G181 — كتب=%d · بوابة عناوين + نسبة تقسيم' % n
    if fails:
        print('FAIL — ' + head + ' || ' + ' · '.join(fails[:5]))
        return 1
    print('PASS — ' + head)
    return 0


if __name__ == '__main__':
    sys.exit(main())
