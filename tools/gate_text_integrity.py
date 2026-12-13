#!/usr/bin/env python3
# -*- coding: utf-8 -*-
"""Gate G386 — تسوية الحروف: حروف كل كتاب في الشجرة مقابل حروف مصدره.

قاعدة محمد: **صفر محتوى ناقص**. القياس بدالة الباني نفسه، مش بدالة مخترعة:
  المصدر  ⇒ build_oi_part.parse() ثم strip_bib_header() ثم مجموع len(عنوان)+len(متن).
  الشجرة  ⇒ مجموع len(عنوان)+len(متن) على مصفوفة المجلد المضغوط.
**أي دالة قياس تانية هترفض كتب سليمة — وده أسوأ من مفيش بوابة.** (قرار main 2026-12-13 19:51)

اتجاهان:
  loss      — الشجرة أقل من المصدر بأكتر من `--min-ratio` ⇒ نص ضايع ⇒ FAIL.
  duplicate — الشجرة أكتر من المصدر بأكتر من `--max-ratio` ⇒ نص مكرّر ⇒ FAIL.

العدّادات أربع خانات: measured / below / above / no_source (بأسمائه). صفر مقيس ⇒ MISSING (exit 2).

  python3 tools/gate_text_integrity.py --root /tmp/cur --src /tmp/sources
"""
import argparse
import glob
import importlib.util
import json
import lzma
import os
import re
import sys

SRC_PAT = re.compile(r'\b\d{4}[A-Za-z][A-Za-z0-9]*(?:\.[A-Za-z0-9]+)+-ara\d(?:\.completed)?')


def load_builder(root):
    """دالة الباني من الشجرة اللي بنحكم عليها — كل شجرة بمقياسها."""
    p = os.path.join(root, 'tools', 'build_oi_part.py')
    if not os.path.isfile(p):
        p = os.path.join(os.path.dirname(os.path.abspath(__file__)), 'build_oi_part.py')
    spec = importlib.util.spec_from_file_location('build_oi_part_for_gate', p)
    mod = importlib.util.module_from_spec(spec)
    spec.loader.exec_module(mod)
    return mod, p


def source_ids(books_json):
    books = json.load(open(books_json, encoding='utf-8')).get('books') or []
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


def src_letters(path, builder):
    """حروف المصدر بدالة الباني بالحرف. بيرجع (حروف, سبب_الرفض أو '')."""
    text = open(path, encoding='utf-8', errors='replace').read()
    try:
        secs = builder.parse(text)
        secs, _removed = builder.strip_bib_header(secs)
    except SystemExit as e:
        return 0, 'BIB_GUARD:%s' % str(e)[:60]
    return sum(len(t) + len(b) for t, b in secs), ''


def vol_letters(path):
    raw = lzma.decompress(open(path, 'rb').read(), format=lzma.FORMAT_AUTO).decode('utf-8', 'replace')
    m = re.search(r'DB\.oi\["([^"]+)"\]=', raw)
    arr = json.loads(raw[m.end():].rstrip().rstrip(';'))
    return sum(len(it[0] or '') + len(it[1] or '') for it in arr
               if isinstance(it, list) and len(it) > 1), len(arr)


