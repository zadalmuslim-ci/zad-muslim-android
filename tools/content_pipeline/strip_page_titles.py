#!/usr/bin/env python3
"""شيل أرقام الصفحات من موضع العنوان: عنوانه بالضبط `[ص: N]` → العنوان يتفضّى، والرقم يتسجّل.

ليه: رقم الصفحة مش عنوان المؤلف — هو علامة موضع من المصدر. المتن ما بيتغيّرش حرف واحد،
والرقم ما بيضيعش: بيتسجّل في `.pipeline_state/page_titles_removed.tsv`.
بعدها `filltitles.py` بيولّد عنوان من المتن ويسجّله في `DERIVED_TITLES.tsv`.

صفر حذف: مفيش قسم بيتشال، ومفيش حرف من المتن بيتلمس.
بيتجاهل عمدًا `[ص: 42]` جوه عنوان أطول (زي «باب قوله {هب لي ملكا} [ص: 35]» — ده إحالة سورة ص، مش رقم صفحة).
"""
import json, lzma, os, re, sys
sys.path.insert(0, 'tools')
from atomic_write import write_bytes

D = sys.argv[1]
DRY = '--dry' in sys.argv
ONLY = None
for a in sys.argv[2:]:
    if a.startswith('--only='):
        ONLY = {b.strip() for b in a.split('=', 1)[1].split(',') if b.strip()}
LOG = os.path.join('.pipeline_state', 'page_titles_removed.tsv')
os.makedirs('.pipeline_state', exist_ok=True)
HEAD = re.compile(r'^(.*?DB\.oi(Idx)?\["[^"]+"\]=)', re.S)
PG = re.compile(r'^\[?\s*ص\s*:\s*(\d+)\s*\]?$')

books = [f for f in sorted(os.listdir(D)) if f.endswith('.lzma') and '_idx' not in f]
if ONLY:
    books = [f for f in books if any(f.startswith(o) for o in ONLY)]
total = 0; touched = 0; rows = []
for f in books:
    p = os.path.join(D, f)
    t = lzma.decompress(open(p, 'rb').read(), format=lzma.FORMAT_ALONE).decode('utf-8')
    m = HEAD.match(t)
    if not m:
        continue
    obj, end = json.JSONDecoder().raw_decode(t[m.end():]); tail = t[m.end() + end:]
    n = 0
    for i, r in enumerate(obj):
        ti = (r[0] or '').strip()
        mm = PG.match(ti)
        if not mm:
            continue
        rows.append((f, i, mm.group(1)))
        if not DRY:
            r[0] = ''
        n += 1
    if n:
        print(f'  {f}: {n}')
        touched += 1; total += n
        if not DRY:
            txt = m.group(1) + json.dumps(obj, ensure_ascii=False, separators=(', ', ': ')) + tail
            write_bytes(p, lzma.compress(txt.encode('utf-8'), format=lzma.FORMAT_ALONE))
print(f'{"DRY " if DRY else ""}عناوين صفحات اتشالت من موضع العنوان: {total} في {touched} كتاب')
if not DRY and rows:
    new = not os.path.exists(LOG)
    with open(LOG, 'a', encoding='utf-8') as lf:
        if new:
            lf.write('book\trow\tpage\n')
        for r in rows:
            lf.write('\t'.join(map(str, r)) + '\n')
    print(f'سجل: {LOG} ({len(rows)} سطر)')
