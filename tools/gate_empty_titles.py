#!/usr/bin/env python3
# -*- coding: utf-8 -*-
# © زاد المسلم · 2026
"""بوابة عناوين الأقسام — قسم عنوانه علامة مراجعة أو فاضي = فشل بالاسم والرقم.

ليه: أقسام كتب اتقطّعت بنوافذ بايتات واتحط عنوان كل قسم علامة مراجعة
(`CHECK [...]`)، فالمستخدم بيدوّر في الكتاب فيلاقي ١٨٢ فصل اسمهم حاجة واحدة،
ومفيش تنقّل بالفصل أصلًا. البوابة دي بتمنع رجوع العيب.

القياس: بتفكّ كل `app/src/main/assets/vol/data/oi_lz/*.lzma` (أجزاء المحتوى، مش `_idx`)،
وبتعدّ الأقسام اللي عنوانها فيه `CHECK [` أو عنوانها فاضي، وبتفشل لو أي جزء فيهم.

  python3 tools/gate_empty_titles.py [--scan DIR] [--marker "CHECK ["]
"""
import argparse
import json
import lzma
import os
import re
import sys

DEFAULT_SCAN = 'app/src/main/assets/vol/data/oi_lz'
MAX_SHOW = 12


def sections_of(path):
    raw = lzma.open(path, 'rb').read().decode('utf-8', 'replace')
    m = re.search(r'=(\[\[.*\]\]);?\s*$', raw, re.S)
    if not m:
        return None
    try:
        return json.loads(m.group(1))
    except Exception:
        return None


def main():
    ap = argparse.ArgumentParser()
    ap.add_argument('--scan', default=DEFAULT_SCAN)
    ap.add_argument('--marker', default='CHECK [')
    a = ap.parse_args()

    parts = 0
    measured = 0
    bad = []
    tot_sections = 0
    tot_bad = 0
    for f in sorted(os.listdir(a.scan)):
        if not f.endswith('.lzma') or f.endswith('_idx.lzma'):
            continue
        parts += 1
        arr = sections_of(os.path.join(a.scan, f))
        if arr is None:
            continue
        measured += 1
        n_bad = 0
        n_sec = 0
        for pair in arr:
            if not isinstance(pair, list) or not pair:
                continue
            title = pair[0] if isinstance(pair[0], str) else ''
            n_sec += 1
            if a.marker in title or not title.strip():
                n_bad += 1
        tot_sections += n_sec
        tot_bad += n_bad
        if n_bad:
            bad.append((f, n_bad, n_sec))

    print('GATE_EMPTY_TITLES أجزاء=%d · مقيسة=%d · أقسام=%d · عناوين_مرفوضة=%d · أجزاء_مرفوضة=%d'
          % (parts, measured, tot_sections, tot_bad, len(bad)))
    for f, n_bad, n_sec in bad[:MAX_SHOW]:
        print('  - %-22s مرفوض %4d من %5d قسم' % (f, n_bad, n_sec))
    if len(bad) > MAX_SHOW:
        print('  ...+%d جزء' % (len(bad) - MAX_SHOW))

    if bad:
        print('GATE_EMPTY_TITLES FAIL')
        return 1
    print('GATE_EMPTY_TITLES PASS')
    return 0


if __name__ == '__main__':
    sys.exit(main())
