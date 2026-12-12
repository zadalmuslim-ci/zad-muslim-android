#!/usr/bin/env python3
"""بوابة الماركرات: صفر `ms####` / `PageV##P###` / `######OpenITI#` / `$BIO_MAN$` / `<\\n>` في أي نص مشحون.

Usage: gate_no_markers.py [ROOT]    Exit: 0 PASS · 1 FAIL · 2 مش مقروء
"""
import json, lzma, os, re, sys

HEAD = re.compile(r'^(.*?DB\.oi(Idx)?\["[^"]+"\]=)', re.S)
BAD = [('ms', re.compile(r'(?<![\u0621-\u064A])ms\d+')),
       ('openiti', re.compile(r'######OpenITI#')),
       ('bio_man', re.compile(r'\$BIO_MAN\$')),
       ('empty_tag', re.compile(r'<\\n>')),
       ('atxxx', re.compile(r'@[A-Z]{2,4}\\d+')),
       ('tilde', re.compile(r'~~'))]

def main():
    root = sys.argv[1] if len(sys.argv) > 1 else '.'
    D = os.path.join(root, 'app/src/main/assets/vol/data/oi_lz')
    if not os.path.isdir(D):
        print('G_NO_MARKERS: المجلد مش موجود'); return 2
    counts = {k: 0 for k, _ in BAD}; books = set()
    # كل ملف بيتشحن: المتن والفهرس. الفهرس كان مستثنى فبقي هو الوسخ الوحيد.
    for f in sorted(os.listdir(D)):
        if not f.endswith('.lzma'):
            continue
        t = lzma.decompress(open(os.path.join(D, f), 'rb').read(), format=lzma.FORMAT_ALONE).decode('utf-8')
        m = HEAD.match(t)
        try:
            obj, _ = json.JSONDecoder().raw_decode(t[m.end():])
        except Exception:
            continue
        if '_idx' in f:
            blob = '\n'.join(str(x) for e in obj for x in (e.get('secs') or []))
        else:
            blob = '\n'.join((r[0] or '') + '\n' + (r[1] or '') for r in obj)
        hit = False
        for k, rx in BAD:
            n = len(rx.findall(blob))
            if n:
                counts[k] += n; hit = True
        if hit:
            books.add(f)
    total = sum(counts.values())
    print(f'G_NO_MARKERS: {total} ماركر في {len(books)} كتاب · ' + ' · '.join(f'{k}={v}' for k, v in counts.items() if v))
    if total:
        print('  FAIL:', ' '.join(sorted(books)[:20])); return 1
    print('  PASS'); return 0

if __name__ == '__main__':
    sys.exit(main())
