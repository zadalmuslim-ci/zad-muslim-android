#!/usr/bin/env python3
# -*- coding: utf-8 -*-
"""G363 — كل ملف نصي في الشجرة بيفتح على مفتاح حقيقي في ملف المفاتيح والكتالوج.

ليه موجودة
----------
2026-12-13: `build_pack.py` كان بيطلّع اسم المفتاح في تقرير «المفاتيح الناقصة» بـ
`re.sub(r'\d+$','',base)`، فـ`arb4001.lzma` كانت تطلع `arb` و`x01801.lzma` تطلع `x` و`ms10901`
تطلع `ms`. الأسماء دي مش مفاتيح في الكتالوج، فالمالك كان بيدوّر على مفاتيح مستحيلة: «بحث عن سراب».
الرسالة الغلط ضيّعت وقت ومحدش يقدر يفرّق بينها وبين نقص حقيقي.

البوابة بتقيس النتيجة مش الرسالة: لكل ملف `.lzma` في `data/oi_lz`، المفتاح المشتق بقاعدة
`VOL_LZMA` (اسم الملف ناقص رقم المجلد بخانتين) لازم:
  A) يكون موجودًا في ملف المفاتيح (`--keys`، افتراضي `tools/PACK_KEYS.txt`)
  B) ولو الكتاب في الكتالوج، يكون المفتاح مفتاحًا كتالوجيًا فعلًا
ملف بلا مفتاح = FAIL (كتاب خارج الحزمة)، وصفر ملفات = MISSING (فشل) مش نجاح.

الاستخدام: gate_pack_key_names.py [TREE] [--keys PATH] [--canary]
"""
import argparse
import json
import os
import re
import shutil
import sys
import tempfile

sys.path.insert(0, os.path.dirname(os.path.abspath(__file__)))
VOL_LZMA = re.compile(r'^(?P<key>.+?)(?P<id>\d{2})\.lzma$')


def key_of(name):
    if name.endswith('_idx.lzma'):
        return name[:-len('_idx.lzma')]
    m = VOL_LZMA.match(name)
    return m.group('key') if m else name[:-len('.lzma')]


def read_keys(path):
    keys, group = set(), ''
    for line in open(path, encoding='utf-8'):
        s = line.strip()
        if not s or s.startswith('#'):
            continue
        if s.startswith('[') and s.endswith(']'):
            group = s[1:-1].strip()
            continue
        keys.add(s)
    return keys


def scan(tree, keys_path):
    oi = os.path.join(tree, 'app/src/main/assets/vol/data/oi_lz')
    cat_path = os.path.join(tree, 'app/src/main/assets/oi_books.json')
    if not os.path.isdir(oi):
        return None, None, None, None
    files = sorted(f for f in os.listdir(oi) if f.endswith('.lzma'))
    keys = read_keys(keys_path) if os.path.isfile(keys_path) else set()
    cat = set()
    if os.path.isfile(cat_path):
        cat = {r.get('key') for r in json.load(open(cat_path, encoding='utf-8')).get('books') or []
               if r.get('key')}
    missing, not_catalog = [], []
    for f in files:
        k = key_of(f)
        if k not in keys:
            missing.append((f, k))
        elif cat and k not in cat:
            not_catalog.append((f, k))
    return files, missing, not_catalog, keys


def main():
    ap = argparse.ArgumentParser()
    ap.add_argument('tree_pos', nargs='?', default=None)
    ap.add_argument('--tree', default=os.environ.get('ZAD_TREE') or '.')
    ap.add_argument('--keys', default='')
    ap.add_argument('--canary', action='store_true')
    a = ap.parse_args()
    if a.tree_pos:
        a.tree = a.tree_pos
    keys_path = a.keys or os.path.join(a.tree, 'tools/PACK_KEYS.txt')
    if a.canary:
        tmp = tempfile.mkdtemp(prefix='g363-')
        try:
            oi = os.path.join(tmp, 'app/src/main/assets/vol/data/oi_lz')
            os.makedirs(oi)
            open(os.path.join(oi, 'arb4001.lzma'), 'wb').write(b'x')
            open(os.path.join(oi, 'arb4002.lzma'), 'wb').write(b'x')
            json.dump({'books': [{'key': 'arb40', 'cat': 'sunna'}]},
                      open(os.path.join(tmp, 'app/src/main/assets/oi_books.json'), 'w'))
            # step1: keys file with the OLD buggy name (`arb`) => arb40 missing => FAIL
            bad = os.path.join(tmp, 'keys_bad.txt')
            open(bad, 'w').write('[sunna]\narb\n')
            files, missing, not_cat, _k = scan(tmp, bad)
            if not missing:
                print('G363 canary: قايمة بالمفتاح الغلط `arb` ما حمرّتش ⇒ البوابة مش بتقيس')
                return 1
            print('G363 canary step1: ملفات arb4001/arb4002 + قايمة فيها `arb` ⇒ المفتاح الحقيقي '
                  '`%s` ناقص ⇒ FAIL (%d ملف)' % (missing[0][1], len(files)))
            # step2: right key => PASS
            good = os.path.join(tmp, 'keys_good.txt')
            open(good, 'w').write('[sunna]\narb40\n')
            files, missing, not_cat, _k = scan(tmp, good)
            if missing or not_cat:
                print('G363 canary step2: المفتاح الصح ما عدّاش (missing=%s not_catalog=%s)'
                      % (missing, not_cat))
                return 1
            print('G363 canary step2: قايمة فيها `arb40` ⇒ files=%d missing=0 ⇒ PASS' % len(files))
            # step3: empty tree => MISSING
            empty = tempfile.mkdtemp(prefix='g363e-')
            try:
                files, _m, _n, _k = scan(empty, good)
                if files is not None:
                    print('G363 canary step3: شجرة فاضية ما حمرّتش')
                    return 1
                print('G363 canary step3: شجرة بلا data/oi_lz ⇒ MISSING FAIL')
            finally:
                shutil.rmtree(empty, ignore_errors=True)
            return 0
        finally:
            shutil.rmtree(tmp, ignore_errors=True)
    files, missing, not_catalog, keys = scan(a.tree, keys_path)
    if files is None or not files:
        print('G363 FAIL: MISSING — صفر ملف .lzma (أو مفيش data/oi_lz)')
        return 1
    if not keys:
        print('G363 FAIL: MISSING — ملف المفاتيح %s مش موجود/فاضي' % keys_path)
        return 1
    if missing:
        print('G363 FAIL: files=%d keys=%d بلا مفتاح=%d' % (len(files), len(keys), len(missing)))
        for f, k in missing[:10]:
            print('  %s ⇒ مفتاح `%s` مش في %s' % (f, k, os.path.basename(keys_path)))
        return 1
    if not_catalog:
        print('G363 FAIL: files=%d مفتاح مش كتالوجي=%d' % (len(files), len(not_catalog)))
        for f, k in not_catalog[:10]:
            print('  %s ⇒ `%s` مش مفتاح في الكتالوج' % (f, k))
        return 1
    print('G363 ok: files=%d keys=%d كل ملف بيفتح على مفتاح كتالوجي' % (len(files), len(keys)))
    return 0


if __name__ == '__main__':
    sys.exit(main())
