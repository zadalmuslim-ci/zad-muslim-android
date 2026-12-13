#!/usr/bin/env python3
# -*- coding: utf-8 -*-
"""يقيس سلامة النص: حروف الشجرة مقابل حروف المصدر — لكل كتاب، ومجموع.

السؤال اللي بيجاوب عليه: هل في نص ضايع؟ الباني بيشيل ترميز (`###` · `#` · `~~` · `PageV*` ·
`ms*` · `#META#`) وعلامات الصفحات، فالمقارنة لازم تكون بعد نفس الشيل — وإلا الفرق يبان ضياع
وهو ترميز. المقام: مجموع حروف الملفات المبنيّة للكتاب (عنوان + متن)، ومجموع حروف المصدر بعد الشيل.

  python3 tools/measure_text_integrity.py --root . --src /tmp/sources [--tsv out.tsv]
"""
import argparse
import glob
import json
import lzma
import os
import re
import sys

SRC_PAT = re.compile(r'\b\d{4}[A-Za-z][A-Za-z0-9]*(?:\.[A-Za-z0-9]+)+-ara\d(?:\.completed)?')
META_END = '#META#Header#End#'
PAGE = re.compile(r'^#+\s*\$\s*[\d\s\-–—]*')


def source_ids(root):
    books = json.load(open(os.path.join(root, 'app/src/main/assets/oi_books.json'), encoding='utf-8')).get('books') or []
    out = {}
    for b in books:
        lic = b.get('lic') or ''
        sid = ''
        for marker in ('الملف:', 'معرّف OpenITI:'):
            i = lic.find(marker)
            if i >= 0:
                m = SRC_PAT.search(lic, i)
                if m:
                    sid = m.group(0)
                    break
        if not sid:
            m = SRC_PAT.search(lic)
            sid = m.group(0) if m else ''
        out[b['key']] = sid
    return out


def src_letters(path):
    """حروف المصدر بعد نفس شيل الباني — بلا مسافات، فالمقارنة على الحروف المشالة."""
    text = open(path, encoding='utf-8', errors='replace').read()
    lines = text.split('\n')
    start = 0
    for i, l in enumerate(lines):
        if l.startswith(META_END):
            start = i + 1
            break
    n = 0
    for l in lines[start:]:
        if not l.strip() or PAGE.match(l):
            continue
        if re.match(r'^#+\s*\|', l):
            l = re.sub(r'^#+\s*\|*\s*', '', l)
        elif l.startswith('~~'):
            l = l[2:]
        elif l.startswith('#'):
            l = l[1:]
        l = re.sub(r'\s?PageV\d+P\d+', '', l)
        l = re.sub(r'\s?ms\d+', '', l)
        n += len(re.sub(r'\s+', '', l))
    return n


def built_letters(path):
    raw = lzma.decompress(open(path, 'rb').read(), format=lzma.FORMAT_AUTO).decode('utf-8', 'replace')
    m = re.search(r'DB\.oi\["([^"]+)"\]=', raw)
    arr = json.loads(raw[m.end():].rstrip().rstrip(';'))
    t = 0
    for it in arr:
        if isinstance(it, list) and len(it) > 1:
            t += len(re.sub(r'\s+', '', (it[0] or '') + (it[1] or '')))
    return t, len(arr)


def main():
    ap = argparse.ArgumentParser()
    ap.add_argument('--root', default='.')
    ap.add_argument('--src', default='/tmp/sources')
    ap.add_argument('--tsv', default='')
    a = ap.parse_args()
    root = a.root
    ids = source_ids(root)
    vols = [v for v in sorted(glob.glob(os.path.join(root, 'app/src/main/assets/vol/data/oi_lz/*.lzma')))
            if '_idx' not in os.path.basename(v)]
    per = {}
    for v in vols:
        key = re.sub(r'\d+$', '', os.path.basename(v)[:-5])
        n, secs = built_letters(v)
        d = per.setdefault(key, {'vols': 0, 'letters': 0, 'sections': 0})
        d['vols'] += 1
        d['letters'] += n
        d['sections'] += secs
    rows = []
    for key, d in sorted(per.items()):
        sid = ids.get(key, '')
        p = os.path.join(a.src, sid + '.txt') if sid else ''
        if not p or not os.path.isfile(p):
            rows.append((key, sid, d['vols'], d['sections'], d['letters'], 0, 'NO_SOURCE'))
            continue
        s = src_letters(p)
        ratio = (d['letters'] / s) if s else 0.0
        rows.append((key, sid, d['vols'], d['sections'], d['letters'], s, '%.4f' % ratio))
    tot_b = sum(r[4] for r in rows)
    tot_s = sum(r[5] for r in rows)
    low = [r for r in rows if r[6] not in ('NO_SOURCE',) and float(r[6]) < 0.98]
    nosrc = [r for r in rows if r[6] == 'NO_SOURCE']
    if a.tsv:
        with open(a.tsv, 'w', encoding='utf-8') as f:
            f.write('key\tsource\tvolumes\tsections\tbuilt_letters\tsource_letters\tratio\n')
            for r in rows:
                f.write('\t'.join(str(x) for x in r) + '\n')
    print(json.dumps({
        'books': len(rows), 'built_letters': tot_b, 'source_letters': tot_s,
        'overall_ratio': round(tot_b / tot_s, 4) if tot_s else 0,
        'books_below_0.98': len(low), 'books_no_source': len(nosrc),
        'lost_letters_worst': sorted([(r[0], r[5] - r[4]) for r in low], key=lambda x: -x[1])[:8],
    }, ensure_ascii=False))
    return 0


if __name__ == '__main__':
    sys.exit(main())
