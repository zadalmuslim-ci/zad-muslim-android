#!/usr/bin/env python3
# © زاد المسلم · 2026
"""G_INDEX_MAP: كل مدخل في index_map.json يشاور على أقسام موجودة فعلًا."""
import json, lzma, os, re, sys

HEAD = re.compile(r'^(.*?DB\.oi(Idx)?\["[^"]+"\]=)', re.S)


def _n(path):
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
    return len(obj)


def gate(root='.'):
    data = os.path.join(root, 'app/src/main/assets/vol/data/oi_lz')
    mp = os.path.join(data, 'index_map.json')
    if not os.path.exists(mp):
        return None, 'مفيش index_map.json — غير مقيس'
    j = json.load(open(mp, encoding='utf-8'))
    books = j.get('books')
    if not isinstance(books, dict) or not books:
        return False, 'MISSING: index_map.json بلا books — صفر مدخل مقيس، مش PASS'
    bad, checked = [], 0
    for key, runs in books.items():
        files = sorted(f for f in os.listdir(data)
                       if f.startswith(key) and f.endswith('.lzma') and '_idx' not in f)
        if not files:
            bad.append(f'{key}: مفيش ملف')
            continue
        total = sum(_n(os.path.join(data, f)) for f in files)
        for r in runs:
            checked += 1
            if not (0 <= r['start'] < total and 0 < r['len'] <= total - r['start']):
                bad.append(f"{key}: {r['start']}+{r['len']} خارج {total}")
    if bad:
        return False, f'{len(bad)} مدخل خارج المدى: ' + ' · '.join(bad[:5])
    return True, f'{checked} مدخل · كلها داخل المدى'


def gate_long_title(root='.'):
    """G_LONG_TITLE: كل قسم في long_title_map داخل المدى + طبع توزيع التصنيف."""
    data = os.path.join(root, 'app/src/main/assets/vol/data/oi_lz')
    mp = os.path.join(data, 'long_title_map.json')
    if not os.path.exists(mp):
        return None, 'مفيش long_title_map.json — غير مقيس'
    j = json.load(open(mp, encoding='utf-8'))
    books = j.get('books')
    if not isinstance(books, dict) or not books:
        return False, 'MISSING: long_title_map.json بلا books — صفر قسم مقيس، مش PASS'
    bad, checked = [], 0
    for key, secs in books.items():
        files = sorted(f for f in os.listdir(data)
                       if f.startswith(key) and f.endswith('.lzma') and '_idx' not in f)
        if not files:
            bad.append(f'{key}: مفيش ملف')
            continue
        total = sum(_n(os.path.join(data, f)) for f in files)
        for s in secs:
            checked += 1
            if not (0 <= s < total):
                bad.append(f'{key}: قسم {s} خارج {total}')
    c = j.get('counts')
    if not isinstance(c, dict):
        return False, 'MISSING: long_title_map.json بلا counts — التصنيف مش مقيس'
    lacking = [k for k in ('أ', 'ب', 'ج', 'مجهول') if k not in c]
    if lacking:
        return False, 'MISSING: counts ناقص ' + '، '.join(lacking) + ' — التصنيف مش مقيس كامل'
    dist = ' · '.join(f'{k}={c[k]}' for k in ('أ', 'ب', 'ج', 'مجهول'))
    if bad:
        return False, f'{len(bad)} مدخل خارج المدى: ' + ' · '.join(bad[:5])
    return True, f'{checked} قسم موسوم · التصنيف: {dist}'


if __name__ == '__main__':
    root = sys.argv[1] if len(sys.argv) > 1 else '.'
    a = gate(root)
    b = gate_long_title(root)
    print(('PASS' if a[0] else 'FAIL' if a[0] is False else 'N/A'), '- G_INDEX_MAP:', a[1])
    print(('PASS' if b[0] else 'FAIL' if b[0] is False else 'N/A'), '- G_LONG_TITLE:', b[1])
    sys.exit(0 if (a[0] is not False and b[0] is not False) else 1)
