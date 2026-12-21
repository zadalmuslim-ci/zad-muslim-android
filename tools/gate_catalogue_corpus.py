#!/usr/bin/env python3
# © زاد المسلم · 2026
"""G_CATALOGUE — الكتالوج والكوربوس لازم يغطّوا بعض في الاتجاهين.

السبب (٢١ ديسمبر ٢٠٢٦، مقيس): الكتالوج كان فيه ١٤٩ كتاب والكوربوس فيه ٧٣٠ ملف —
يعني **٤٨٣ كتاب في الحزمة ومحدش بيوصلهم**، وفي نفس الوقت صفوف كتالوج بلا ملف
بتوعد المستخدم بكتاب مش موجود. الاتنين عيب، والاتنين بيتقاسوا هنا:

  ١) كل ملف كتاب في `vol/data/oi_lz` لازم يكون له صف كتالوج (بمفتاحه أو بمفتاح مجلده).
  ٢) كل صف كتالوج لازم يكون له ملف واحد على الأقل.

  python3 tools/gate_catalogue_corpus.py --tree .
  python3 tools/gate_catalogue_corpus.py --canary     # بيزرع الغلطة في الاتجاهين
"""
import argparse
import json
import os
import re
import shutil
import sys
import tempfile


def load(tree):
    oj = os.path.join(tree, 'app/src/main/assets/oi_books.json')
    d = json.load(open(oj, encoding='utf-8'))
    # صفوف المجلدات (`volume_of`) مش كتب — بتتحسب في بوابة المجلدات، مش هنا.
    books = [b for b in d.get('books', []) if not b.get('alias') and not b.get('hidden') and not b.get('volume_of')]
    d_oi = os.path.join(tree, 'app/src/main/assets/vol/data/oi_lz')
    files = sorted(f for f in os.listdir(d_oi)
                   if f.endswith('.lzma') and not f.endswith('_idx.lzma')) if os.path.isdir(d_oi) else []
    # ٢١ ديسمبر ٢٠٢٦: نص بعض الكتب مش في `oi_lz` (`.js` في `vol/data` أو تحت مجلدات) — البوابة
    # كانت بتعدّها «صف بلا ملف» وهي موجودة. بنفحص كل `vol/` مش `oi_lz` بس.
    vol = os.path.join(tree, 'app/src/main/assets/vol')
    everywhere = set()
    if os.path.isdir(vol):
        for dp, _dn, fn in os.walk(vol):
            for f in fn:
                everywhere.add(f)
    # 2026-12-21: بعض الصفوف بتشير لملف في جذر `assets/` مش تحت `vol/` (مثال: `ry12014` → `riyad.js`،
    # وقرار ١٠ ديسمبر إن كل صفوف رياض تقرا نفس الملف). البوابة كانت بتدوّر تحت `vol/` بس،
    # فكانت بتعدّه «صف بلا ملف» والملف موجود. بنضيف جذر `assets/`.
    assets = os.path.join(tree, 'app/src/main/assets')
    if os.path.isdir(assets):
        for f in os.listdir(assets):
            if os.path.isfile(os.path.join(assets, f)):
                everywhere.add(f)
    return books, files, everywhere


def key_of(f):
    return f[:-5] if f.endswith('.lzma') else f


BASELINE = None
STRICT = False


