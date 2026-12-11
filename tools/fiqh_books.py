#!/usr/bin/env python3
"""Parse the DB.fiqhBooks["<k>"]={secs:[{t,x,...}]} structure and settle the books that use it."""
import csv, hashlib, json, lzma, re, sys
from collections import defaultdict
sys.path.insert(0, __file__.rsplit('/', 1)[0])
from zpk_index import Pack


def grab(text, name):
    """All payloads assigned to DB.<name>[...] / DB.<name>= in order (brace matched)."""
    out = []
    for m in re.finditer(re.escape('DB.' + name), text):
        i = text.find('=', m.end())
        if i < 0:
            continue
        j = i + 1
        while j < len(text) and text[j] in ' \n\t':
            j += 1
        if j >= len(text) or text[j] not in '{[':
            continue
        depth = 0; k = j; instr = False; esc = False
        while k < len(text):
            c = text[k]
            if instr:
                if esc: esc = False
                elif c == '\\': esc = True
                elif c == '"': instr = False
            else:
                if c == '"': instr = True
                elif c in '{[': depth += 1
                elif c in '}]':
                    depth -= 1
                    if depth == 0:
                        k += 1
                        break
            k += 1
        raw = text[j:k]
        try:
            out.append(json.loads(raw))
        except Exception:
            q = re.sub(r'([{,]\s*)([A-Za-z_][A-Za-z0-9_]*)\s*:', r'\1"\2":', raw)
            try:
                out.append(json.loads(q))
            except Exception:
                pass
    return out


def sections_of(payload):
    """secs:[{t,x}] -> [(title, text)]"""
    secs = payload.get('secs') if isinstance(payload, dict) else payload
    out = []
    for s in secs or []:
        if isinstance(s, dict):
            out.append((str(s.get('t') or ''), str(s.get('x') or '')))
        elif isinstance(s, list) and len(s) >= 2:
            out.append((str(s[0] or ''), str(s[1] or '')))
    return out


p = Pack('/downloads/zad_corpus_2m_v2.pack')
cat = list(csv.DictReader(open('/downloads/books_fingerprint.csv', encoding='utf-8')))
by_len = defaultdict(list)
for r in cat:
    by_len[int(r['text_chars'])].append(r)

rows = list(csv.DictReader(open('/downloads/unref_analysis.csv', encoding='utf-8')))
targets = [r['key'] for r in rows if r['verdict'].startswith('غير مقيس')]
files = [l.strip() for l in open('/downloads/unreferenced_oi_files.txt') if l.strip()]
per_key = defaultdict(list)
for f in files:
    b = f.split('/')[-1][:-5]
    if b.endswith('_idx'): continue
    m = re.match(r'^(.*?)(\d\d)$', b)
    per_key[m.group(1) if m else b].append(f)

res = {}
for key in sorted(targets):
    texts = []; secs = 0; titles = []
    for path in sorted(per_key[key]):
        if not path.endswith('.lzma'): continue
        try:
            js = lzma.decompress(p.read(path), format=lzma.FORMAT_ALONE).decode('utf-8')
        except Exception:
            continue
        for pl in grab(js, 'fiqhBooks'):
            for t, x in sections_of(pl):
                secs += 1; texts.append(x); titles.append(t)
    body = '\n'.join(texts)
    h = hashlib.sha256(body.encode('utf-8')).hexdigest()
    cands = by_len.get(len(body), [])
    match = next((c['key'] for c in cands if c['first40'] == (texts[0][:40] if texts else '')), '')
    res[key] = dict(sections=secs, chars=len(body), sha=h, match=match,
                    first40=(texts[0][:40] if texts else ''), first_title=(titles[0][:60] if titles else ''),
                    last_title=(titles[-1][:60] if titles else ''), files=len(per_key[key]))

for r in rows:
    if r['key'] in res:
        d = res[r['key']]
        r['sections'] = str(d['sections']); r['text_chars'] = str(d['chars'])
        r['sha256_text'] = d['sha']; r['first40'] = d['first40']
        r['last40'] = d['last_title']
        r['verdict'] = 'مختلف' if d['sections'] else 'غير مقيس — لا أقسام'
        r['matches'] = d['match']
with open('/downloads/unref_analysis.csv', 'w', newline='', encoding='utf-8') as f:
    w = csv.DictWriter(f, fieldnames=list(rows[0].keys())); w.writeheader(); w.writerows(rows)

from collections import Counter
print('verdicts', dict(Counter(r['verdict'] for r in rows)))
for k, d in res.items():
    print(f"  {k:22s} secs={d['sections']:>6d} chars={d['chars']:>10d} match={d['match'] or '-':10s} first={d['first_title'][:40]}")
print('total chars', sum(d['chars'] for d in res.values()), 'sections', sum(d['sections'] for d in res.values()))
print('sha256 csv', hashlib.sha256(open('/downloads/unref_analysis.csv', 'rb').read()).hexdigest())
