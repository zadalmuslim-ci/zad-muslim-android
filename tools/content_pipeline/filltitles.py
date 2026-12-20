#!/usr/bin/env python3
"""عنوان من المتن: أي قسم عنوانه فاضي ومتنه موجود → عنوان = أول ٦ كلمات من المتن.

صفر حذف · صفر اختلاق: العنوان نص موجود حرفيًا في المتن. النص الأصلي ما بيتغيّرش.
"""
import json, lzma, os, re, sys
sys.path.insert(0, 'tools')
from atomic_write import write_bytes
import os as _os
_STATEDIR = _os.path.join('.pipeline_state'); _os.makedirs(_STATEDIR, exist_ok=True)
def _S(n): return _os.path.join(_STATEDIR, n)

D = sys.argv[1]; BUDGET = int(sys.argv[2]); WORDS = 6
HEAD = re.compile(r'^(.*?DB\.oi(Idx)?\["[^"]+"\]=)', re.S)
STATE = _S('filltitles_state.json'); LOG = _S('filltitles_log.tsv')
AR = re.compile(r'[\u0621-\u064A]+')
books = [f for f in sorted(os.listdir(D)) if f.endswith('.lzma') and '_idx' not in f]
st = json.load(open(STATE)) if os.path.exists(STATE) else {'done': [], 'filled': 0, 'books': 0}
todo = [b for b in books if b not in st['done']][:BUDGET]
n = 0
for f in todo:
    p = os.path.join(D, f)
    t = lzma.decompress(open(p, 'rb').read(), format=lzma.FORMAT_ALONE).decode('utf-8')
    m = HEAD.match(t); obj, end = json.JSONDecoder().raw_decode(t[m.end():]); tail = t[m.end() + end:]
    ch = 0
    with open(LOG, 'a', encoding='utf-8') as lf:
        for i, r in enumerate(obj):
            if (r[0] or '').strip():
                continue
            body = (r[1] or '').strip()
            if not body:
                continue
            ws = AR.findall(body)
            if not ws:
                continue
            title = ' '.join(ws[:WORDS])
            r[0] = title
            lf.write(f'{f}\t{i}\t{title}\n')
            n += 1; ch += 1
    if ch:
        txt = m.group(1) + json.dumps(obj, ensure_ascii=False, separators=(', ', ': ')) + tail
        write_bytes(p, lzma.compress(txt.encode('utf-8'), format=lzma.FORMAT_ALONE))
        st['books'] += 1
    st['done'].append(f); st['filled'] += n; n = 0
    json.dump(st, open(STATE, 'w'))
json.dump(st, open(STATE, 'w'))
print(f'جرى {len(todo)} · عناوين مولّدة {n} · إجمالي {st["filled"]} · كتب {st["books"]} · {len(st["done"])}/{len(books)}')
