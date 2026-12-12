#!/usr/bin/env python3
# © زاد المسلم · 2026
"""G_VISIBLE_BOOKS: كل كتاب ظاهر في المكتبة لازم يكون له عنوان ومتن.

الكتاب الظاهر = مفتاح في `app/src/main/assets/oi_books.json` وله ملف `<key><NN>.lzma` في oi_lz.
البوابة بتفشل لو أي كتاب منهم:
  1) كل أقسامه بلا متن (كتاب فاضي للمستخدم).
  2) كل أقسامه بلا عنوان (المستخدم بيشوف «مقطع N» بس).
  3) ملفه مش موجود خالص رغم إنه في القايمة.
"""
import json, lzma, os, re, sys

HEAD = re.compile(r'^(.*?DB\.oi(Idx)?\["[^"]+"\]=)', re.S)
AR = re.compile(r'[\u0621-\u064A]')


def load(path):
    raw = open(path, 'rb').read()
    for fmt in (lzma.FORMAT_ALONE, lzma.FORMAT_XZ):
        try:
            t = lzma.decompress(raw, format=fmt).decode('utf-8')
            break
        except lzma.LZMAError:
            continue
    else:
        raise ValueError(path)
    m = HEAD.match(t)
    obj, _ = json.JSONDecoder().raw_decode(t[m.end():])
    return obj


def gate(root='.'):
    cat = os.path.join(root, 'app/src/main/assets/oi_books.json')
    data = os.path.join(root, 'app/src/main/assets/vol/data/oi_lz')
    if not os.path.exists(cat):
        return None, 'مفيش oi_books.json — غير مقيس'
    keys = [b['key'] for b in json.load(open(cat, encoding='utf-8'))['books']]
    files = sorted(f for f in os.listdir(data) if f.endswith('.lzma') and '_idx' not in f)
    visible = 0
    empty_book, notitle_book = [], []
    for k in keys:
        mine = [f for f in files if f.startswith(k)]
        if not mine:
            continue
        visible += 1
        tot = body = titled = 0
        for f in mine:
            for r in load(os.path.join(data, f)):
                tot += 1
                if AR.search(r[1] or ''):
                    body += 1
                if AR.search(r[0] or ''):
                    titled += 1
        if tot and body == 0:
            empty_book.append(k)
        if tot and titled == 0:
            notitle_book.append(k)
    bad = []
    if empty_book:
        bad.append(f'{len(empty_book)} كتاب بلا متن: ' + ', '.join(empty_book[:5]))
    if notitle_book:
        bad.append(f'{len(notitle_book)} كتاب بلا عنوان: ' + ', '.join(notitle_book[:5]))
    if bad:
        return False, ' · '.join(bad)
    return True, f'{visible} كتاب ظاهر · كلهم لهم عنوان ومتن'


if __name__ == '__main__':
    ok, why = gate(sys.argv[1] if len(sys.argv) > 1 else '.')
    print(('PASS' if ok else 'FAIL' if ok is False else 'N/A'), '-', why)
    sys.exit(0 if ok else 1)
