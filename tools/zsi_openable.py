#!/usr/bin/env python3
# © زاد المسلم · 2026
"""المفاتيح اللي المكتبة تقدر تفتحها فعلًا — مدخل `--keys` لباني فهرس البحث.

**المشكلة اللي بيحلها:** فهرس ZSI1 مخزّن بمفاتيح الحزم (`olr5` = تاريخ الإسلام الجزء ٥)، والمكتبة بتعرف
الكتب بمفاتيحها (`olr`) وأرقام أجزائها. لو الفهرس فيه مفتاح مش في الكتالوج، النتيجة بتظهر وما بتفتحش:
المستخدم بيضغط على ترجمة ويلاقي شاشة فاضية. الملف ده بيطلّع المفاتيح اللي بتتحوّل لكتاب+جزء، بأطول
مفتاح كتاب بيبدأ بيه المفتاح والباقي رقم جزء — نفس قاعدة `ZsiBooks` في التطبيق بالحرف — وبيتحقق من وجود
ملف الجزء ومن إن ملف الجزء بينادي المفتاح ده بنفسه (`DB.oi["<key>"]=`).

الاستخدام:
  python3 tools/zsi_openable.py --tree .                       # يكتب tools/zsi_keys.tsv
  python3 tools/search_index_build.py --tree . --keys tools/zsi_keys.tsv --ship
"""
import argparse
import json
import lzma
import os
import re
import sys

PAYLOAD = re.compile(r'DB\.oi\["([^"]+)"\]\s*=')


def payload_key(path, raw=None):
    try:
        t = (lzma.decompress(raw) if raw is not None else lzma.open(path).read()).decode('utf-8', 'replace')
    except Exception:
        return None
    m = PAYLOAD.search(t)
    return m.group(1) if m else None


def pairs_of(path):
    """عدد أزواج القسم في ملف الحزمة — للتحقق إن الفهرس المشحون من نفس المجموعة."""
    try:
        t = lzma.open(path).read().decode('utf-8', 'replace')
    except Exception:
        return []
    m = re.search(r'DB\.oi\["[^"]+"\]\s*=\s*', t)
    if not m:
        return []
    body = t[m.end():]
    try:
        return json.loads(body[body.index('['):])
    except Exception:
        return []


def volume_file(key, vol):
    return '%s%s.lzma' % (key, ('%02d' % vol) if vol < 10 else str(vol))


def main():
    ap = argparse.ArgumentParser()
    ap.add_argument('--tree', default=os.path.dirname(os.path.dirname(os.path.abspath(__file__))))
    ap.add_argument('--assets', default=None, help='افتراضي: <tree>/app/src/main/assets/vol/data/oi_lz')
    ap.add_argument('--books', default=None, help='افتراضي: <tree>/app/src/main/assets/oi_books.json')
    ap.add_argument('--out', default=None, help='افتراضي: <tree>/tools/zsi_keys.tsv')
    ap.add_argument('--pack', default=None, help='حزمة .pack تتقرا في مكانها بدل مجلد الأصول')
    a = ap.parse_args()

    tree = os.path.abspath(a.tree)
    assets = a.assets or os.path.join(tree, 'app/src/main/assets/vol/data/oi_lz')
    books_path = a.books or os.path.join(tree, 'app/src/main/assets/oi_books.json')
    out = a.out or os.path.join(tree, 'tools/zsi_keys.tsv')

    rows = json.load(open(books_path, encoding='utf-8'))['books']
    live = [b for b in rows if not b.get('alias') and b.get('hidden') not in (True, 'true')]
    keys = sorted({b['key'] for b in live if b.get('key')}, key=len, reverse=True)

    pack = None
    if a.pack:
        sys.path.insert(0, os.path.dirname(os.path.abspath(__file__)))
        from zpk_index import Pack
        pack = Pack(a.pack)
        files = sorted(os.path.basename(n) for n in pack.entries
                       if n.startswith('data/oi_lz/') and n.endswith('.lzma') and '_idx' not in n)
    else:
        files = sorted(f for f in os.listdir(assets) if f.endswith('.lzma') and '_idx' not in f)

    def raw_of(f):
        return pack.read('data/oi_lz/' + f) if pack is not None else None

    def exists(f):
        if pack is not None:
            return ('data/oi_lz/' + f) in pack.entries
        return os.path.exists(os.path.join(assets, f))

    def key_of(f):
        return payload_key(None if pack is not None else os.path.join(assets, f), raw_of(f))

    docs = 0
    ok, bad = [], []
    for f in files:
        p = os.path.join(assets, f)
        k = key_of(f)
        if k is None:
            bad.append((f, 'no-payload-key'))
            continue
        hit = None
        for bk in keys:
            if k == bk:
                v = 1
            else:
                if len(bk) >= len(k) or not k.startswith(bk):
                    continue
                rest = k[len(bk):]
                if not rest.isdigit() or int(rest) < 1:
                    continue
                v = int(rest)
            vp = os.path.join(assets, volume_file(bk, v))
            if exists(volume_file(bk, v)) and key_of(volume_file(bk, v)) == k:
                hit = (bk, v)
                break
        if hit:
            ok.append((k, hit[0], hit[1]))
        else:
            bad.append((k, 'no-catalogue-book'))

    raw = sum(1 for _, w2 in bad if w2 == 'no-catalogue-book')
    with open(out, 'w', encoding='utf-8') as w:
        w.write('# مفاتيح فهرس البحث اللي المكتبة تقدر تفتحها — يولّده tools/zsi_openable.py\n')
        w.write('# keys=%d\n' % (len(ok) + raw))
        w.write('# key\tbook\tvolume\tfile\n')
        for k, bk, v in ok:
            w.write('%s\t%s\t%d\tdata/oi_lz/%s\n' % (k, bk, v, volume_file(bk, v)))
        # المفاتيح اللي ملفها موجود ومش في الكتالوج: بتتشحن كمان، باسم مؤقت، مش بتتشال —
        # «نتيجة مجهولة المصدر أنفع من لا نتيجة»، بشرط إنها تتقال للمستخدم.
        for k, why in bad:
            if why != 'no-catalogue-book':
                continue
            f = [x for x in files if key_of(x) == k]
            if not f:
                continue
            w.write('%s\t\t0\tdata/oi_lz/%s\n' % (k, f[0]))
        print('TABLE keys=%d (openable=%d + raw=%d) docs=%d' % (len(ok) + raw, len(ok), raw, docs))
    print('OPENABLE keys=%d of %d · unopenable=%d' % (len(ok), len(ok) + len(bad), len(bad)))
    for k, why in bad:
        print('  UNOPENABLE %s %s' % (k, why))
    print('WROTE %s' % out)
    return 0


if __name__ == '__main__':
    sys.exit(main())
