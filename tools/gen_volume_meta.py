#!/usr/bin/env python3
# -*- coding: utf-8 -*-
"""gen_volume_meta.py — `n` و`files` في الكتالوج يتولّدوا من **الملفات اللي على القرص**، مش من صفوف الأجزاء.

القاعدة (قرار main، ٢١ ديسمبر ٢٠٢٦):

  ١. `n` = عدد المجلدات اللي **ملفها موجود فعلًا** في `assets/vol/data/oi_lz/<key><NN>.lzma`.
     السبب: `oih` عنده ٦ صفوف أجزاء وملف واحد على القرص. `n=6` معناها التطبيق يوعد المستخدم بست
     مجلدات ويفتح واحد. `n` من صفوف الأجزاء بيوصف نية، ومن الملفات بيوصف واقع — والقارئ بيفتح ملف.
  ٢. صف المجلد اللي ملفه مش موجود **بيتشال**: صف بيوعد بمجلد مش موجود = نفس عيب الصفوف اللي
     اتعملت عشانها `volume_of`. المحتوى مش موجود أصلًا، فمفيش حاجة بتتشال — اللي بيتشال وعد.
  ٣. `files` بتاع الأب: **ما تتلمسش لو مش فاضي**. ولو فاضي، بتتحسب من الملفات الموجودة على القرص —
     مش من صفوف الأجزاء: ١٬٢٣٤ صف جزء، ٣٨ بس عندهم `files`؛ التوليد من الأجزاء كان هيفضّي ١٥٣ أب
     بيسجّلوا ملفاتهم عشان يصلّح ٧٥.
  ٤. الترتيب: شيل صفوف الأجزاء الفانتوم الأول، بعدها احسب `n` من اللي فضل — الحساب قبل الشيل
     بيعدّ اللي هيتشال.

الصفوف اللي بتتخطى بقصد (وبتتطبع في التقرير): `src=direct` (ملفاتها `.js` مش مجلدات)،
وأي أب عنده `parts` (كتب السير: مفاتيح أجزائها مش `<parent><NN>`).

    python3 tools/gen_volume_meta.py --tree . --check   # بوابة: كود خروج ١ لو فيه صف مش مطابق
    python3 tools/gen_volume_meta.py --tree . --write   # يكتب الكتالوج + الأرقام المثبّتة
"""
import argparse
import glob
import json
import os
import re
import sys

CATALOGUE = os.path.join('app', 'src', 'main', 'assets', 'oi_books.json')
VOL_DIR = os.path.join('app', 'src', 'main', 'assets', 'vol', 'data', 'oi_lz')
PINS = os.path.join('app', 'src', 'test', 'java', 'com', 'zadmuslim', 'app2', 'CataloguePins.kt')


def volume_files(root):
    """أسماء ملفات المجلدات الموجودة فعلًا: `<key><NN>.lzma`."""
    out = set()
    for p in glob.glob(os.path.join(root, VOL_DIR, '*.lzma')):
        out.add(os.path.basename(p))
    return out


def parent_key(part_key, suffix_len=2):
    """`oih03` → `oih` · `bk168101` → `bk1681` (اللاحقة رقم المجلد، من الآخر)."""
    return part_key[:-suffix_len] if len(part_key) > suffix_len else part_key


