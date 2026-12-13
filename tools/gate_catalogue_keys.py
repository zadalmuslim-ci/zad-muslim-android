#!/usr/bin/env python3
# -*- coding: utf-8 -*-
"""G391 — نموذج مفتاح الكتالوج: مفتاح كود للكتاب، والنص المباشر مايبقاش صف مكتبة.

السبب الجذري (مقيس ١٤ ديسمبر ٢٠٢٦): `oi_books.json` فيه نموذجين للمفاتيح بيتعايشوا —
مفاتيح كود (`olc`, `z004`, `ojr`) ومفاتيح نص مباشر (`data:…`, `dp:…`, `data/…`). الكتاب
الواحد متسجّل بالاتنين، والغلاف بصمته (تصنيف + عنوان) فبيتصادم.

البوابة بتقفل الحالة القايمة وتمنع أي صف جديد:
  C1  أي مفتاح مباشر مش في `tools/CATALOGUE_KEYS_BASELINE.tsv` ⇒ FAIL (صف جديد بنموذج قديم)
  C2  أي صف ظاهر في المكتبة بمفتاح مباشر ⇒ FAIL (الظاهر لازم مفتاح كود)
  C3  أي غلاف مكرر بين الصفوف الظاهرة مش في `tools/CATALOGUE_COVER_BASELINE.tsv` ⇒ FAIL
  C4  عدد أزواج الغلاف المكرر ما يزيدش عن خط الأساس ⇒ FAIL (المؤشر بيتحسّن مش بيتدهور)
  C5  خط الأساس فيه مفتاح مش موجود في الملف ⇒ FAIL: الخط لازم يتقلّص بمولّد، مش يتسيب
كود الخروج: ٠ = PASS · ١ = FAIL · ٢ = مدخلات ناقصة (مش PASS)
"""
import argparse, collections, csv, json, os, re, shutil, sys, tempfile

HERE = os.path.dirname(os.path.dirname(os.path.abspath(__file__)))
A = os.path.join(HERE, 'app', 'src', 'main', 'assets')
CAT = os.path.join(A, 'oi_books.json')
BASE = os.path.join(HERE, 'tools', 'CATALOGUE_KEYS_BASELINE.tsv')
COVER = os.path.join(HERE, 'tools', 'CATALOGUE_COVER_BASELINE.tsv')
DER = re.compile(r'^(data|dp)[:/]')


def _tsv(p, col):
    with open(p, encoding='utf-8') as f:
        return [r[col] for r in csv.DictReader(f, delimiter='\t') if r.get(col)]