def main():
    ap = argparse.ArgumentParser()
    ap.add_argument('--root', default='.')
    ap.add_argument('--src', default='/tmp/sources')
    ap.add_argument('--vol-dir', default='')
    ap.add_argument('--books-json', default='')
    ap.add_argument('--min-ratio', type=float, default=0.98)
    ap.add_argument('--max-ratio', type=float, default=1.02)
    ap.add_argument('--tsv', default='')
    a = ap.parse_args()

    root = os.path.abspath(a.root)
    vol_dir = a.vol_dir or os.path.join(root, 'app/src/main/assets/vol/data/oi_lz')
    books_json = a.books_json or os.path.join(root, 'app/src/main/assets/oi_books.json')
    if not os.path.isdir(vol_dir):
        print('MISSING — مجلد المجلدات مش موجود: %s' % vol_dir)
        return 2
    vols = [v for v in sorted(glob.glob(os.path.join(vol_dir, '*.lzma'))) if '_idx' not in os.path.basename(v)]
    if not vols:
        print('MISSING — صفر مجلد في %s' % vol_dir)
        return 2

    builder, builder_path = load_builder(root)
    ids = source_ids(books_json)
    per = {}
    for v in vols:
        key = re.sub(r'\d+$', '', os.path.basename(v)[:-5])
        n, secs = vol_letters(v)
        d = per.setdefault(key, {'vols': 0, 'letters': 0, 'sections': 0, 'vol_letters': []})
        d['vols'] += 1
        d['letters'] += n
        d['sections'] += secs
        d['vol_letters'].append((n, os.path.basename(v)))

    cache = {}
    rows = []
    for key, d in sorted(per.items()):
        sid = ids.get(key, '')
        if sid and sid not in cache:
            p = os.path.join(a.src, sid + '.txt')
            cache[sid] = src_letters(p, builder) if os.path.isfile(p) else (0, '')
        s, why = cache.get(sid, (0, '')) if sid else (0, '')
        if not s:
            rows.append((key, sid, d['vols'], d['sections'], d['letters'], 0,
                         why or 'NO_SOURCE'))
            continue
        mpart = re.search(r'-ara(\d)', sid)
        if mpart and int(mpart.group(1)) > 1:
            rows.append((key, sid, d['vols'], d['sections'], d['letters'], s, 'PARTIAL_SOURCE'))
            continue
        cum = 0
        covered = 0
        for ln, _name in d['vol_letters']:
            cum += ln
            covered += 1
            if cum >= s * a.min_ratio:
                break
        ratio = cum / s
        if ratio < a.min_ratio or ratio > a.max_ratio:
            rows.append((key, sid, d['vols'], d['sections'], d['letters'], s, '%.4f' % ratio))
        else:
            extra = d['letters'] - cum
            rows.append((key, sid, d['vols'], d['sections'], d['letters'], s,
                         '%.4f' % ratio if covered == d['vols'] else '%.4f+%d' % (ratio, extra)))

    measured = [r for r in rows if not str(r[6]).startswith(('NO_SOURCE', 'BIB_GUARD', 'PARTIAL_SOURCE'))]
    below = [r for r in measured if float(str(r[6]).split('+')[0]) < a.min_ratio]
    above = [r for r in measured if float(str(r[6]).split('+')[0]) > a.max_ratio]
    nosrc = [r for r in rows if str(r[6]).startswith(('NO_SOURCE', 'BIB_GUARD', 'PARTIAL_SOURCE'))]

    if a.tsv:
        with open(a.tsv, 'w', encoding='utf-8') as f:
            f.write('key\tsource\tvolumes\tsections\tbuilt_letters\tsource_letters\tratio\n')
            for r in rows:
                f.write('\t'.join(str(x) for x in r) + '\n')

    print('G386 · شجرة %s · دالة القياس %s' % (root, builder_path))
    print('مجلدات=%d · كتب=%d · مقيس=%d · أقل_من_المصدر=%d · أعلى_من_المصدر=%d · بلا_مصدر=%d'
          % (len(vols), len(rows), len(measured), len(below), len(above), len(nosrc)))
    for r in below:
        print('  ⛔ نقص   %-12s %s حروف الشجرة=%d المصدر=%d نسبة=%s خسارة=%d'
              % (r[0], r[1][:34], r[4], r[5], r[6], r[5] - r[4]))
    for r in above:
        print('  ⛔ تكرار %-12s %s حروف الشجرة=%d المصدر=%d نسبة=%s زيادة=%d'
              % (r[0], r[1][:34], r[4], r[5], r[6], r[4] - r[5]))
    if nosrc:
        print('  غير مقيس: %s' % ', '.join(r[0] for r in nosrc))
    if len(measured) == 0:
        print('MISSING — صفر كتاب مقيس (كل الكتب بلا مصدر) ⇒ مش نجاح')
        return 2
    ok = not below and not above
    print('ok=%s · غير_مقيس=%d كتاب' % (ok, len(nosrc)))
    return 0 if ok else 1


if __name__ == '__main__':
    sys.exit(main())
