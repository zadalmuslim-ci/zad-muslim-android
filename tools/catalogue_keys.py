#!/usr/bin/env python3
# -*- coding: utf-8 -*-
"""نموذج المفتاح في الكتالوج: مفتاح كود قصير هو النموذج، والنص المباشر مش صف.

السبب الجذري (مقيس ١٤ ديسمبر ٢٠٢٦): `oi_books.json` فيه نموذجين للمفاتيح بيتعايشوا —
مفاتيح كود (`olc`, `z004`, `ojr`) ومفاتيح نص مباشر (`data:…`, `dp:…`, `data/…`). نفس الكتاب
متسجّل بالاتنين، والغلاف بصمته (تصنيف + عنوان) فبيتصادم.

الأدوار اللي اتقاس إن الملف بيخلطها:
  BOOK      صف كتاب بمفتاح كود ومصدر OpenITI.
  DATASET   صف بمفتاح مباشر + `shape` + `glob` — قارئ مُهيكل داخلي (حديث/آيات/أبيات/مقاطع)،
            مش كتاب في المكتبة. شيله بيفقد محتوى، ودمجه بيكسر القارئ.
  STUB      مفتاح مباشر بلا ملفات ولا بصمات ولا `glob` — صف زايد، يتشال.
  DUP_SRC   صفان بنفس معرّف ملف المصدر — نفس النص مرتين.

الاستخدام:
  python3 tools/catalogue_keys.py            # تقرير + كتابة tools/CATALOGUE_KEYS.tsv
  python3 tools/catalogue_keys.py --apply    # يشيل STUB بس
"""
import argparse, collections, glob, json, os, re, sys

HERE = os.path.dirname(os.path.dirname(os.path.abspath(__file__)))
A = os.path.join(HERE, 'app', 'src', 'main', 'assets')
CAT = os.path.join(A, 'oi_books.json')
INTEG = os.path.join(HERE, 'app', 'src', 'main', 'java', 'com', 'zadmuslim', 'app2', 'Integrity.kt')
DER = re.compile(r'^(data|dp)[:/]')
SRC = re.compile(r'([0-9]{4}[A-Z][A-Za-z]+\.[A-Za-z]+\.[A-Za-z0-9]+-ara1)')


def load():
    return json.load(open(CAT, encoding='utf-8'))


def shipped(x, integ):
    k = x['key']
    pins = sum(1 for l in integ if 'oi_lz/' + k in l)
    disk = 0
    for rel in (x.get('files') or []):
        if os.path.exists(os.path.join(A, rel)) or os.path.exists(os.path.join(A, 'vol', rel)):
            disk += 1
    for base in ('vol/data/oi_lz', 'data/oi_lz'):
        disk += len(glob.glob(os.path.join(A, base, glob.escape(k) + '*')))
    return pins, disk


def main():
    ap = argparse.ArgumentParser()
    ap.add_argument('--apply', action='store_true')
    a = ap.parse_args()
    data = load()
    books = data['books']
    integ = open(INTEG, encoding='utf-8').read().splitlines()
    byname = collections.defaultdict(list)
    bysrc = collections.defaultdict(list)
    for x in books:
        byname[x.get('name')].append(x['key'])
        for m in set(SRC.findall(str(x.get('lic') or ''))):
            bysrc[m].append(x['key'])
    rows = []
    for x in books:
        k = x['key']
        pins, disk = shipped(x, integ)
        direct = bool(DER.match(k))
        sibs = [y for y in byname.get(x.get('name'), []) if y != k and (bool(DER.match(y)) != direct)]
        srcs = sorted({m for m in SRC.findall(str(x.get('lic') or ''))})
        srcdup = [y for m in srcs for y in bysrc[m] if y != k]
        if direct and (x.get('glob') or x.get('shape')):
            role = 'DATASET'
        elif direct and pins == 0 and disk == 0:
            role = 'STUB'
        elif direct:
            role = 'DATASET'
        elif srcdup and any(not DER.match(y) for y in srcdup):
            role = 'DUP_SRC'
        else:
            role = 'BOOK'
        rows.append(dict(key=k, name=x.get('name', ''), cat=x.get('cat', ''), direct=direct, role=role,
                         pins=pins, disk=disk, shape=x.get('shape') or '', glob=x.get('glob') or '',
                         alias=x.get('alias') or '', code_sib=','.join(sibs), src_dup=','.join(srcdup)))
    out = os.path.join(HERE, 'tools', 'CATALOGUE_KEYS.tsv')
    with open(out, 'w', encoding='utf-8') as f:
        f.write('key\tcat\tname\trole\tdirect\tpins\tdisk\tshape\tglob\talias\tcode_sibling\tsrc_dup\n')
        for r in sorted(rows, key=lambda r: (r['role'], r['key'])):
            f.write('%s\t%s\t%s\t%s\t%d\t%d\t%s\t%s\t%s\t%s\t%s\t%s\n' % (
                r['key'], r['cat'], r['name'], r['role'], r['direct'], r['pins'], r['disk'],
                r['shape'], r['glob'], r['alias'], r['code_sib'], r['src_dup']))
    c = collections.Counter(r['role'] for r in rows)
    print('كتبت %s · صفوف=%d' % (out, len(rows)))
    for k, n in c.most_common():
        print('  %-8s %d' % (k, n))
    direct = [r for r in rows if r['direct']]
    print('مفاتيح مباشرة: %d · منها لها نظير بمفتاح كود: %d · بلا نظير: %d'
          % (len(direct), sum(1 for r in direct if r['code_sib']), sum(1 for r in direct if not r['code_sib'])))
    stubs = [r for r in rows if r['role'] == 'STUB']
    print('STUB: %d · %s' % (len(stubs), ', '.join(r['key'] for r in stubs)))
    srcdups = sum(1 for m, v in bysrc.items() if len(v) > 1)
    cover = collections.Counter((x.get('cat'), x.get('name')) for x in books)
    print('أزواج بنفس المصدر: %d · أزواج بنفس (تصنيف+عنوان): %d' % (srcdups, sum(1 for v in cover.values() if v > 1)))
    if not a.apply:
        print('(بلا --apply: مفيش تعديل)')
        return 0
    keep = {r['key'] for r in stubs}
    if keep:
        before = len(books)
        data['books'] = [x for x in books if x['key'] not in keep]
        with open(CAT, 'w', encoding='utf-8') as f:
            json.dump(data, f, ensure_ascii=False, indent=1)
            f.write('\n')
        print('شلت %d STUB · %d -> %d' % (len(keep), before, len(data['books'])))
    return 0


if __name__ == '__main__':
    sys.exit(main())
