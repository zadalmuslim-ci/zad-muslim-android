#!/usr/bin/env python3
# -*- coding: utf-8 -*-
"""تدقيق الأيتام في الاتجاهين:
  1) أصل مشحون مالوش قارئ كوتلن (ولا صف ظاهر بيمرّره للمكتبة).
  2) قارئ كوتلن بيشاور على أصل مش موجود.
"""
import json
import os
import re
import subprocess
import sys

A = 'app/src/main/assets'
KT = 'app/src/main/java'
CAT = os.path.join(A, 'oi_books.json')

# ---------- الأصول ----------
assets = []
for root, dirs, files in os.walk(A):
    for f in files:
        p = os.path.relpath(os.path.join(root, f), A)
        assets.append(p)
assets.sort()
size = {p: os.path.getsize(os.path.join(A, p)) for p in assets}

# ---------- الكوتلن ----------
kt = {}
for root, dirs, files in os.walk(KT):
    for f in files:
        if f.endswith('.kt'):
            p = os.path.join(root, f)
            kt[p] = open(p, encoding='utf-8', errors='replace').read()
ALL = '\n'.join(kt.values())
print('assets=%d kt_files=%d' % (len(assets), len(kt)))

# ---------- صفوف الكتالوج ----------
d = json.load(open(CAT, encoding='utf-8'))
books = d['books']


def hid(b):
    return b.get('hidden') is True or str(b.get('hidden')) == 'true'


visible = [b for b in books if not hid(b) and not b.get('alias')]
catalog_paths = set()
for b in visible:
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

# ---------- مراجع الكوتلن ----------
WORD = re.compile(r'[A-Za-z0-9_]')


def refs(stem):
    """كل ظهور للاسم في الكوتلن، بعدّاد. أسماء قصيرة جدًا مستبعدة (ضجيج)."""
    if len(stem) < 3:
        return 0
    n = 0
    for txt in kt.values():
        n += txt.count(stem)
    return n


def marker_of(path):
    """أثر الملف جوه الكوتلن: لمفات .js بنقرا أول 400 بايت ونجيب DB.<glob>= أو window.<x>="""
    p = os.path.join(A, path)
    if not path.endswith('.js') or not os.path.isfile(p):
        return []
    head = open(p, encoding='utf-8', errors='replace').read(400)
    out = []
    for m in re.finditer(r'(?:DB|window)\.([A-Za-z0-9_]+)\s*[=\[]', head):
        out.append(m.group(1))
    return out


orphans = []
for p in assets:
    base = os.path.basename(p)
    stem = os.path.splitext(base)[0]
    if p in catalog_paths:
        continue
    hits = refs(stem)
    if hits == 0 and p.endswith('.js'):
        for g in marker_of(p):
            hits += refs(g)
    if hits == 0:
        orphans.append((p, size[p]))

print('\n=== أصول بلا قارئ كوتلن ولا صف ظاهر: %d' % len(orphans))
tot = sum(s for _, s in orphans)
print('حجمها: %.1f MB' % (tot / 1048576.0))
for p, s in sorted(orphans, key=lambda x: -x[1])[:25]:
    print('  %-58s %8d B' % (p, s))

# ---------- الاتجاه التاني: مسارات في الكوتلن مش موجودة ----------
LIT = re.compile(r'"([^"\n]{3,90}\.(?:js|json|tsv|txt|pack|lzma|png|webp|ttf|otf|bin|manifest))"')
ASSETURL = re.compile(r'android_asset/([^"\'\s]+)')
base_index = {}
for p in assets:
    base_index.setdefault(os.path.basename(p), []).append(p)

missing = {}
for f, txt in kt.items():
    for m in LIT.finditer(txt):
        lit = m.group(1)
        if '$' in lit or lit.startswith('http'):
            continue
        norm = lit.lstrip('/')
        if norm in size:
            continue
        if os.path.basename(norm) in base_index:
            continue
        missing.setdefault(norm, set()).add(os.path.basename(f))
    for m in ASSETURL.finditer(txt):
        lit = m.group(1)
        if lit in size or os.path.basename(lit) in base_index:
            continue
        missing.setdefault(lit, set()).add(os.path.basename(f))

print('\n=== مسارات في الكوتلن مش موجودة في الأصول: %d' % len(missing))
for p in sorted(missing)[:25]:
    print('  %-58s ← %s' % (p, ', '.join(sorted(missing[p])[:3])))

json.dump({'orphans': orphans, 'missing': {k: sorted(v) for k, v in missing.items()}},
          open('/tmp/orphan_audit.json', 'w'), ensure_ascii=False, indent=1)
