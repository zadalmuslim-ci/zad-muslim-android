#!/usr/bin/env python3
# -*- coding: utf-8 -*-
"""تدقيق الأيتام في الاتجاهين — النسخة النهائية.

قارئ الأصل = واحد من:
  A) نص كوتلن شكله مسار، ويساوي مسار الأصل (أو نفس المسار بلا `vol/` — لأن BookPack بيحلّ `data/x` لـ`vol/data/x`).
  B) نص كوتلن فيه `$` (مسار مبني) وبادئته ≥٦ حروف، والأصل يبدأ بيها وينتهي بآخره.
  C) صف ظاهر في الكتالوج بيعلن الأصل، أو مجلده المشتق من مفتاحه (`<key>NN.lzma` / `<key>_idx.lzma` / `<part>01.lzma`).
  D) ملف باك (`.pack`) — أصوله جواه.

**Integrity.kt مستبعد بقصد:** جدول البصمات فيه ٨٥٧ مسار→بصمة. لو اتحسب قارئ، كل أصل يطلع «مقروء»
والتدقيق يطلع صفر — وده بالظبط العيب اللي بندوّر عليه.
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

PIN_TABLES = {'Integrity.kt'}
kt = {}
for root, _, files in os.walk(KT):
    for f in files:
        if f.endswith('.kt') and f not in PIN_TABLES:
            kt[os.path.join(root, f)] = open(os.path.join(root, f), encoding='utf-8', errors='replace').read()

LIT = re.compile(r'"((?:[^"\\\n]|\\.){1,140})"')
lits = [(m.group(1), os.path.basename(f)) for f, txt in kt.items() for m in LIT.finditer(txt)]


def forms(p):
    out = {p}
    if p.startswith('vol/'):
        out.add(p[4:])
    else:
        out.add('vol/' + p)
    return out


fixed = {}
built = []
fmt = []
for s, f in lits:
    if s.startswith('http') or ('/' not in s and not s.endswith(EXT)):
        continue
    if '$' in s:
        pre = s.split('$')[0]
        suf = re.sub(r'^[A-Za-z0-9_]+', '', s.rsplit('$', 1)[1])
        if len(pre) >= 6:
            built.append((pre, suf, s, f))
        continue
    if '%' in s:
        rx = re.escape(s)
        rx = re.sub(r'%0?(\d*)d', lambda m: (r'\d{%s}' % m.group(1)) if m.group(1) else '[0-9]+', rx)
        rx = rx.replace('%s', '[^/]*')
        try:
            fmt.append((re.compile('.*' + rx + '$'), s, f))
        except re.error:
            pass
        continue
    fixed.setdefault(s.lstrip('/'), set()).add(f)

d = json.load(open(CAT, encoding='utf-8'))


def hid(b):
    return b.get('hidden') is True or str(b.get('hidden')) == 'true'


catalog = set()
for b in d['books']:
    if hid(b) or b.get('alias'):
        continue
    for f in (b.get('files') or []):
        catalog.add(str(f))
    parts = b.get('parts') or []
    if parts:
        for p in parts:
            k = p.split('|')[0].strip()
            catalog.add('vol/data/oi_lz/%s01.lzma' % k)
            catalog.add('vol/data/oi_lz/%s_idx.lzma' % k)
    else:
        catalog.add('vol/data/oi_lz/%s_idx.lzma' % b['key'])
        for i in range(1, max(int(b.get('n') or 0), 1) + 1):
            catalog.add('vol/data/oi_lz/%s%02d.lzma' % (b['key'], i))

orphans, why = [], {}
for p in assets:
    base = os.path.basename(p)
    if p in catalog:
        why[p] = 'catalog'
        continue
    if p.endswith('.pack'):
        why[p] = 'pack'
        continue
    if forms(p) & set(fixed):
        why[p] = 'literal'
        continue
    if base in fixed:
        why[p] = 'basename'
        continue
    hit = None
    for pre, suf, raw, f in built:
        if any(x.startswith(pre) and x.endswith(suf) for x in forms(p)):
            hit = f
            break
    if hit is None:
        for rx, raw, f in fmt:
            if rx.match(p):
                hit = f
                break
    if hit:
        why[p] = 'built'
        continue
    # أجزاء الكتب: Hadith.load بيبني الاسم `base + "__p02" + ".js"` — الجزء مقروء لو أصله مقروء.
    m = re.match(r'^(.*)__p\d+\.js$', p)
    if m and m.group(1) + '.js' in assets:
        why[p] = 'hadith-part'
        continue
    why[p] = 'orphan'
    orphans.append((p, size[p]))

tot = sum(s for _, s in orphans)
print('assets=%d · kt=%d · literals=%d · catalog=%d' % (len(assets), len(kt), len(lits), len(catalog)))
print('=== أصول بلا قارئ: %d من %d · %.1f MB' % (len(orphans), len(assets), tot / 1048576.0))
bydir = {}
for p, s in orphans:
    k = p.rsplit('/', 1)[0] if '/' in p else '(root)'
    bydir.setdefault(k, [0, 0])
    bydir[k][0] += 1
    bydir[k][1] += s
for k, (n, s) in sorted(bydir.items(), key=lambda x: -x[1][1]):
    print('  %-26s %3d ملف  %7.1f MB' % (k, n, s / 1048576.0))
print('  --- أول ١٠ بالحجم:')
for p, s in sorted(orphans, key=lambda x: -x[1])[:10]:
    print('    %-52s %9d B' % (p, s))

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
    if norm.startswith(('file:', 'content', 'keys.', 'bad', 'android.', 'application/', 'AES/', 'Africa/', 'image/', 'text/', 'proc/')):
        continue
    if re.fullmatch(r'[.a-z*<>/-]*', norm):
        continue
    missing.setdefault(norm, set()).add(f)
print('\n=== مسارات في الكوتلن بلا أصل: %d' % len(missing))
for p in sorted(missing):
    print('  %-54s ← %s' % (p, ', '.join(sorted(missing[p])[:2])))

json.dump({'orphans': orphans, 'missing': {k: sorted(v) for k, v in missing.items()}, 'why': why},
          open('/tmp/orphan_final.json', 'w'), ensure_ascii=False, indent=1)