def plan(rows, have):
    """يرجّع (rows_after, drops, fixes, skipped) — حسبة واحدة يستخدمها الوضعان: check و write."""
    drops = []          # صفوف أجزاء ملفها مش موجود
    fixes = []          # (key, n_old, n_new, files_filled?)
    skipped = {'direct': 0, 'parts': 0, 'no_files': []}
    keep = []
    for r in rows:
        vo = r.get('volume_of')
        if vo:
            # صف مجلد: بيبقى بس لو ملفه موجود
            if (r['key'] + '.lzma') in have:
                keep.append(r)
            else:
                drops.append((r['key'], vo))
            continue
        keep.append(r)
    # بعد الشيل: احسب n و files لكل أب
    by_parent = {}
    for r in keep:
        if r.get('volume_of'):
            by_parent.setdefault(r['volume_of'], []).append(r['key'])
    for r in keep:
        if r.get('volume_of') or r.get('alias') or r.get('hidden'):
            continue
        if r.get('src') == 'direct':
            skipped['direct'] += 1
            continue
        if r.get('parts'):
            skipped['parts'] += 1
            continue
        key = r['key']
        real = sorted(f for f in have if re.fullmatch(re.escape(key) + r'[0-9]{2}\.lzma', f))
        if not real:
            skipped['no_files'].append(key)
            continue
        n_old = r.get('n')
        files = [str(x).strip() for x in (r.get('files') or []) if str(x).strip()]
        filled = False
        if not files:
            # الملف اللي صف جزء بيملكه ما يتكرّرش على الأب: k061 بترفض الملف في أكتر من صف،
            # والـ٣٨ صف اللي اتضاف لهم volume_of هما اللي شايلين أسماء ملفاتهم.
            owned = set()
            for k in by_parent.get(key, []):
                q = next((z for z in keep if z['key'] == k), None)
                if q:
                    owned |= set(str(x).strip() for x in (q.get('files') or []))
            fill = [f for f in real if f not in owned]
            if fill:
                r['files'] = fill
                filled = True
        if n_old != len(real):
            r['n'] = len(real)
        if n_old != len(real) or filled:
            fixes.append((key, n_old, len(real), filled))
    return keep, drops, fixes, skipped


def load(root):
    return json.loads(open(os.path.join(root, CATALOGUE), encoding='utf-8').read())


def dump(root, doc):
    text = json.dumps(doc, ensure_ascii=False, separators=(',', ':'))
    with open(os.path.join(root, CATALOGUE), 'w', encoding='utf-8') as f:
        f.write(text)


def report(doc, keep, drops, fixes, skipped, have, n_before=None):
    rows = doc['books']
    n_before = len(rows) if n_before is None else n_before
    vis = [r for r in keep if not r.get('volume_of') and not r.get('alias') and not r.get('hidden')]
    print('صفوف: %d → %d (اتشال %d صف مجلد فانتوم)' % (n_before, len(keep), len(drops)))
    print('كتب ظاهرة: %d · أب عنده ملفات: %d · صف اتصلّح (n و/أو files): %d'
          % (len(vis), len([r for r in vis if r.get('files')]), len(fixes)))
    print('اتخطى: direct=%d · كتب بـparts=%d · أب بلا ملفات=%d %s'
          % (skipped['direct'], skipped['parts'], len(skipped['no_files']), skipped['no_files'][:5]))
    # أب عنده n أصغر من عدد صفوف أجزائه = العيب اللي القاعدة دي موجودة عشانه
    by_parent = {}
    for r in keep:
        if r.get('volume_of'):
            by_parent.setdefault(r['volume_of'], []).append(r['key'])
    bad = [(r['key'], r.get('n'), len(by_parent.get(r['key'], [])))
           for r in vis if r.get('n', 0) < len(by_parent.get(r['key'], []))]
    print('n أصغر من عدد صفوف أجزائه: %d %s' % (len(bad), bad[:10]))
    return bad


def main(argv):
    ap = argparse.ArgumentParser()
    ap.add_argument('--tree', default='.')
    ap.add_argument('--write', action='store_true')
    ap.add_argument('--check', action='store_true')
    a = ap.parse_args(argv[1:])
    root = os.path.abspath(a.tree)
    have = volume_files(root)
    doc = load(root)
    rows = doc['books']
    keep, drops, fixes, skipped = plan(rows, have)
    doc['books'] = keep
    bad = report(doc, keep, drops, fixes, skipped, have, len(rows))
    if a.write:
        dump(root, doc)
        print('اتكتب %s' % CATALOGUE)
        return 0
    # --check: البوابة. أي صف فانتوم أو n/files مش مطابق = FAIL بالاسم
    problems = [d[0] for d in drops] + [f[0] for f in fixes] + [b[0] for b in bad]
    if problems:
        print('FAIL: %d صف مش مطابق — أول ٢٠: %s' % (len(problems), problems[:20]))
        return 1
    print('PASS: كل صف مجلد له ملف، وn = عدد ملفات المجلدات، وfiles مملوء لما تكون فاضية')
    return 0


if __name__ == '__main__':
    sys.exit(main(sys.argv))