#!/usr/bin/env python3
"""إعادة بناء فهرس كتاب (oiIdx) من متنه — العنوان هو عنوان صفه، مقصوصًا عند ٧٠ حرفًا.

القواعد: عدد secs = عدد صفوف الملف · كل عنوان بادئة لعنوان متنه · صفر إزاحة.
الصف اللي عنوانه فاضي بيفضل فاضي — مفيش عنوان بيتخترع.

الاستخدام: zsi_index_rebuild.py <assets_dir> <book> [--vols 1,2] [--out DIR]
"""
import json
import lzma
import os
import sys

HEAD = 'window.DB=window.DB||{};DB.oiIdx=DB.oiIdx||{};DB.oiIdx["%s"]='


def read_body(path):
    d = lzma.open(path).read().decode('utf-8', errors='replace')
    e = d.index('=', d.index('DB.oi['))
    i = d.index('[', e)
    j = d.rindex(']')
    return json.loads(d[i:j + 1])


def title_of(pair):
    t = str(pair[0]) if pair else ''
    return ' '.join(t.split())[:70]


def main():
    if len(sys.argv) < 3:
        print(__doc__)
        return 2
    assets, book = sys.argv[1], sys.argv[2]
    only = None
    out_dir = assets
    k = 3
    while k < len(sys.argv):
        if sys.argv[k] == '--vols':
            only = {int(x) for x in sys.argv[k + 1].split(',')}
            k += 2
        elif sys.argv[k] == '--out':
            out_dir = sys.argv[k + 1]
            k += 2
        else:
            k += 1
    files = {}
    for f in sorted(os.listdir(assets)):
        if f.endswith('.lzma') and not f.endswith('_idx.lzma') and f.startswith(book):
            rest = f[:-5][len(book):]
            if rest.isdigit():
                files[int(rest)] = f
    if not files:
        print('FAIL مفيش ملفات متن للكتاب ' + book)
        return 2
    os.makedirs(out_dir, exist_ok=True)
    old = None
    old_path = os.path.join(assets, book + '_idx.lzma')
    if os.path.isfile(old_path):
        d = lzma.open(old_path).read().decode('utf-8', errors='replace')
        e = d.index('=', d.index('DB.oiIdx['))
        i = d.index('[', e)
        j = d.rindex(']')
        old = {int(v.get('id', 0)): v.get('secs', []) for v in json.loads(d[i:j + 1])}
    vols = []
    changed = 0
    for num in sorted(files):
        if only is not None and num not in only:
            if old and num in old:
                vols.append({'id': num, 'secs': old[num]})
            continue
        rows = read_body(os.path.join(assets, files[num]))
        secs = [title_of(p) for p in rows]
        empty = sum(1 for s in secs if not s)
        print('  vol %d: rows=%d secs=%d empty=%d (was %d)'
              % (num, len(rows), len(secs), empty, len(old.get(num, [])) if old else -1))
        vols.append({'id': num, 'secs': secs})
        changed += 1
    payload = HEAD % book + json.dumps(vols, ensure_ascii=False) + ';'
    out = os.path.join(out_dir, book + '_idx.lzma')
    with lzma.open(out, 'wt', encoding='utf-8', format=lzma.FORMAT_ALONE, preset=6) as w:
        w.write(payload)
    print('WROTE %s vols=%d changed=%d bytes=%d' % (out, len(vols), changed, os.path.getsize(out)))
    return 0


if __name__ == '__main__':
    sys.exit(main())
