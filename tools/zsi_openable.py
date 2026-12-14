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
import functools
import json
import lzma
import os
import re
import sys

PAYLOAD = re.compile(r'DB\.oi\["([^"]+)"\]\s*=')


PREFIX_BYTES = 16384


def payload_key(path, raw=None):
    try:
        if raw is not None:
            t = lzma.decompress(raw).decode('utf-8', 'replace')
        else:
            with lzma.open(path) as fh:
                t = fh.read(PREFIX_BYTES).decode('utf-8', 'replace')
            if not PAYLOAD.search(t):
                # احتياط: مفتاح مش في البادئة ⇒ نفك الجزء كله زي الأول (مش بنغيّر نتيجة أبدًا)
                with lzma.open(path) as fh:
                    t = fh.read().decode('utf-8', 'replace')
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


# مفاتيح الحزمة اللي هي **نفس الكتاب** الموجود في الكتالوج بصيغة تانية (مش كتاب جديد).
# القياس اللي بنى الجدول (١٢ ديسمبر ٢٠٢٦): riyad01.lzma فيه ٤٧١ قسمًا وriyad.js فيه ٤٧١ بابًا،
# و٤٧١/٤٧١ عنوانًا متطابق **بالترتيب**؛ والترويسة بتقول نفس الطبعة (مكتبة تراث ٢٣٤٨، تحقيق د. ماهر ياسين الفحل).
# المدخل التاني في الكتالوج كان بيخلي رياض الصالحين يظهر مرتين في المكتبة.
SAME_WORK = {
    'riyad1': ('ry12014', 'رياض الصالحين — نفس الكتاب ونفس الطبعة: ٤٧١ بابًا في الاتنين، والعناوين متطابقة بالترتيب ٤٧١/٤٧١'),
}


def main():
    ap = argparse.ArgumentParser()
    ap.add_argument('--tree', default=os.path.dirname(os.path.dirname(os.path.abspath(__file__))))
    ap.add_argument('--assets', default=None, help='افتراضي: <tree>/app/src/main/assets/vol/data/oi_lz')
    ap.add_argument('--books', default=None, help='افتراضي: <tree>/app/src/main/assets/oi_books.json')
    ap.add_argument('--out', default=None, help='افتراضي: <tree>/tools/zsi_keys.tsv')
    ap.add_argument('--pack', default=None, help='حزمة .pack تتقرا في مكانها بدل مجلد الأصول')
    ap.add_argument('--check', action='store_true', help='مقارنة الجدول المشحون بالمولَّد: خروج ٢ لو فيه فرق')
    a = ap.parse_args()

    tree = os.path.abspath(a.tree)
    assets = a.assets or os.path.join(tree, 'app/src/main/assets/vol/data/oi_lz')
    books_path = a.books or os.path.join(tree, 'app/src/main/assets/oi_books.json')
    # الافتراضي: الملف المشحون اللي التطبيق بيقراه في وضع --check؛ والكتابة العادية لـtools/zsi_keys.tsv.
    out = a.out or os.path.join(
        tree, 'app/src/main/assets/zsi_keys.tsv' if a.check else 'tools/zsi_keys.tsv')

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

    @functools.lru_cache(maxsize=None)
    def key_of(f):
        return payload_key(None if pack is not None else os.path.join(assets, f), raw_of(f))

    # These physical volumes have distinct text but all declare DB.oi["ojc"].
    # Give each volume a routing ID; the app still parses its original payload key.
    ojc_vols = {}
    for f in files:
        m = re.fullmatch(r'ojc(\d+)\.lzma', f)
        if m and 'ojc' in keys and key_of(f) == 'ojc':
            ojc_vols[f] = int(m[1])

    docs = 0
    ok, bad = [], []
    for f in files:
        if len(ojc_vols) > 1 and f in ojc_vols:
            v = ojc_vols[f]
            ok.append(('ojc' + str(v), 'ojc', v))
            continue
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
        if hit and f != volume_file(hit[0], hit[1]):
            raise ValueError(f'Ambiguous source for search key {k}: {f}')
        if hit:
            ok.append((k, hit[0], hit[1]))
        else:
            bad.append((k, 'no-catalogue-book'))

    # مفاتيح ملفها هو **نفس الكتاب** الموجود في الكتالوج بصيغة تانية — مش كتاب جديد.
    # بتتحوّل لكتاب الكتالوج عشان تتعرض باسمه وتتفتح، وما بتاخدش مدخل كتالوج تاني:
    # مدخل تاني = نفس الكتاب مرتين في المكتبة، وده اللي محمد رافضه.
    same = {}
    for k, why in list(bad):
        if why != 'no-catalogue-book' or k not in SAME_WORK:
            continue
        bk = SAME_WORK[k][0]
        if bk not in keys:
            continue
        same[k] = bk
    bad = [b for b in bad if b[0] not in same]

    raw = sum(1 for _, w2 in bad if w2 == 'no-catalogue-book')
    import io as _io
    buf = _io.StringIO()
    w = buf if a.check else open(out, 'w', encoding='utf-8')
    if True:
        w.write('# مفاتيح فهرس البحث اللي المكتبة تقدر تفتحها — يولّده tools/zsi_openable.py\n')
        w.write('# keys=%d\n' % (len(ok) + len(same) + raw))
        w.write('# key\tbook\tvolume\tfile\n')
        for k, bk, v in ok:
            w.write('%s\t%s\t%d\tdata/oi_lz/%s\n' % (k, bk, v, volume_file(bk, v)))
        for k, bk in sorted(same.items()):
            f = [x for x in files if key_of(x) == k]
            if not f:
                continue
            w.write('%s\t%s\t1\tdata/oi_lz/%s\n' % (k, bk, f[0]))
        # المفاتيح اللي ملفها موجود ومش في الكتالوج: بتتشحن كمان، باسم مؤقت، مش بتتشال —
        # «نتيجة مجهولة المصدر أنفع من لا نتيجة»، بشرط إنها تتقال للمستخدم.
        for k, why in bad:
            if why != 'no-catalogue-book':
                continue
            f = [x for x in files if key_of(x) == k]
            if not f:
                continue
            w.write('%s\t\t0\tdata/oi_lz/%s\n' % (k, f[0]))
        print('TABLE keys=%d (openable=%d + same-work=%d + raw=%d) docs=%d' % (len(ok) + len(same) + raw, len(ok), len(same), raw, docs))
        for k, bk in sorted(same.items()):
            print('  SAME_WORK %s -> %s (%s)' % (k, bk, SAME_WORK[k][1]))
    if a.check:
        try:
            cur = _io.open(out, encoding='utf-8').read()
        except OSError:
            print('MISSING %s' % out)
            return 2
        if cur != buf.getvalue():
            print('DRIFT %s — الجدول المشحون مش زي المولَّد' % out)
            import difflib
            for line in list(difflib.unified_diff(cur.splitlines(), buf.getvalue().splitlines(), lineterm='', n=0))[:12]:
                print('  ' + line)
            return 2
        print('MATCH %s' % out)
        return 0
    print('OPENABLE keys=%d of %d · unopenable=%d' % (len(ok), len(ok) + len(bad), len(bad)))
    for k, why in bad:
        print('  UNOPENABLE %s %s' % (k, why))
    print('WROTE %s' % out)
    return 0


if __name__ == '__main__':
    sys.exit(main())
