#!/usr/bin/env python3
"""Fast marker scan: C-speed substring counts per file, exact regex counts only where the
substring is present (so the expensive pass runs on a handful of files, not on 1.4 GB).

  marker_scan_fast.py --root DIR [--ext js,lzma] [--files-from LIST] [--out CSV] [--limit-files N]

CSV: file,book_key,marker,count_in_file,first_offset,context60
"""
import argparse, csv, glob, lzma, os, re, sys

LIT = [('CHECK', 'CHECK'), ('TODO', 'TODO'), ('FIXME', 'FIXME'), ('PLACEHOLDER', 'PLACEHOLDER'),
       ('Lorem', 'Lorem'), ('qmarks', '؟؟؟'), ('wikilink', '[['), ('template', '{{'),
       ('html_lt', '<'), ('html_gt', '>'), ('amp', '&'), ('openiti_meta', '#META#'),
       ('md_tilde', '~~'), ('md_hash', '###')]
RX = [('XXX', 'XXX', re.compile(r'XXX\b')), ('TBD', 'TBD', re.compile(r'\bTBD\b')),
      ('null', 'null', re.compile(r'\bnull\b')), ('undefined', 'undefined', re.compile(r'\bundefined\b')),
      ('NaN', 'NaN', re.compile(r'\bNaN\b')), ('pageV', 'PageV', re.compile(r'PageV\d*')),
      ('shamela_ms', 'ms', re.compile(r'\bms\d+\b'))]
KEYRE = re.compile(r'DB\.oi\["([^"]+)"\]')
ORDER = [n for n, _ in LIT] + [n for n, _, _ in RX]


def read_text(path):
    b = open(path, 'rb').read()
    if path.endswith('.lzma'):
        b = lzma.decompress(b)
    return b.decode('utf-8', 'replace')


def scan(path, root):
    t = read_text(path)
    m = KEYRE.search(t)
    key = m.group(1) if m else os.path.basename(path)
    hits = {}
    for n, lit in LIT:
        c = t.count(lit)
        if c:
            hits[n] = (c, t.find(lit))
    for n, core, rx in RX:
        if core not in t:
            continue
        c, i = 0, -1
        for g in rx.finditer(t):
            if i < 0:
                i = g.start()
            c += 1
        if c:
            hits[n] = (c, i)
    rows = []
    for n in ORDER:
        if n not in hits:
            continue
        c, i = hits[n]
        ctx = t[max(0, i - 30):i + 30].replace('\n', ' ')
        rows.append([os.path.relpath(path, root), key, n, c, i, ctx])
    return rows, len(t)


def main():
    ap = argparse.ArgumentParser()
    ap.add_argument('--root', required=True)
    ap.add_argument('--ext', default='js,lzma')
    ap.add_argument('--files-from', default='')
    ap.add_argument('--out', default='')
    ap.add_argument('--append', action='store_true')
    ap.add_argument('--limit-files', type=int, default=0)
    a = ap.parse_args()
    exts = ['.' + e.strip().lstrip('.') for e in a.ext.split(',') if e.strip()]
    if a.files_from:
        files = [l.strip() for l in open(a.files_from) if l.strip()]
    else:
        files = sorted(p for p in glob.glob(os.path.join(a.root, '**', '*'), recursive=True)
                       if os.path.isfile(p) and any(p.endswith(e) for e in exts))
    if a.limit_files:
        files = files[:a.limit_files]
    mode = 'a' if a.append else 'w'
    fh = open(a.out, mode, newline='', encoding='utf-8') if a.out else sys.stdout
    out = csv.writer(fh)
    if a.out and not a.append:
        out.writerow(['file', 'book_key', 'marker', 'count_in_file', 'first_offset', 'context60'])
    tot, chars = {}, 0
    for p in files:
        try:
            rows, n = scan(p, a.root)
        except Exception as e:
            print('SKIP %s %s' % (p, e), file=sys.stderr)
            continue
        chars += n
        for r in rows:
            tot[r[2]] = tot.get(r[2], 0) + r[3]
            out.writerow(r)
    if a.out:
        fh.close()
    print('# files=%d chars=%d' % (len(files), chars), file=sys.stderr)
    for n in ORDER:
        if n in tot:
            print('# %-12s %d' % (n, tot[n]), file=sys.stderr)


if __name__ == '__main__':
    main()