def check(root=HERE):
    cat = os.path.join(root, 'app', 'src', 'main', 'assets', 'oi_books.json')
    base = os.path.join(root, 'tools', 'CATALOGUE_KEYS_BASELINE.tsv')
    cover_p = os.path.join(root, 'tools', 'CATALOGUE_COVER_BASELINE.tsv')
    for p in (cat, base, cover_p):
        if not os.path.isfile(p):
            return 2, 'مدخل ناقص: %s — مفيش قياس' % os.path.relpath(p, root)
    books = json.load(open(cat, encoding='utf-8'))['books']
    base_keys = set(_tsv(base, 'key'))
    base_covers = {(r['cat'], r['name']) for r in csv.DictReader(open(cover_p, encoding='utf-8'), delimiter='\t')}
    keys = {x['key'] for x in books}
    fails = []
    new_direct = [k for k in keys if DER.match(k) and k not in base_keys]
    if new_direct:
        fails.append('C1 صف جديد بمفتاح مباشر: %s' % ', '.join(sorted(new_direct)[:6]))
    vis = [x for x in books if not (x.get('hidden') is True) and not x.get('alias')]
    vis_direct = [x['key'] for x in vis if DER.match(x['key']) and x['key'] not in base_keys]
    if vis_direct:
        fails.append('C2 صف ظاهر بمفتاح مباشر: %s' % ', '.join(vis_direct[:6]))
    g = collections.Counter((x.get('cat'), x.get('name')) for x in vis)
    pairs = {k for k, v in g.items() if v > 1}
    new_pairs = pairs - base_covers
    if new_pairs:
        fails.append('C3 غلاف مكرر جديد: %s' % '; '.join(n for _c, n in sorted(new_pairs)[:4]))
    if len(pairs) > len(base_covers):
        fails.append('C4 أزواج الغلاف %d > خط الأساس %d' % (len(pairs), len(base_covers)))
    gone = sorted(k for k in base_keys if k not in keys)
    if gone:
        fails.append('C5 خط الأساس فيه مفاتيح اتشالت (%d) — قلّص الخط بالمولّد: %s'
                     % (len(gone), ', '.join(gone[:4])))
    all_cover = collections.Counter((x.get('cat'), x.get('name')) for x in books)
    all_pairs = sum(1 for v in all_cover.values() if v > 1)
    stat = ('صفوف=%d · ظاهرة=%d · أغلفة=%d · مفاتيح مباشرة=%d · خط الأساس=%d · أزواج غلاف ظاهرة=%d/%d · أزواج غلاف بكل الصفوف=%d'
            % (len(books), len(vis), len(g), sum(1 for k in keys if DER.match(k)), len(base_keys),
               len(pairs), len(base_covers), all_pairs))
    if fails:
        return 1, 'FAIL · ' + stat + ' · ' + ' · '.join(fails)
    return 0, 'PASS · ' + stat


def canary():
    tmp = tempfile.mkdtemp()
    ok = True
    try:
        for rel in ('app/src/main/assets/oi_books.json', 'tools/CATALOGUE_KEYS_BASELINE.tsv',
                    'tools/CATALOGUE_COVER_BASELINE.tsv'):
            dst = os.path.join(tmp, rel)
            os.makedirs(os.path.dirname(dst), exist_ok=True)
            shutil.copy(os.path.join(HERE, rel), dst)
        c0, m0 = check(tmp)
        print('  خط الأساس كما هو      -> %d %s' % (c0, m0[:90]))
        ok &= (c0 == 0)
        cat = os.path.join(tmp, 'app', 'src', 'main', 'assets', 'oi_books.json')
        d = json.load(open(cat, encoding='utf-8'))
        d['books'].append(dict(d['books'][0], key='data:كتاب مخترع', name='كتاب مخترع', hidden=False))
        json.dump(d, open(cat, 'w', encoding='utf-8'), ensure_ascii=False)
        c1, m1 = check(tmp)
        print('  صف جديد بمفتاح مباشر  -> %d %s' % (c1, m1[:90]))
        ok &= (c1 == 1 and 'C1' in m1)
        d = json.load(open(cat, encoding='utf-8'))
        vis = [x for x in d['books'] if not x.get('hidden') and not x.get('alias')]
        d['books'].append(dict(vis[0], key='zznew1', name=vis[0]['name']))
        json.dump(d, open(cat, 'w', encoding='utf-8'), ensure_ascii=False)
        c2, m2 = check(tmp)
        print('  غلاف مكرر جديد        -> %d %s' % (c2, m2[:90]))
        ok &= (c2 == 1 and 'C3' in m2)
        os.remove(os.path.join(tmp, 'tools', 'CATALOGUE_KEYS_BASELINE.tsv'))
        c3, m3 = check(tmp)
        print('  مدخل ناقص             -> %d %s' % (c3, m3[:90]))
        ok &= (c3 == 2)
    finally:
        shutil.rmtree(tmp, ignore_errors=True)
    print('CANARY %s' % ('PASS 4/4' if ok else 'FAIL'))
    return 0 if ok else 1


if __name__ == '__main__':
    ap = argparse.ArgumentParser()
    ap.add_argument('--check', action='store_true')
    ap.add_argument('--canary', action='store_true')
    a = ap.parse_args()
    if a.canary:
        sys.exit(canary())
    c, m = check(HERE)
    print(m)
    sys.exit(c)
