#!/usr/bin/env python3
"""Scan book files for leftover editing markers and conversion tags.

Handles both plain .js (DB.oi["key"]=[[...]]) and .lzma entries (decompressed first).
One regex pass per file, so a 1.4 GB corpus is a single sweep.

  marker_scan.py --root DIR [--ext js,lzma] [--files-from LIST] [--out CSV] [--jobs N]

CSV: file,book_key,marker,count_in_file,first_offset,context60
Totals per marker go to stderr.
"""
import argparse, csv, glob, io, json, lzma, os, re, sys

MARKERS = [
    ('CHECK', r'CHECK'),
    ('TODO', r'TODO'),
    ('FIXME', r'FIXME'),
    ('XXX', r'XXX\b'),
    ('TBD', r'\bTBD\b'),
    ('PLACEHOLDER', r'PLACEHOLDER'),
    ('Lorem', r'Lorem'),
    ('qmarks', r'؟؟؟'),
    ('wikilink', r'\[\['),
    ('template', r'\{\{'),
    ('html_lt', r'<'),
    ('html_gt', r'>'),
    ('amp', r'&'),
    ('null', r'\bnull\b'),
    ('undefined', r'\bundefined\b'),
    ('NaN', r'\bNaN\b'),
    ('pageV', r'PageV\d'),
    ('shamela_ms', r'\bms\d{3,}'),
    ('openiti_meta', r'#META#'),
    ('md_tilde', r'~~'),
    ('md_hash', r'^###'),
]
COMBINED = re.compile('|'.join('(?P<%s>%s)' % (n, p) for n, p in MARKERS), re.M)
KEYRE = re.compile(r'DB\.oi\["([^"]+)"\]')


def read_text(path):
    b = open(path, 'rb').read()
    if path.endswith('.lzma'):
        b = lzma.decompress(b)
    return b.decode('utf-8', 'replace')


def scan(path, root):
    t = read_text(path)
    m = KEYRE.search(t)
    key = m.group(1) if m else os.path.basename(path)
    counts, first = {}, {}
    for g in COMBINED.finditer(t):
        n = g.lastgroup
        counts[n] = counts.get(n, 0) + 1
        if n not in first:
            first[n] = g.start()
    rows = []
    for n, c in counts.items():
        i = first[n]
        ctx = t[max(0, i - 30):i + 30].replace('\n', ' ')
        rows.append([os.path.relpath(path, root), key, n, c, i, ctx])
    return rows, len(t)


def main():
    ap = argparse.ArgumentParser()
    ap.add_argument('--root', required=True)
    ap.add_argument('--ext', default='js,lzma')
    ap.add_argument('--files-from', default='')
    ap.add_argument('--out', default='')
    a = ap.parse_args()
    exts = ['.' + e.strip().lstrip('.') for e in a.ext.split(',') if e.strip()]
    if a.files_from:
        files = [l.strip() for l in open(a.files_from) if l.strip()]
    else:
        files = sorted(p for p in glob.glob(os.path.join(a.root, '**', '*'), recursive=True)
                       if os.path.isfile(p) and any(p.endswith(e) for e in exts))
    out = csv.writer(open(a.out, 'w', newline='', encoding='utf-8') if a.out else sys.stdout)
    if a.out:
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
    print('# files=%d chars=%d' % (len(files), chars), file=sys.stderr)
    for n, _ in MARKERS:
        if n in tot:
            print('# %-12s %d' % (n, tot[n]), file=sys.stderr)


if __name__ == '__main__':
    main()
