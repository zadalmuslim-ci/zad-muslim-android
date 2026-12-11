#!/usr/bin/env python3
"""Integrity pass over the unconnected books: markers, empty sections, and how the text ends."""
import csv, json, lzma, re, sys
from collections import defaultdict
sys.path.insert(0, __file__.rsplit('/', 1)[0])
from zpk_index import Pack
from fiqh_books import grab, sections_of

p = Pack('/downloads/zad_corpus_2m_v2.pack')
files = [l.strip() for l in open('/downloads/unreferenced_oi_files.txt') if l.strip()]
per = defaultdict(list)
for f in files:
    b = f.split('/')[-1][:-5]
    if b.endswith('_idx'): continue
    m = re.match(r'^(.*?)(\d\d)$', b)
    per[m.group(1) if m else b].append(f)

MARK = {'EDITOR': 'EDITOR|', 'ms_marker': 'ms0', 'PageV': 'PageV', 'BIO': '$BIO',
        'lt_nl': '<\\n>', 'NULL': '\x00'}

out = []
for key in sorted(per):
    texts = []
    for path in sorted(per[key]):
        if not path.endswith('.lzma'): continue
        try: js = lzma.decompress(p.read(path), format=lzma.FORMAT_ALONE).decode('utf-8')
        except Exception: continue
        m = re.search(r'DB\.oi\[[^\]]*\]\s*=\s*(.*?);\s*$', js, re.S)
        if m:
            for s in json.loads(m.group(1)):
                if isinstance(s, list) and len(s) >= 2: texts.append(str(s[1] or ''))
            continue
        for pl in grab(js, 'fiqhBooks'):
            for t, x in sections_of(pl): texts.append(x)
    body = '\n'.join(texts)
    marks = {n: len(re.findall(re.escape(pat), body)) for n, pat in MARK.items()}
    empty = sum(1 for t in texts if not t.strip())
    out.append(dict(key=key, sections=len(texts), chars=len(body), empty_sections=empty,
                    **{('m_' + k): v for k, v in marks.items()},
                    ends=(texts[-1][-25:].replace('\n', ' ') if texts else '')))

with open('/downloads/unref_integrity.csv', 'w', newline='', encoding='utf-8') as f:
    w = csv.DictWriter(f, fieldnames=list(out[0].keys())); w.writeheader(); w.writerows(out)
bad = [r for r in out if any(r['m_' + k] for k in MARK) or r['empty_sections']]
print('keys', len(out), 'with_markers_or_empty', len(bad))
for r in bad:
    print(f"  {r['key']:22s} secs={r['sections']:>6d} empty={r['empty_sections']:>4d} "
          f"marks={ {k: r['m_'+k] for k in MARK if r['m_'+k]} }")
print('clean keys', len(out) - len(bad))
