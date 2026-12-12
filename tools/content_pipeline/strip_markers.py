#!/usr/bin/env python3
"""شيل ماركرات OpenITI من النص المشحون — `ms####` · `PageV##P###` · `######OpenITI#` · `### $BIO_MAN$` · `<\\n>`.

ليه: الماركرات دي أرقام صفحات من المصدر، وبتوصل للمستخدم جوه الجملة («…في ms0001 الشتاء…»).
النسخة القديمة (`tools/corpus_patch.py`) كانت بتقرا `/tmp/stage` و`/tmp/markers.csv` وتكتب في `/downloads`
— يعني **عمرها ما لمست الشجرة المشحونة**. دي النسخة اللي بتشتغل على `oi_lz` نفسها.

صفر حذف محتوى: بيتشال الماركر والمسافة اللي قبله بس، وباقي الجملة زي ما هو.
حتمي: ملفات مرتّبة، صفر عشوائية، بيتكتب بـ atomic_write.
"""
import json, lzma, os, re, sys
sys.path.insert(0, 'tools')
from atomic_write import write_bytes

D = 'app/src/main/assets/vol/data/oi_lz'
LOG = None
HEAD = re.compile(r'^(.*?DB\.oi(Idx)?\["[^"]+"\]=)', re.S)
TOK = r'(?:ms\d+|PageV\d+P\d+)'
PATTERNS = [
    ('ms_pagev', re.compile(r'\s*' + TOK + r'(?:\s+' + TOK + r')*')),
    ('openiti',  re.compile(r'\ufeff?######OpenITI#(?:\\n)?')),
    ('bio_man',  re.compile(r'#*\s*\$BIO_MAN\$\s*')),
    ('endnotes', re.compile(r'#*\s*ENDNOTES#*\s*')),
    ('nopage',   re.compile(r'\s*-{2,}\s*NO PAGE NO\s*-{2,}\s*')),
    ('empty_tag', re.compile(r' ?<\\n>')),
]

def _state_dir():
    d = os.path.join('.pipeline_state')
    os.makedirs(d, exist_ok=True)
    return d

def main():
    budget = int(sys.argv[1]) if len(sys.argv) > 1 else 600
    st_path = os.path.join(_state_dir(), 'strip_markers_state.json')
    log_path = os.path.join(_state_dir(), 'strip_markers_log.tsv')
    st = json.load(open(st_path)) if os.path.exists(st_path) else {'done': [], 'occ': 0, 'books': 0}
    books = [f for f in sorted(os.listdir(D)) if f.endswith('.lzma') and '_idx' not in f]
    todo = [b for b in books if b not in st['done']][:budget]
    occ = 0; touched_books = 0
    for f in todo:
        p = os.path.join(D, f)
        t = lzma.decompress(open(p, 'rb').read(), format=lzma.FORMAT_ALONE).decode('utf-8')
        m = HEAD.match(t)
        obj, end = json.JSONDecoder().raw_decode(t[m.end():])
        tail = t[m.end() + end:]
        touched = False
        with open(log_path, 'a', encoding='utf-8') as lf:
            for i, r in enumerate(obj):
                for fld in (0, 1):
                    s = r[fld] or ''
                    if not s:
                        continue
                    orig = s
                    for name, rx in PATTERNS:
                        s, n = rx.subn('', s)
                        if n:
                            occ += n
                            lf.write(f'{f}\t{i}\t{fld}\t{name}\t{n}\n')
                    if s != orig:
                        r[fld] = s; touched = True
        if touched:
            txt = m.group(1) + json.dumps(obj, ensure_ascii=False, separators=(', ', ': ')) + tail
            write_bytes(p, lzma.compress(txt.encode('utf-8'), format=lzma.FORMAT_ALONE))
            st['books'] += 1; touched_books += 1
        st['done'].append(f); st['occ'] += occ; occ = 0
        json.dump(st, open(st_path, 'w'))
    json.dump(st, open(st_path, 'w'))
    print(f'جرى {len(todo)} · ماركرات اتشالت {st["occ"]} · كتب اتلمست {st["books"]} · مكتمل {len(st["done"])}/{len(books)}')

if __name__ == '__main__':
    main()
