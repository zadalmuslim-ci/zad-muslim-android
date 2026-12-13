#!/usr/bin/env python3
# -*- coding: utf-8 -*-
"""G361 — بوابة «صف واحد لكل كتاب» في الكتالوج.

ليه موجودة
----------
مقيس ٢٠٢٦-١٢-١٣: أنا نفسي فتحت مفتاحًا جديدًا لكتاب الكتالوج عنده مفتاح أصلًا (الفقيه الأكبر /
تقريب التهذيب)، فبقى للكتاب صفّان ⇒ التطبيق بيعرض كتابين، واحد فاضي. القاعدة: المفتاح الموجود
هو المفتاح الوحيد؛ مفيش مفتاح جديد لكتاب موجود.

البوابة بتحمرّ لو:
  A) صفّان بنفس الاسم بعد التطبيع (تشكيل/همزات/مسافات/أرقام صفحات).
  B) صفّان بنفس ملف المصدر (`الملف: <id>` جوه نص الرخصة).
  C) مفتاح مكرر حرفيًا.
صفر كتب = MISSING (فشل)، مش نجاح.

الاستخدام: gate_dup_rows.py [--tree DIR] [--canary]
"""
import argparse
import json
import os
import re
import sys
import tempfile
import unicodedata

HAR = re.compile('[\u064B-\u0652\u0670\u0653-\u0655\u06D6-\u06ED]')
# 2026-12-13: the catalog carries two id fields. Older rows say `الملف: <id>`; newer rows say
# `معرّف OpenITI: <id>`. Reading only the first hid the `oumd`/`umdat` pair (same
# 0855BadrDinCayni.CumdatQari...Shamela0005756-ara1) and reported duplicates=0 on a real duplicate.
# `data` / `data:<name>` is not an OpenITI id: those rows are bundled assets, not a source file.
FILEID = [re.compile(r'الملف:\s*([A-Za-z0-9_.\-]+)'),
          re.compile(r'معرّف OpenITI:\s*([A-Za-z0-9_.\-]+)'),
          re.compile(r'المصدر:\s*([A-Za-z0-9_.\-]+)')]


def source_id(row):
    lic = row.get('lic') or ''
    for pat in FILEID:
        m = pat.search(lic)
        if m:
            sid = m.group(1)
            if len(sid) < 8 or '.' not in sid or sid.lower() in ('https', 'http', 'cc', 'data'):
                continue
            return sid
    return None


def norm_name(s):
    s = unicodedata.normalize('NFKC', s or '')
    s = HAR.sub('', s)
    s = re.sub('[إأآا]', 'ا', s)
    s = re.sub('ى', 'ي', s)
    s = re.sub('ة', 'ه', s)
    s = re.sub(r'[^\w]+', '', s)
    return s.lower()


def marked(r):
    """صف معلَّم كنسخة بديلة موثّقة (hidden/unavailable/pending) مش عيب مكرر."""
    return bool(r.get('hidden') or r.get('unavailable') or r.get('pending'))


def find_dups(books):
    problems = []
    documented = 0
    by_key, by_name, by_file = {}, {}, {}
    for r in books:
        k = r.get('key', '')
        if k in by_key:
            problems.append('مفتاح مكرر: %s' % k)
        by_key[k] = r
        n = norm_name(r.get('name', ''))
        if n:
            by_name.setdefault(n, []).append(k)
        sid = source_id(r)
        if sid:
            by_file.setdefault(sid, []).append(k)
    byk = {r.get('key'): r for r in books}
    for n, ks in by_name.items():
        if len(ks) > 1:
            if any(marked(byk.get(k, {})) for k in ks):
                documented += 1
            else:
                problems.append('اسم مكرر بلا تعليم (%s): %s' % (n[:24], ' '.join(ks)))
    # 2026-12-13 (rule from main): one source id = one book, no marking exception. Two rows on the
    # same OpenITI file are the same book twice: the app shows two rows and one of them is a copy.
    for sid, ks in sorted(by_file.items()):
        if len(ks) > 1:
            problems.append('نفس مصدر OpenITI لكتابين (%s): %s' % (sid[:52], ' '.join(ks)))
    return problems, documented


def guard(books):
    """صفر مدخلات = MISSING، مش نجاح."""
    return 'MISSING' if not books else None


def load(path):
    return json.load(open(path, encoding='utf-8'))['books']


def main():
    ap = argparse.ArgumentParser()
    ap.add_argument('tree_pos', nargs='?', default=None)
    ap.add_argument('--tree', default=os.environ.get('ZAD_TREE') or '.')
    ap.add_argument('--canary', action='store_true')
    a = ap.parse_args()
    if a.tree_pos:
        a.tree = a.tree_pos
    cat = os.path.join(a.tree, 'app/src/main/assets/oi_books.json')
    if a.canary:
        tmp = tempfile.mkdtemp(prefix='g229-')
        try:
            books = [{'key': 'a1', 'name': 'كتاب الأصول', 'lic': 'الملف: X1-ara1؛ نص'},
                     {'key': 'a2', 'name': 'كتاب ثانٍ', 'lic': 'الملف: X2-ara1؛ نص'}]
            p, _doc = find_dups(books)
            if p:
                print('G361 canary: نظيف ما عدّاش: %s' % p)
                return 1
            print('G361 canary step1: كتالوج نظيف (٢ كتاب) ⇒ 0 مشاكل PASS')
            books2 = books + [{'key': 'a3', 'name': 'كتاب الأُصول', 'lic': 'الملف: X1-ara1؛ نص'}]
            p, _doc = find_dups(books2)
            if not p:
                print('G361 canary: زرعت صفًا مكررًا والبوابة ما حمرّتش')
                return 1
            print('G361 canary step2: زرعت صفًا مكررًا (نفس الاسم ونفس الملف) ⇒ %d مشكلة FAIL: %s'
                  % (len(p), p[0]))
            books3 = [{'key': 'b1', 'name': 'كتاب أول', 'lic': 'معرّف OpenITI: X9-ara1. نص'},
                      {'key': 'b2', 'name': 'كتاب تاني', 'lic': 'معرّف OpenITI: X9-ara1. نص'}]
            p, _doc = find_dups(books3)
            if not any('نفس مصدر OpenITI' in x for x in p):
                print('G361 canary: كتابان بنفس source_id (بصيغة «معرّف OpenITI») ما حمرّتوش')
                return 1
            print('G361 canary step3: كتابان بنفس source_id ⇒ FAIL: %s'
                  % [x for x in p if 'نفس مصدر' in x][0])
            if guard([]) != 'MISSING':
                print('G361 canary step3: قايمة فاضية ما حمرّتش')
                return 1
            print('G361 canary step4: كتالوج فاضي ⇒ MISSING FAIL')
            return 0
        finally:
            import shutil
            shutil.rmtree(tmp, ignore_errors=True)
    books = load(cat)
    if guard(books):
        print('G361 FAIL: MISSING — 0 كتاب في الكتالوج')
        return 1
    problems, documented = find_dups(books)
    if problems:
        print('G361 FAIL: books=%d duplicates=%d' % (len(books), len(problems)))
        for p in problems[:12]:
            print('  ' + p)
        return 1
    print('G361 ok: books=%d duplicates=0 (documented alternates: %d)' % (len(books), documented))
    return 0


if __name__ == '__main__':
    sys.exit(main())
