#!/usr/bin/env python3
"""Fingerprint every book in the shipped library: sha256 + size + sections + first/last 40 chars.

Reads the pack index directly (no full unpack), decompresses the inner LZMA-alone book files,
parses DB.oi["<key><n>"]=[[title,text],...] and writes one CSV row per book.

Usage: book_fingerprint.py --pack P --books oi_books.json --oi-index oi_index.js --out CSV
"""
import argparse, csv, hashlib, json, lzma, re, sys

sys.path.insert(0, __file__.rsplit('/', 1)[0])
from zpk_index import Pack


def inner_lzma(b):
    return lzma.decompress(b, format=lzma.FORMAT_ALONE)


def js_value(text, name):
    """Return the JSON payload of `DB.<name>=<payload>;` (last assignment wins)."""
    m = re.search(re.escape('DB.' + name) + r'\s*=\s*(.*?);\s*$', text, re.S)
    if not m:
        return None
    return json.loads(m.group(1))


def main():
    ap = argparse.ArgumentParser()
    ap.add_argument('--pack', required=True)
    ap.add_argument('--books', required=True)
    ap.add_argument('--oi-index', required=True)
    ap.add_argument('--out', required=True)
    a = ap.parse_args()

    p = Pack(a.pack)
    lib = json.loads(open(a.books, encoding='utf-8').read())
    books = lib['books']
    groups = {}
    idx_text = open(a.oi_index, encoding='utf-8').read()
    m = re.search(r'DB\.oiIdx\s*=\s*(\{.*?\});\s*(?:DB\.|$)', idx_text, re.S)
    if m:
        groups = json.loads(m.group(1))

    cache = {}
    rows = []
    for b in books:
        key = b['key']
        grp = None
        if isinstance(b.get('idx'), str) and b['idx'].startswith('group:'):
            grp = b['idx'].removeprefix('group:')
        vols = []
        if grp:
            vols = groups.get(grp) or []
        else:
            path = f'data/oi_lz/{key}_idx.lzma'
            if path in p.entries:
                vols = js_value(inner_lzma(p.read(path)).decode('utf-8'), f'oiIdx["{key}"]') or []
        sec_count = 0
        texts = []
        packed = 0
        missing = []
        for v in vols:
            vid = v['id'] if isinstance(v, dict) else None
            if vid is None:
                continue
            vp = f'data/oi_lz/{key}{vid:02d}.lzma'
            if vp not in p.entries:
                missing.append(vp)
                continue
            raw = p.read(vp)
            packed += len(raw)
            js = inner_lzma(raw).decode('utf-8')
            secs = js_value(js, f'oi["{key}{vid}"]') or []
            for s in secs:
                if isinstance(s, list) and len(s) >= 2 and isinstance(s[1], str):
                    sec_count += 1
                    texts.append(s[1])
        body = '\n'.join(texts)
        rows.append({
            'key': key,
            'name': b.get('name', ''),
            'cat': b.get('cat', ''),
            'note': b.get('note', ''),
            'vols': len(vols),
            'sections': sec_count,
            'text_chars': len(body),
            'text_bytes': len(body.encode('utf-8')),
            'sha256_text': hashlib.sha256(body.encode('utf-8')).hexdigest(),
            'packed_bytes': packed,
            'first40': texts[0][:40] if texts else '',
            'last40': texts[-1][-40:] if texts else '',
            'missing_files': len(missing),
        })
        cache[key] = True

    with open(a.out, 'w', newline='', encoding='utf-8') as f:
        w = csv.DictWriter(f, fieldnames=list(rows[0].keys()))
        w.writeheader()
        w.writerows(rows)
    tot_s = sum(r['sections'] for r in rows)
    tot_c = sum(r['text_chars'] for r in rows)
    print(f'books={len(rows)} sections={tot_s} text_chars={tot_c} '
          f'packed_bytes={sum(r["packed_bytes"] for r in rows)} '
          f'books_with_missing={sum(1 for r in rows if r["missing_files"])} '
          f'empty_books={sum(1 for r in rows if r["sections"] == 0)}')
    print('sha256', hashlib.sha256(open(a.out, 'rb').read()).hexdigest())


if __name__ == '__main__':
    main()
