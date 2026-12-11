#!/usr/bin/env python3
# -*- coding: utf-8 -*-
"""يصنّف مداخل الكتالوج اللي ملفاتها مش في جذر `assets/`، ويشيل الناقص فعلًا بس.

درس 2026-12-11 (تالت مرة نفس الصنف): البحث لازم يجرّب مسارين زي ما التطبيق بيعمل:
`assets/<f>` و`assets/vol/<f>`. كتب كتير (asbab · jazariyya · mutun · omda ·
tafsir_jalalayn · had_arbaeen) موجودة في `vol/data/` مش في `data/`، ولو دورنا في
مكان واحد بس هنقول «مش موجود» على كتاب موجود.

مفيش حذف غير للمفاتيح المسموحة (`ALLOW`) وبشرط إن كل ملفاتها ناقصة في المسارين.
أي مدخل تاني بيتطبع في التقرير ومش بيتلمس.

الاستخدام:
  python3 tools/drop_phantom_books.py            # تصنيف وعرض بس (افتراضي)
  python3 tools/drop_phantom_books.py --apply    # يحذف المسموح الناقص فقط
"""
import argparse
import json
import os
import sys

HERE = os.path.dirname(os.path.dirname(os.path.abspath(__file__)))
ASSETS = os.path.join(HERE, 'app', 'src', 'main', 'assets')
CAT = os.path.join(ASSETS, 'oi_books.json')

# جذور البحث: نفس ترتيب التطبيق — الجذر الأول، وبعده vol/
ROOTS = ('', 'vol')

# المفاتيح اللي مسموح حذفها لو ثبت إن ملفاتها ناقصة في المسارين.
ALLOW = {
    'data:صحيح البخاري': 'bk110',
    'data:صحيح مسلم': 'ms109',
    'data:سنن أبي داود': 'daud',
    'data:سنن النسائي': 'nasi',
    'data:سنن الدارمي': 'darm',
    'data:صحيح ابن حبان': 'olf',
    'data:صحيح ابن خزيمة': 'khuz',
    'data:موطأ مالك': 'mwt',
}
# كتب مش متاحة: بتتطبع بالاسم ومبتتحولش لكتاب تاني.
UNAVAILABLE_LABEL = {
    'data:الأدب المفرد': 'admuf',
    'data:سنن ابن ماجه': 'maja',
    'data:سنن الترمذي': 'tm140',
}


def find(rel):
    """يدوّر على ملف نسبي في جذور البحث. بيرجّع المسار أو None."""
    for r in ROOTS:
        p = os.path.join(ASSETS, r, rel)
        if os.path.exists(p):
            return os.path.relpath(p, ASSETS)
    return None


def alternative_ok(book, by_key):
    """البديل مثبت على القرص: المفتاح موجود في الكتالوج وملفاته موجودة فعلًا.

    قاعدة 2026-12-11 (من المالك): مدخل `data:had_*` مش كتاب غلط، هو مسار مش موجود
    ومحتواه في مكان تاني. فمينفعش يتشال غير لما البديل يبقى مثبت: مفتاح + مجلدات
    + كلمات + ملف على القرص. لو أي حاجة منهم ناقصة، المدخل بيفضل ويظهر «كتاب مش متاح».
    """
    alias = book.get('alias') or ''
    alt = by_key.get(alias)
    if not alias or alt is None:
        return False, 'مفيش مفتاح بديل في الكتالوج (%s)' % (alias or '—')
    files = alt.get('files') or []
    if not files:
        return False, 'المفتاح %s بلا قائمة ملفات' % alias
    missing = [f for f in files if not find(f)]
    if missing:
        return False, 'ملفات %s مش على القرص (%s)' % (alias, ','.join(missing)[:40])
    return True, 'البديل %s مثبت (%d ملف)' % (alias, len(files))


def classify(book):
    files = book.get('files') or []
    if not files:
        return 'no_files', []
    hits = [(f, find(f)) for f in files]
    if all(p for _, p in hits):
        return 'found', hits
    return 'missing', [f for f, p in hits if not p]


def main():
    ap = argparse.ArgumentParser()
    ap.add_argument('--apply', action='store_true')
    a = ap.parse_args()
    d = json.load(open(CAT, encoding='utf-8'))
    books = d['books']
    ph = [b for b in books if str(b.get('key', '')).startswith('data:')]
    found, missing, nofiles = [], [], []
    for b in ph:
        st, hits = classify(b)
        (found if st == 'found' else missing if st == 'missing' else nofiles).append((b, hits))
    print('الكتالوج: %d كتاب | مداخل data:*: %d' % (len(books), len(ph)))
    print('جذور البحث: %s' % ' · '.join('assets/' + (r + '/' if r else '') for r in ROOTS))
    print('\nموجود (%d) — مش بيتلمس:' % len(found))
    for b, hits in found:
        print('  ✓ %-40s %s' % (b['key'][:40], hits[0][1]))
    print('\nناقص فعلًا في المسارين (%d):' % len(missing))
    for b, hits in missing:
        k = b['key']
        tag = ''
        if k in ALLOW:
            tag = ' ← هيشال (alias=%s)' % ALLOW[k]
        elif k in UNAVAILABLE_LABEL:
            tag = ' ← كتاب مش متاح (%s)، بيفضل في التقرير' % UNAVAILABLE_LABEL[k]
        else:
            tag = ' ← برة النطاق، مش بيتلمس'
        print('  ✗ %-40s %s%s' % (k[:40], ','.join(hits)[:34], tag))
    print('\nبلا قائمة ملفات (%d) — تصنيف بس:' % len(nofiles))
    for b, _ in nofiles:
        print('  ? %-40s alias=%s' % (b['key'][:40], b.get('alias')))
    by_key = {b.get('key'): b for b in books}
    print('\nشرط الشيل — البديل مثبت على القرص:')
    drop = []
    for b, _ in missing:
        if b['key'] not in ALLOW:
            continue
        ok, why = alternative_ok(b, by_key)
        print('  %s %-34s %s' % ('✓' if ok else '✗', b['key'][:34], why))
        if ok:
            drop.append(b['key'])
    print('\nهيتشال: %d' % len(drop))
    if not a.apply:
        print('عرض بس. للحذف: --apply')
        return 0
    d['books'] = [b for b in books if b.get('key') not in set(drop)]
    json.dump(d, open(CAT, 'w', encoding='utf-8'), ensure_ascii=False, separators=(',', ':'))
    print('اتحذف %d. الكتالوج بقى %d كتاب' % (len(drop), len(d['books'])))
    return 0


if __name__ == '__main__':
    sys.exit(main())
