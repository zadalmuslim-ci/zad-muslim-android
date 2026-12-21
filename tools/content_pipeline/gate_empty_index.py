#!/usr/bin/env python3
"""بوابة الفهرس الفاضي: أي **كتاب** معروض فهرسه فاضي ⇒ FAIL باسمه.

ليه: كتاب متنه كامل وفهرسه فاضي = المستخدم يفتحه يلاقي كتاب بلا فصول.
اللي بيتقاس: `oi_index.js` مقابل `oi_books.json`.

**قرار main ٢١ ديسمبر ٢٠٢٦ — البوابة كانت بتعدّ صفوف مجلدات كتبًا:**
`oi_books.json` فيه ٣٣٢ كتاب + ١١٩٦ صف مجلد (`volume_of`)، والفهرس مفهرس **بمفتاح الكتاب**.
البوابة كانت بتاخد كل صف معروض (بما فيهم `admuf01`) وتدوّر عليه في الفهرس بمفتاحه هو،
فطلع «١٢٥٦ من ١٥١٧ فاضي» على مكتبة كل كتبها عندها متن. القاعدة الجديدة:
  ١) صف المجلد بيتدمج في كتابه (`volume_of`) قبل العدّ.
  ٢) البحث في الفهرس بمفتاح الكتاب.
  ٣) `--canary` بيبني شجرة سليمة ويشترط صفر، وبعدها يفرّغ فهرس كتاب ويشترط الأحمر.

Usage: gate_empty_index.py [ROOT] [--canary]   Exit: 0 = PASS · 1 = FAIL · 2 = الملفات مش موجودة
"""
import json
import os
import sys


def load(root):
    idx = os.path.join(root, 'corpus/oi_index.js')
    books = os.path.join(root, 'app/src/main/assets/oi_books.json')
    s = open(idx, encoding='utf-8').read()
    i = s.index('DB.oiIdx=') + len('DB.oiIdx=')
    bundle = json.loads(s[i:s.rindex('}') + 1])
    cat = json.load(open(books, encoding='utf-8'))['books']
    return bundle, cat


def truthy(v):
    return str(v).strip().lower() in ('true', '1', 'yes')


def nonempty(v):
    return bool(v) and any((x or '').strip() for sec in v for x in (sec.get('secs') or []))


def books_view(cat):
    """مفتاح الكتاب → هل ظاهر للمستخدم؟ (بيضم صفوف مجلداته)"""
    out = {}
    for b in cat:
        k = b.get('key')
        if not k or ':' in k or '/' in k:
            continue
        parent = b.get('volume_of')
        book = parent if isinstance(parent, str) and parent else k
        shown = not (truthy(b.get('hidden')) or truthy(b.get('unavailable')) or truthy(b.get('alias')))
        cur = out.setdefault(book, {'shown': False, 'volumes': 0})
        if parent:
            cur['volumes'] += 1
        if shown:
            cur['shown'] = True
    return out


def audit(root):
    bundle, cat = load(root)
    books = books_view(cat)
    shown = {k: v for k, v in books.items() if v['shown']}
    lz = os.path.join(root, 'app/src/main/assets/vol/data/oi_lz')
    files = set()
    if os.path.isdir(lz):
        files = {f[:-len('.lzma')] for f in os.listdir(lz) if f.endswith('.lzma') and not f.endswith('_idx.lzma')}

    cat_files = {}
    for b in cat:
        k = b.get('key')
        if k:
            cat_files[k] = [x for x in (b.get('files') or []) if isinstance(x, str)]
    assets = os.path.join(root, 'app/src/main/assets')

    def has_text(key):
        # 2026-12-21 (main): المتن مش دايماً .lzma. ست كتب طلعت «فاضية» ومتنها موجود:
        # hisn106.js · tafsir_jalalayn.js · kalila.js · tafsir_mokhtasar.js · tafsir_muyassar.js · riyad.js.
        # المصدر الرابع: مسارات الكتالوج نفسه (files)، بتتحل من assets/ أو assets/vol/.
        if any(f == key or (f.startswith(key) and f[len(key):].isdigit()) for f in files):
            return True
        for rel in cat_files.get(key, []):
            if os.path.isfile(os.path.join(assets, rel)) or os.path.isfile(os.path.join(assets, 'vol', rel)):
                return True
        return False

    no_index = sorted(k for k in shown if not nonempty(bundle.get(k)))
    no_text = sorted(k for k in no_index if not has_text(k))
    # 2026-12-21 (main): «فاضي» = مفيش فهرس **ومفيش متن في أي مصدر**. كتاب له متن في vol
    # ومش في الحزمة مش فاضي — ده «متن بلا فهرس عناوين»، وبيتطبع كتحذير مش كفشل.
    return {'books': len(books), 'shown': len(shown),
            'vol_rows': sum(v['volumes'] for v in books.values()),
            'no_index': no_index, 'bad': no_text,
            'indexed_but_no_text': sorted(k for k in shown if k not in no_index and not has_text(k))}


