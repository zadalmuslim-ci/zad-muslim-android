#!/usr/bin/env python3
"""يولّد build_baseline.json من manifest + كلمات الكتب + عدد كتب الشاشة."""
import argparse, json

def main():
    ap = argparse.ArgumentParser()
    ap.add_argument('--manifest', required=True)
    ap.add_argument('--words', required=True)
    ap.add_argument('--screen', type=int, required=True)
    ap.add_argument('--out', default='build_baseline.json')
    a = ap.parse_args()
    files, size = {}, 0
    for ln in open(a.manifest, encoding='utf-8'):
        ln = ln.rstrip('\n')
        if not ln: continue
        h, p, b = ln.split('\t')[:3]
        files[p] = h; size += int(b)
    books = json.load(open(a.words, encoding='utf-8'))
    base = {'books': books, 'files': files, 'files_count': len(files),
            'size_bytes': size, 'books_on_screen': a.screen}
    json.dump(base, open(a.out, 'w', encoding='utf-8'), ensure_ascii=False, indent=1)
    print(f"BASELINE: books={len(books)} · words_total={sum(books.values())} · files={len(files)} · size={size} · screen={a.screen}")

if __name__ == '__main__':
    main()