def check(tree, limit=12):
    books, files, everywhere = load(tree)
    if not books:
        return False, 'الكتالوج فاضي — مش قياس'
    if not files:
        return False, 'الكوربوس فاضي — مش قياس'
    cat_keys = {str(b.get('key')) for b in books}
    # ملف كتاب بلا صف: مفتاح الملف = مفتاح الكتاب، أو مفتاح الكتاب + رقم مجلد (مجلدات)
    declared = set()
    for b in books:
        for f in (b.get('files') or []):
            declared.add(os.path.basename(str(f)))
    orphan_files = []
    for f in files:
        k = key_of(f)
        if f in declared or k in cat_keys:
            continue
        kk = k[4:] if k.startswith('ed2_') else k
        m = re.match(r'^(.*?)(\d{2})$', kk)
        if m and (m.group(1) in cat_keys or kk in cat_keys):
            continue
        if kk in cat_keys:
            continue
        orphan_files.append(f)
    # صف بلا ملف
    file_stems = {key_of(f) for f in files}
    file_stems |= {key_of(f)[4:] for f in files if f.startswith('ed2_')}
    empty_rows = []
    for b in books:
        k = str(b.get('key'))
        listed = [os.path.basename(str(x)) for x in (b.get('files') or [])]
        if listed and any(x in everywhere for x in listed):
            continue
        if k in file_stems:
            continue
        # 2026-12-21: كتب `oi_lz` ملفها اسمه `<key><vol:02d>.lzma` (mufhim01 · kash01 …)، مش `<key>`.
        # الاتجاه التاني فوق (سطر ٦٩) كان بيعرف القاعدة دي؛ اتجاه «صف بلا ملف» ما كانش، فكان بيعدّ
        # كتب موجودة فعلاً «بلا ملف». نفس القاعدة، مرآة.
        if re.match(r'^' + re.escape(k) + r'\d{2}$', '') is not None:
            pass
        if any(re.fullmatch(re.escape(k) + r'\d{2}', stem) for stem in file_stems):
            continue
        empty_rows.append(k)
    bad = []
    # ٢١ ديسمبر ٢٠٢٦: الوضع الحالي فيه فجوتين معروفتين (كتب نصها في الحزمة مش في `vol/`، وملفات
    # بلا صف). البوابة بتقيس **الاتجاه** — الرقم ما يزيدش — زي بوابة الملفات غير المفهرسة.
    # `--strict` بيفرض الصفر الكامل، وهو الهدف النهائي.
    if BASELINE and not STRICT:
        base = json.load(open(BASELINE, encoding='utf-8'))
        grew = []
        if len(orphan_files) > base['orphan_files']:
            grew.append('ملفات بلا صف %d > %d' % (len(orphan_files), base['orphan_files']))
        if len(empty_rows) > base['empty_rows']:
            grew.append('صفوف بلا ملف %d > %d' % (len(empty_rows), base['empty_rows']))
        if grew:
            return False, 'الراتشيت طلع فوق: ' + ' · '.join(grew)
        return True, 'orphan_files=%d/%d · empty_rows=%d/%d (راتشيت، ما يزيدش)' % (
            len(orphan_files), base['orphan_files'], len(empty_rows), base['empty_rows'])
    if orphan_files:
        bad.append('%d ملف كتاب بلا صف كتالوج: %s' % (len(orphan_files), ', '.join(orphan_files[:limit])))
    if empty_rows:
        bad.append('%d صف كتالوج بلا ملف: %s' % (len(empty_rows), ', '.join(map(str, empty_rows[:limit]))))
    if bad:
        return False, ' · '.join(bad)
    return True, 'catalogue=%d · corpus_files=%d · الاتجاهين مقفولين' % (len(books), len(files))


def canary():
    tmp = tempfile.mkdtemp(prefix='cat_canary_')
    bad = 0
    try:
        def build(books, files):
            os.makedirs(os.path.join(tmp, 'app/src/main/assets/vol/data/oi_lz'), exist_ok=True)
            json.dump({'books': books},
                      open(os.path.join(tmp, 'app/src/main/assets/oi_books.json'), 'w', encoding='utf-8'))
            d = os.path.join(tmp, 'app/src/main/assets/vol/data/oi_lz')
            for f in os.listdir(d):
                os.unlink(os.path.join(d, f))
            for f in files:
                open(os.path.join(d, f), 'w').write('x')

        # ١) ملف في الكوربوس بلا صف
        build([{'key': 'a', 'files': ['a01.lzma']}], ['a01.lzma', 'ghost01.lzma'])
        ok, why = check(tmp)
        if ok:
            print('FAIL canary/orphan-file — البوابة قبلت ملف بلا صف'); bad += 1
        else:
            print('PASS canary/orphan-file — %s' % why[:80])

        # ٢) صف بلا ملف
        build([{'key': 'a', 'files': ['a01.lzma']}, {'key': 'b', 'files': []}], ['a01.lzma'])
        ok, why = check(tmp)
        if ok:
            print('FAIL canary/empty-row — البوابة قبلت صف بلا ملف'); bad += 1
        else:
            print('PASS canary/empty-row — %s' % why[:80])

        # ٣) الشكل السليم لازم يعدّي
        build([{'key': 'a', 'files': ['a01.lzma']}, {'key': 'b', 'files': ['b01.lzma']}],
              ['a01.lzma', 'b01.lzma'])
        ok, why = check(tmp)
        if not ok:
            print('FAIL canary/positive — البوابة رفضت الشكل السليم: %s' % why[:80]); bad += 1
        else:
            print('PASS canary/positive — الشكل السليم عدّى')

        print('CANARY %s — %d حالة فشلت' % ('FAIL' if bad else 'OK', bad))
        return 1 if bad else 0
    finally:
        shutil.rmtree(tmp, ignore_errors=True)


def main():
    ap = argparse.ArgumentParser()
    ap.add_argument('--tree', default='.')
    ap.add_argument('--canary', action='store_true')
    ap.add_argument('--baseline', default=None, help='ملف الراتشيت (orphan_files · empty_rows)')
    ap.add_argument('--strict', action='store_true', help='صفر فجوات، مش راتشيت')
    a = ap.parse_args()
    global BASELINE, STRICT
    BASELINE = a.baseline if (a.baseline and os.path.isfile(a.baseline)) else None
    STRICT = a.strict
    if a.canary:
        return canary()
    ok, why = check(a.tree)
    print(('catalogue-corpus: PASS — ' if ok else 'catalogue-corpus: FAIL — ') + why)
    return 0 if ok else 1


if __name__ == '__main__':
    sys.exit(main())
