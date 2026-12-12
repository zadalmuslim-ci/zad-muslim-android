#!/usr/bin/env python3
# -*- coding: utf-8 -*-
"""تدقيق الأيتام في الاتجاهين (نسخة ٣): مطابقة مسارات دقيقة + دليل لكل أصل يتيم."""
import json
import os
import re

A = 'app/src/main/assets'
KT = 'app/src/main/java'
CAT = os.path.join(A, 'oi_books.json')
EXT = ('.js', '.json', '.tsv', '.txt', '.pack', '.lzma', '.png', '.webp', '.ttf', '.otf', '.bin', '.manifest')

assets = sorted(os.path.relpath(os.path.join(r, f), A) for r, _, fs in os.walk(A) for f in fs)
size = {p: os.path.getsize(os.path.join(A, p)) for p in assets}

# جدول بصمات الأصول (Integrity.kt: ٨٥٧ مسار→بصمة) **مش قارئ**: بيثبت إن الملف مشحون، مش إن حد بيقراه.
# لو اتحسب قارئ، كل أصل يبقى «مقروء» والتدقيق كله يطلع صفر — وده بالظبط العيب اللي بندوّر عليه.
PIN_TABLES = {'Integrity.kt'}
kt = {}
for root, _, files in os.walk(KT):
    for f in files:
        if f.endswith('.kt') and f not in PIN_TABLES:
            kt[os.path.join(root, f)] = open(os.path.join(root, f), encoding='utf-8', errors='replace').read()

LIT = re.compile(r'"((?:[^"\\\n]|\\.){1,140})"')
lits = [(m.group(1), os.path.basename(f)) for f, txt in kt.items() for m in LIT.finditer(txt)]

fixed = {}
built = []
for s, f in lits:
    if s.startswith('http') or ('/' not in s and not s.endswith(EXT)):
        continue
    if '$' in s:
        pre = s.split('$')[0]
        suf = s.rsplit('$', 1)[1]
        suf = re.sub(r'^[A-Za-z0-9_]+', '', suf)      # اسم المتغير نفسه مش جزء من المسار
        if len(pre) >= 6:                              # بادئة قصيرة = نمط عام، مش دليل
            built.append((pre, suf, s, f))
        continue
    fixed.setdefault(s.lstrip('/'), set()).add(f)

d = json.load(open(CAT, encoding='utf-8'))


def hid(b):
    return b.get('hidden') is True or str(b.get('hidden')) == 'true'


catalog_paths = set()
for b in d['books']:
    if hid(b) or b.get('alias'):
        continue
    for f in (b.get('files') or []):
        catalog_paths.add(str(f))
    parts = b.get('parts') or []
    if parts:
        for p in parts:
            k = p.split('|')[0].strip()
            catalog_paths.add('vol/data/oi_lz/%s01.lzma' % k)
            catalog_paths.add('vol/data/oi_lz/%s_idx.lzma' % k)
    else:
        for i in range(1, max(int(b.get('n') or 0), 1) + 1):
            k = '%s%02d' % (b['key'], i)
            catalog_paths.add('vol/data/oi_lz/%s.lzma' % k)
            catalog_paths.add('vol/data/oi_lz/%s_idx.lzma' % k)

orphans, evidence = [], {}
for p in assets:
    base = os.path.basename(p)
    if p in catalog_paths:
        evidence[p] = ('catalog', 'صف ظاهر بيعلنه')
        continue
    if p.endswith('.pack'):
        evidence[p] = ('pack', 'باك مشحون — أصوله جواه')
        continue
    if p in fixed:
        evidence[p] = ('literal', sorted(fixed[p])[0] + ' (مسار كامل)')
        continue
    if base in fixed:
        evidence[p] = ('basename', sorted(fixed[base])[0] + ' (اسم الملف)')
        continue
    hit = None
    for pre, suf, raw, f in built:
        if p.startswith(pre) and p.endswith(suf):
            hit = (f, raw)
            break
    if hit:
        evidence[p] = ('built', '%s في %s' % (hit[1], hit[0]))
        continue
    orphans.append((p, size[p]))
    evidence[p] = ('orphan', 'صفر مسار مطابق')

print('assets=%d · kt=%d · literals=%d · catalog_paths=%d' % (len(assets), len(kt), len(lits), len(catalog_paths)))
print('=== أصول بلا قارئ: %d (%.1f MB)' % (len(orphans), sum(s for _, s in orphans) / 1048576.0))
for p, s in sorted(orphans, key=lambda x: -x[1]):
    print('  %-56s %9d B' % (p, s))

base_index = {}
for p in assets:
    base_index.setdefault(os.path.basename(p), []).append(p)
missing = {}
for s, f in lits:
    if s.startswith('http') or '$' in s or '%' in s or ' ' in s:
        continue
    if '/' not in s and not s.endswith(EXT):
        continue
    norm = s.lstrip('/')
    if norm in size or os.path.basename(norm) in base_index:
        continue
    if norm.startswith(('file:', 'content', 'keys.', 'bad', 'android.', 'application/', 'AES/', 'Africa/')):
        continue
    if re.fullmatch(r'[.a-z*]*', norm) or norm.endswith('/') or norm.startswith('*'):
        continue
    missing.setdefault(norm, set()).add(f)
print('\n=== مسارات حرفية في الكوتلن بلا أصل: %d' % len(missing))
for p in sorted(missing):
    print('  %-56s ← %s' % (p, ', '.join(sorted(missing[p])[:2])))

json.dump({'orphans': orphans, 'missing': {k: sorted(v) for k, v in missing.items()},
           'evidence': evidence}, open('/tmp/orphan3.json', 'w'), ensure_ascii=False, indent=1)
