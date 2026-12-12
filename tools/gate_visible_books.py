#!/usr/bin/env python3
# © زاد المسلم · 2026
"""G_VISIBLE_BOOKS: كل مفتاح كتاب في oi_books.json له أصل (سايب أو جوّه باك) وله متن.

الوجود بيتحقق من `tools/MANIFEST_ALL.tsv` (اللي بيوثّق أصول الباكات) + الملفات السايبة،
مش من الملفات السايبة بس — الكتب جوّه zad_corpus.pack مش ملفات على القرص.

البوابة بتفشل لو:
  1) مفتاح كتاب (من غير `:` في اسمه) مش ليه أصل خالص.
  2) كتاب سايب كل أقسامه بلا متن أو بلا عنوان.
المفاتيح اللي فيها `:` (data:… · dp:…) مش كتب — بتتعدّ لوحدها ومش بتدخل عدّاد الكتب.
"""
import json, lzma, os, re, sys

HEAD = re.compile(r'^(.*?DB\.oi(Idx)?\["[^"]+"\]=)', re.S)
AR = re.compile(r'[\u0621-\u064A]')


def load(path):
    raw = open(path, 'rb').read()
    for fmt in (lzma.FORMAT_ALONE, lzma.FORMAT_XZ):
        try:
            return json.JSONDecoder().raw_decode(
                HEAD.match(lzma.decompress(raw, format=fmt).decode('utf-8')).string and
                lzma.decompress(raw, format=fmt).decode('utf-8')[HEAD.match(lzma.decompress(raw, format=fmt).decode('utf-8')).end():])[0]
        except lzma.LZMAError:
            continue
    raise ValueError(path)


def assets(root):
    out = set()
    man = os.path.join(root, 'tools/MANIFEST_ALL.tsv')
    if os.path.exists(man):
        for line in open(man, encoding='utf-8'):
            if line.startswith('#'):
                continue
            p = line.rstrip('\n').split('\t')
            if len(p) > 1 and p[1].strip():
                out.add(p[1].strip())
    base = os.path.join(root, 'app/src/main/assets')
    for dirpath, _, files in os.walk(base):
        for f in files:
            out.add(os.path.relpath(os.path.join(dirpath, f), base))
    return out


def gate(root='.'):
    cat = os.path.join(root, 'app/src/main/assets/oi_books.json')
    if not os.path.exists(cat):
        return None, 'مفيش oi_books.json — غير مقيس'
    books = json.load(open(cat, encoding='utf-8'))['books']
    A = assets(root)
    data = os.path.join(root, 'app/src/main/assets/vol/data/oi_lz')
    real = [b['key'] for b in books if ':' not in b['key']]
    unavail = {b['key'] for b in books if b.get('unavailable')}
    pseudo = [b['key'] for b in books if ':' in b['key']]
    missing, empty, notitle, packed = [], [], [], 0
    for k in real:
        loose = [f for f in os.listdir(data) if f.startswith(k) and f.endswith('.lzma') and '_idx' not in f] if os.path.isdir(data) else []
        stem = k.split('/')[-1]
        kk = k[5:] if k.startswith('data/') else k
        pref = ('data/', 'vol/data/')   # الباكات بتسجّل data/… والملفات السايبة vol/data/…
        in_pack = (any(x.startswith(p_ + f'oi_lz/{kk}') and x.endswith('.lzma') and '_idx' not in x for p_ in pref for x in A)
                   or any(x.startswith(p_ + f'{kk}') and x.endswith(('.lzma', '.js')) and '_idx' not in x for p_ in pref for x in A)
                   or any(x.startswith(p_ + f'{stem}') and x.endswith('.js') for p_ in pref for x in A)
                   or any(x.startswith(p_ + f'oi_lz/{stem}') and x.endswith('.lzma') and '_idx' not in x for p_ in pref for x in A))
        if not loose and not in_pack:
            (missing if k not in unavail else []).append(k) if k not in unavail else None
            continue
        if in_pack and not loose:
            packed += 1
            continue
        tot = body = titled = 0
        for f in loose:
            for r in load(os.path.join(data, f)):
                tot += 1
                if AR.search(r[1] or ''):
                    body += 1
                if AR.search(r[0] or ''):
                    titled += 1
        if tot and body == 0:
            empty.append(k)
        if tot and titled == 0:
            notitle.append(k)
    bad = []
    if missing:
        bad.append(f'{len(missing)} مفتاح كتاب بلا أصل: ' + ', '.join(missing[:6]))
    if empty:
        bad.append(f'{len(empty)} كتاب سايب بلا متن: ' + ', '.join(empty[:4]))
    if notitle:
        bad.append(f'{len(notitle)} كتاب سايب بلا عنوان: ' + ', '.join(notitle[:4]))
    un = sorted(k for k in unavail if k in real)
    head = (f'{len(real)} مفتاح كتاب · {len(real)-len(un)-len(missing)} لهم أصل '
            f'({packed} جوّه باك · {len(real)-len(un)-len(missing)-packed} سايب) · '
            f'{len(un)} معلّم unavailable: ' + ', '.join(un) +
            f' · {len(pseudo)} مفتاح مش كتاب (مستثنى)')
    if bad:
        return False, head + ' · ' + ' · '.join(bad)
    return True, head + ' · كل السايب لهم عنوان ومتن'


if __name__ == '__main__':
    ok, why = gate(sys.argv[1] if len(sys.argv) > 1 else '.')
    print(('PASS' if ok else 'FAIL' if ok is False else 'N/A'), '-', why)
    sys.exit(0 if ok else 1)