def report(d, tag='G_EMPTY_INDEX'):
    print('%s: كتب %d · معروض %d كتاب (%d صف مجلد مدموج) · بلا فهرس %d · بلا متن %d · **فاضي (الاتنين)** %d'
          % (tag, d['books'], d['shown'], d['vol_rows'], len(d['no_index']), len(d['bad']), len(d['bad'])))
    if d['no_index'] and not d['bad']:
        print('  تحذير (متن موجود · فهرس عناوين مش في الحزمة): %d كتاب' % len(d['no_index']))
    if d['bad']:
        print('  FAIL (فاضي فعلًا):', ' '.join(d['bad'][:60]))
        return 1
    print('  PASS')
    return 0


def canary():
    """الاتجاهين: شجرة سليمة ⇒ صفر · ومتن بلا فهرس ⇒ صفر (تحذير) · وبلا الاتنين ⇒ أحمر."""
    import tempfile
    ok = True
    with tempfile.TemporaryDirectory() as d:
        os.makedirs(os.path.join(d, 'corpus'))
        os.makedirs(os.path.join(d, 'app/src/main/assets/vol/data/oi_lz'))
        json.dump({'books': [
            {'key': 'aaa', 'name': 'كتاب'},
            {'key': 'aaa01', 'volume_of': 'aaa'},
            {'key': 'aaa02', 'volume_of': 'aaa'},
            {'key': 'bbb', 'name': 'مخفي', 'hidden': True},
        ]}, open(os.path.join(d, 'app/src/main/assets/oi_books.json'), 'w', encoding='utf-8'), ensure_ascii=False)

        def write_index(entry):
            open(os.path.join(d, 'corpus/oi_index.js'), 'w', encoding='utf-8').write(
                'DB.oiIdx=%s;' % json.dumps({'aaa': entry, 'bbb': []}, ensure_ascii=False))

        write_index([{'secs': ['باب أول']}])
        r = audit(d)
        good = (r['shown'] == 1 and not r['bad'])
        ok = ok and good
        print('CANARY gate_empty_index شجرة سليمة: معروض=%d فاضي=%d %s'
              % (r['shown'], len(r['bad']), 'OK' if good else 'FAIL — بوابة حمرا على شجرة سليمة'))
        write_index([])
        open(os.path.join(d, 'app/src/main/assets/vol/data/oi_lz/aaa01.lzma'), 'wb').write(b'x')
        r2 = audit(d)
        good2 = (not r2['bad'] and r2['no_index'] == ['aaa'])
        ok = ok and good2
        print('CANARY gate_empty_index متن بلا فهرس: فاضي=%d تحذير=%d %s'
              % (len(r2['bad']), len(r2['no_index']), 'OK' if good2 else 'FAIL — عدّه فاضي وهو عنده متن'))
        os.remove(os.path.join(d, 'app/src/main/assets/vol/data/oi_lz/aaa01.lzma'))
        r3 = audit(d)
        good3 = (r3['bad'] == ['aaa'])
        ok = ok and good3
        print('CANARY gate_empty_index بلا متن ولا فهرس: فاضي=%s %s'
              % (r3['bad'], 'OK — مسك العيب' if good3 else 'FAIL — العيب عدّى'))
    print('CANARY gate_empty_index %s' % ('OK' if ok else 'FAIL'))
    return 0 if ok else 1


def main():
    args = [a for a in sys.argv[1:] if not a.startswith('--')]
    root = args[0] if args else '.'
    if '--canary' in sys.argv:
        return canary()
    try:
        d = audit(root)
    except Exception as e:
        print('G_EMPTY_INDEX: الملفات مش مقروءة —', e)
        return 2
    return report(d)


if __name__ == '__main__':
    sys.exit(main())
