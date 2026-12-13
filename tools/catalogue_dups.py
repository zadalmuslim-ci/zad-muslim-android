#!/usr/bin/env python3
# -*- coding: utf-8 -*-
"""أزواج الكتالوج: مين صف حقيقي ومين مُشتق، والفرق بين «نسخة تانية» و«صف زايد».

المشكلة اللي اتقاست: الغلاف بيتولد من (تصنيف + عنوان)، فصفين بنفس (تصنيف، عنوان)
بياخدوا نفس الغلاف والتست بيعدّ أقل من الصفوف.

الحكم مش من الشكل، من الدليل — لكل صف في الزوج:
  * pins  = عدد سطوره في `Integrity.kt` (ملفاتها متبصّمة ⇒ بتتشحن مع التطبيق)
  * disk  = عدد ملفاته في `assets/{,vol/}data/oi_lz/`
  * refs  = عدد الإشارات لمفتاحه في كود التطبيق خارج `oi_books.json`
الصنف:
  BOTH_SHIP   الاتنين بيشحنوا محتوى ⇒ **نسختان**، مش صف زايد. الشيل بيضيّع محتوى وبيكسر بصمة.
  STUB_ONLY   صف مُشتق بلا ملفات ولا بصمات ولا إشارات ⇒ صف زايد، يتشال.
  REAL_ONLY   المفتاح المُشتق بلا محتوى والمفتاح الحقيقي بيشحن ⇒ يتشال المُشتق.
  REVIEW      أي حالة تانية — بتتطبع ومش بتتلمس.

الاستخدام:
  python3 tools/catalogue_dups.py             # تصنيف وتقرير
  python3 tools/catalogue_dups.py --apply     # يشيل STUB_ONLY/REAL_ONLY بس
"""
import argparse, glob, json, os, re, sys

HERE = os.path.dirname(os.path.dirname(os.path.abspath(__file__)))
ASSETS = os.path.join(HERE, 'app', 'src', 'main', 'assets')
CAT = os.path.join(ASSETS, 'oi_books.json')
INTEG = os.path.join(HERE, 'app', 'src', 'main', 'java', 'com', 'zadmuslim', 'app2', 'Integrity.kt')
DERIVED = re.compile(r'^(data|dp)[:/]')


def _code_text():
    out = []
    for root, _d, files in os.walk(os.path.join(HERE, 'app', 'src', 'main')):
        for f in files:
            if not f.endswith(('.kt', '.java', '.js', '.xml')):
                continue
            p = os.path.join(root, f)
            if p == CAT:
                continue
            try:
                out.append(open(p, encoding='utf-8', errors='replace').read())
            except OSError:
                pass
    return '\n'.join(out)


def measure(books, integ_lines, code):
    m = {}
    for x in books:
        k = x['key']
        pins = sum(1 for l in integ_lines if 'oi_lz/' + k in l)
        disk = len(glob.glob(os.path.join(ASSETS, 'vol', 'data', 'oi_lz', glob.escape(k) + '*'))) \
            + len(glob.glob(os.path.join(ASSETS, 'data', 'oi_lz', glob.escape(k) + '*')))
        listed = 0
        for rel in (x.get('files') or []):
            if os.path.exists(os.path.join(ASSETS, rel)) or os.path.exists(os.path.join(ASSETS, 'vol', rel)):
                listed += 1
        refs = code.count('"%s"' % k) + code.count("'%s'" % k)
        m[k] = (pins, disk + listed, refs)
    return m


def classify(books, meas):
    groups = {}
    for x in books:
        groups.setdefault((x.get('cat'), x.get('name')), []).append(x)
    rows = []
    for (cat, name), v in groups.items():
        if len(v) < 2:
            continue
        for x in v:
            k = x['key']
            pins, disk, refs = meas[k]
            der = bool(DERIVED.match(k))
            ships = pins > 0 or disk > 0
            if ships:
                verdict = 'BOTH_SHIP' if all(meas[y['key']][0] > 0 or meas[y['key']][1] > 0 for y in v) else 'REVIEW'
            elif refs > 0:
                verdict = 'REVIEW'
            elif len(v) == 2 and der and not (meas[[y['key'] for y in v if y['key'] != k][0]][0] or meas[[y['key'] for y in v if y['key'] != k][0]][1]):
                verdict = 'REVIEW'
            else:
                verdict = 'STUB_ONLY' if der else 'REAL_ONLY'
            rows.append(dict(cat=cat, name=name, key=k, derived=der, pins=pins, disk=disk, refs=refs,
                             hidden=bool(x.get('hidden')), alias=x.get('alias') or '', verdict=verdict))
    return rows


def main():
    ap = argparse.ArgumentParser()
    ap.add_argument('--apply', action='store_true')
    a = ap.parse_args()
    data = json.load(open(CAT, encoding='utf-8'))
    books = data['books']
    integ_lines = open(INTEG, encoding='utf-8').read().splitlines()
    code = _code_text()
    meas = measure(books, integ_lines, code)
    rows = classify(books, meas)
    out = os.path.join(HERE, 'tools', 'CATALOGUE_DUPS.tsv')
    with open(out, 'w', encoding='utf-8') as f:
        f.write('key\tcat\tname\tderived\tpins\tdisk\trefs\thidden\talias\tverdict\n')
        for r in sorted(rows, key=lambda r: (r['name'], r['key'])):
            f.write('%s\t%s\t%s\t%d\t%d\t%d\t%d\t%d\t%s\t%s\n' % (
                r['key'], r['cat'], r['name'], r['derived'], r['pins'], r['disk'], r['refs'],
                1 if r['hidden'] else 0, r['alias'], r['verdict']))
    import collections
    c = collections.Counter(r['verdict'] for r in rows)
    print('كتبت %s · صفوف=%d · أزواج=%d' % (out, len(rows), len(rows) // 2))
    for k, n in c.most_common():
        print('  %-10s %d' % (k, n))
    drop = [r for r in rows if r['verdict'] in ('STUB_ONLY', 'REAL_ONLY')]
    print('قابل للشيل: %d · %s' % (len(drop), ', '.join(r['key'] for r in drop)))
    if not a.apply:
        print('(تشغيل بلا --apply: مفيش تعديل)')
        return 0
    keep = {r['key'] for r in drop}
    before = len(books)
    data['books'] = [x for x in books if x['key'] not in keep]
    with open(CAT, 'w', encoding='utf-8') as f:
        json.dump(data, f, ensure_ascii=False, indent=1)
        f.write('\n')
    print('شلت %d صف · الكتالوج %d -> %d' % (len(keep), before, len(data['books'])))
    return 0


if __name__ == '__main__':
    sys.exit(main())
