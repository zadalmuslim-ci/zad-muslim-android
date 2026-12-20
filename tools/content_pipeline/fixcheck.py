#!/usr/bin/env python3
"""شيل بادئة CHECK من العناوين (عنوان مراجعة اتساب في البيلد) — صفر حذف.

لو الباقي بعد «CHECK » فيه كلمتين عربيتين على الأقل → هو العنوان.
غير كده → العنوان = أول ٦ كلمات من المتن.
"""
import json, lzma, os, re, sys
sys.path.insert(0, 'tools')
from atomic_write import write_bytes
import os as _os
_STATEDIR = _os.path.join('.pipeline_state'); _os.makedirs(_STATEDIR, exist_ok=True)
def _S(n): return _os.path.join(_STATEDIR, n)
D = sys.argv[1]
HEAD = re.compile(r'^(.*?DB\.oi(Idx)?\["[^"]+"\]=)', re.S)
AR = re.compile(r'[\u0621-\u064A]+'); LOG = _S('fixcheck_log.tsv')
n = 0
for f in sorted(os.listdir(D)):
    if not f.endswith('.lzma') or '_idx' in f: continue
    p = os.path.join(D, f)
    t = lzma.decompress(open(p, 'rb').read(), format=lzma.FORMAT_ALONE).decode('utf-8')
    m = HEAD.match(t); obj, end = json.JSONDecoder().raw_decode(t[m.end():]); tail = t[m.end() + end:]
    ch = 0
    with open(LOG, 'a', encoding='utf-8') as lf:
        for i, r in enumerate(obj):
            ti = (r[0] or '').strip()
            if not ti.startswith('CHECK'):
                continue
            rest = re.sub(r'^CHECK\s*', '', ti).strip()
            if len(AR.findall(rest)) >= 2:
                new = rest
            else:
                new = ' '.join(AR.findall((r[1] or ''))[:6]) or rest or ti
            lf.write(f'{f}\t{i}\t{ti[:60]}\t{new[:60]}\n')
            r[0] = new; ch += 1
    if ch:
        txt = m.group(1) + json.dumps(obj, ensure_ascii=False, separators=(', ', ': ')) + tail
        write_bytes(p, lzma.compress(txt.encode('utf-8'), format=lzma.FORMAT_ALONE))
        n += ch
print('عناوين اتصلحت:', n)
