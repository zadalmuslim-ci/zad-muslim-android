#!/usr/bin/env python3
# -*- coding: utf-8 -*-
"""مولّد كتالوج oi_books.json — مكتفي بذاته، من غير أي ملف خارجي.

    python3 gen_catalogue.py [BASE] [INPUTS] [OUT]

BASE    : الملف المشحون app/src/main/assets/oi_books.json (الافتراضي: مسار الشجرة)
INPUTS  : مجلد الجداول (الافتراضي: catalogue_inputs جوّه مجلد السكربت)
OUT     : المخرج (الافتراضي: /tmp/oi_books.new.json)

الترتيب: LIC_FIX → NAME_FIX → ALIAS_ADD → BASE_ADD → بوابة المصدر → كتابة.
المخرج بيتكتب بنفس تسلسل الملف المشحون بالحرف: json.dumps(..., ensure_ascii=False, separators=(',', ':')).
--noop: بيعدي كل الجداول ويكتب نسخة، ومقارنتها بالمدخل بايت ببايت بتثبت أمانة التسلسل.
"""
import json, csv, os, sys, hashlib

HERE = os.path.dirname(os.path.abspath(__file__))
DEF_BASE = os.path.join(HERE, 'run', 'base.json')
DEF_INPUTS = os.path.join(HERE, 'catalogue_inputs')
DEF_OUT = '/tmp/oi_books.new.json'
SOURCE_TOKENS = ('المصدر', 'الملف:', 'OpenITI', 'ويكي مصدر', 'wikisource', 'quranpedia', 'QuranEnc',
                 'quranenc', 'open-hadith-data', 'بن باز', 'binbaz', 'المكتبة الشاملة', 'Shamela',
                 'ملك عام', 'الملك العام', 'وقف')

def sha(p):
    h = hashlib.sha256()
    with open(p, 'rb') as f:
        for c in iter(lambda: f.read(1 << 20), b''): h.update(c)
    return h.hexdigest()

def tsv(path):
    with open(path, encoding='utf-8') as f:
        return list(csv.DictReader(f, delimiter='\t'))

def dump(root, out):
    txt = json.dumps(root, ensure_ascii=False, separators=(',', ':'))
    with open(out, 'w', encoding='utf-8') as f:
        f.write(txt)
    return len(txt.encode('utf-8'))

def gate(rows):
    bad = []
    for b in rows:
        L = (b.get('lic') or '')
        if not L.strip() or not any(t in L for t in SOURCE_TOKENS):
            bad.append(b['key'])
        if not (b.get('name') or '').strip():
            bad.append(b['key'] + ' (بلا اسم)')
    if bad:
        raise SystemExit('بوابة المصدر: صفوف بلا مصدر مكتوب أو بلا اسم: ' + ', '.join(bad))

def main():
    base = sys.argv[1] if len(sys.argv) > 1 else DEF_BASE
    inputs = sys.argv[2] if len(sys.argv) > 2 else DEF_INPUTS
    out = sys.argv[3] if len(sys.argv) > 3 else DEF_OUT
    noop = '--noop' in sys.argv
    root = json.load(open(base, encoding='utf-8'))
    books = root['books']
    by = {b['key']: b for b in books}
    rep = {'base': base, 'base_sha256': sha(base), 'base_bytes': os.path.getsize(base), 'applied': {}}

    if not noop:
        # 1) LIC_FIX
        n = 0
        for r in tsv(os.path.join(inputs, 'LIC_FIX.tsv')):
            b = by.get(r['key'])
            if b is None:
                raise SystemExit('LIC_FIX: مفتاح مش موجود في القاعدة: ' + r['key'])
            if (b.get('lic') or '') != r['lic']:
                b['lic'] = r['lic']; n += 1
        rep['applied']['lic_fix'] = n

        # 2) NAME_FIX
        n = 0
        for r in tsv(os.path.join(inputs, 'NAME_FIX.tsv')):
            b = by.get(r['key'])
            if b is None:
                raise SystemExit('NAME_FIX: مفتاح مش موجود في القاعدة: ' + r['key'])
            b['name'] = r['name']; b['note'] = r['note']; n += 1
        rep['applied']['name_fix'] = n

        # 3) ALIAS_ADD (النص كله يفضل، مدخل واحد يظهر)
        n = 0
        for r in tsv(os.path.join(inputs, 'ALIAS_ADD.tsv')):
            b = by.get(r['duplicate_key'])
            if b is None:
                raise SystemExit('ALIAS_ADD: مفتاح مكرر مش موجود: ' + r['duplicate_key'])
            keep = by.get(r['keeper_key'])
            if keep is None or keep.get('alias'):
                raise SystemExit('ALIAS_ADD: المدخل المعتمد مش موجود أو هو نفسه alias: ' + r['keeper_key'])
            if r['duplicate_key'] == r['keeper_key']:
                raise SystemExit('ALIAS_ADD: alias لنفسه: ' + r['keeper_key'])
            if b.get('alias') != r['keeper_key']:
                b['alias'] = r['keeper_key']; n += 1
        rep['applied']['alias_add'] = n

        # 4) BASE_ADD
        n = 0
        for line in open(os.path.join(inputs, 'BASE_ADD.jsonl'), encoding='utf-8'):
            line = line.strip()
            if not line: continue
            r = json.loads(line)
            if r['key'] in by:
                continue
            books.append(r); by[r['key']] = r; n += 1
        rep['applied']['base_add'] = n

    # 5) بوابة المصدر قبل الكتابة
    gate(books)

    # 6) الكتابة + القياس
    size = dump(root, out)
    keys = len(books)
    aliases = sum(1 for b in books if b.get('alias'))
    visible = keys - aliases
    stale = sum(1 for b in books if 'دون بيان رخصة' in (b.get('lic') or ''))
    names = [b['name'] for b in books if not b.get('alias')]
    dup = sorted({n for n in names if names.count(n) > 1})
    rep.update(dict(out=out, out_sha256=sha(out), out_bytes=size, keys=keys, aliases=aliases,
                    visible=visible, stale_sentence=stale, dup_visible_names=dup,
                    unique_keys=len({b['key'] for b in books}) == keys))
    print(json.dumps(rep, ensure_ascii=False, indent=1))
    return rep

if __name__ == '__main__':
    main()
