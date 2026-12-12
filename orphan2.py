#!/usr/bin/env python3
# -*- coding: utf-8 -*-
"""تدقيق الأيتام في الاتجاهين (نسخة ٢): المطابقة على **مسارات** جوه نصوص الكوتلن، مش على أي ظهور للاسم.

قارئ الأصل = واحد من:
  A) نص في الكوتلن شكله مسار، ونهايته/اسم ملفه = مسار الأصل أو اسم ملفه.
  B) نص فيه $ (مسار مبني) وبدايته ونهايته تطابق مسار الأصل.
  C) صف **ظاهر** في الكتالوج بيعلن الأصل (أو مجلده المشتق من مفتاحه) — المكتبة بتقراه بالمسار ده.
  D) أصل مشحون في باك (fatawa_plain/oi_new6) — الباك نفسه بيعلن أصوله.
"""
import json
import os
import re

A = 'app/src/main/assets'
KT = 'app/src/main/java'
CAT = os.path.join(A, 'oi_books.json')
EXT = ('.js', '.json', '.tsv', '.txt', '.pack', '.lzma', '.png', '.webp', '.ttf', '.otf', '.bin', '.manifest')

assets = sorted(os.path.relpath(os.path.join(r, f), A) for r, _, fs in os.walk(A) for f in fs)
size = {p: os.path.getsize(os.path.join(A, p)) for p in assets}

kt = {}
for root, _, files in os.walk(KT):
    for f in files:
        if f.endswith('.kt'):
            kt[os.path.join(root, f)] = open(os.path.join(root, f), encoding='utf-8', errors='replace').read()

LIT = re.compile(r'"((?:[^"\\\n]|\\.){1,140})"')
lits = []          # (literal, file)
for f, txt in kt.items():
    for m in LIT.finditer(txt):
        lits.append((m.group(1), os.path.basename(f)))


def pathish(s):
    return ('/' in s or s.endswith(EXT)) and not s.startswith('http')


# مسارات حرفية + مسارات مبنية بـ $
fixed = {}
built = []          # (regex, raw, file)
for s, f in lits:
    if not pathish(s):
        continue
    if '$' in s:
        parts = s.split('$')
        rx = re.escape(parts[0]) + r'.*'
        for p in parts[1:-1]:
            # الجزء اللي بعد المتغير: نشيل اسم المتغير ونبني عليه
            rx += re.escape(re.sub(r'^[A-Za-z0-9_]+', '', p))
        rx += re.escape(parts[-1]) if len(parts) > 1 else ''
        built.append((re.compile('^' + rx + '$'), s, f))
        continue
    fixed.setdefault(s.lstrip('/'), set()).add(f)

# صفوف الكتالوج الظاهرة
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

# أصول الباكات المشحونة: الباك بيعلن أصوله، فمش «أصل يتيم» بالمعنى ده
packed = {p for p in assets if p.endswith('.pack')}

orphans = []
for p in assets:
    if p in catalog_paths or p in packed:
        continue
    base = os.path.basename(p)
    hit = None
    if p in fixed:
        hit = ('literal', sorted(fixed[p])[0])
    elif base in fixed:
        hit = ('basename', sorted(fixed[base])[0])
    else:
        for rx, raw, f in built:
            if rx.match(p) or rx.match(base):
                hit = ('built:' + raw, f)
                break
    if hit is None:
        orphans.append((p, size[p], base))

print('assets=%d · kt=%d · literals=%d · catalog_paths=%d' % (len(assets), len(kt), len(lits), len(catalog_paths)))
print('=== أصول بلا قارئ: %d (%.1f MB)' % (len(orphans), sum(s for _, s, _ in orphans) / 1048576.0))
for p, s, _ in sorted(orphans, key=lambda x: -x[1])[:30]:
    print('  %-56s %9d B' % (p, s))

# الاتجاه التاني
base_index = {}
for p in assets:
    base_index.setdefault(os.path.basename(p), []).append(p)
missing = {}
for s, f in lits:
    if not pathish(s) or '$' in s or s.startswith('http') or '%' in s:
        continue
    norm = s.lstrip('/')
    if norm in size or os.path.basename(norm) in base_index:
        continue
    if norm.startswith(('file:', 'content ', 'keys.', 'bad ')) or ' ' in norm:
        continue
    missing.setdefault(norm, set()).add(f)
print('\n=== مسارات حرفية في الكوتلن بلا أصل: %d' % len(missing))
for p in sorted(missing)[:30]:
    print('  %-56s ← %s' % (p, ', '.join(sorted(missing[p])[:2])))

json.dump({'orphans': orphans, 'missing': {k: sorted(v) for k, v in missing.items()}},
          open('/tmp/orphan2.json', 'w'), ensure_ascii=False, indent=1)
