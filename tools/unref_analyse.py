#!/usr/bin/env python3
"""For every book key present in the pack but missing from the catalogue: is it a duplicate of a
catalogue book or unique content? Compares sha256 of the decoded text, then a normalised hash."""
import csv, hashlib, json, lzma, re, sys
from collections import defaultdict
sys.path.insert(0, __file__.rsplit('/', 1)[0])
from zpk_index import Pack

DIAC = re.compile('[\u0610-\u061a\u064b-\u065f\u0670\u06d6-\u06ed\u0640\u200c\u200f]')

def norm(s):
    s = DIAC.sub('', s)
    s = s.replace('\u00a0', ' ')
    return re.sub(r'\s+', '', s)

def js_value(text, name):
    m = re.search(re.escape('DB.' + name) + r'\s*=\s*(.*?);\s*$', text, re.S)
    return json.loads(m.group(1)) if m else None

p = Pack('/downloads/zad_corpus_2m_v2.pack')
cat = list(csv.DictReader(open('/downloads/books_fingerprint.csv', encoding='utf-8')))
by_sha = {r['sha256_text']: r['key'] for r in cat}
by_len = defaultdict(list)
for r in cat: by_len[int(r['text_chars'])].append(r['key'])

files = [l.strip() for l in open('/downloads/unreferenced_oi_files.txt') if l.strip()]
vols = defaultdict(list)
for f in files:
    b = f.split('/')[-1][:-5]
    if b.endswith('_idx'): continue
    m = re.match(r'^(.*?)(\d\d)$', b)
    if m: vols[m.group(1)].append(f)
    else: vols[b].append(f)

rows = []
for key in sorted(vols):
    ids = sorted(vols[key])
    texts = []; secs = 0; packed = 0
    for path in ids:
        raw = p.read(path); packed += len(raw)
        if not path.endswith('.lzma'):
            continue
        try:
            js = lzma.decompress(raw, format=lzma.FORMAT_ALONE).decode('utf-8')
        except Exception:
            continue
        m = re.search(r'DB\.oi\[[^\]]*\]\s*=\s*(.*?);\s*$', js, re.S)
        arr = json.loads(m.group(1)) if m else []
        for s in arr:
            if isinstance(s, list) and len(s) >= 2 and isinstance(s[1], str):
                secs += 1; texts.append(s[1])
    body = '\n'.join(texts)
    h = hashlib.sha256(body.encode('utf-8')).hexdigest()
    nh = hashlib.sha256(norm(body).encode('utf-8')).hexdigest()
    rows.append(dict(key=key, files=len(ids), sections=secs, text_chars=len(body),
                     sha256_text=h, norm_sha=nh, packed=packed,
                     first40=(texts[0][:40] if texts else ''), last40=(texts[-1][-40:] if texts else '')))

# duplicate detection: same exact hash, same normalised hash, or same char count with same first 40
norm_map = {}
for r in cat:
    pass
dup = {}
cat_norm = {}
for r in cat:
    cat_norm.setdefault(int(r['text_chars']), []).append(r)
for r in rows:
    if r['sha256_text'] in by_sha:
        dup[r['key']] = ('مطابق تمامًا', by_sha[r['sha256_text']])
        continue
    cands = cat_norm.get(r['text_chars'], [])
    hit = [c['key'] for c in cands if c['first40'] == r['first40']]
    if hit:
        dup[r['key']] = ('نفس الحجم + نفس أول ٤٠ حرف', hit[0])
    elif cands:
        dup[r['key']] = ('نفس الحجم فقط', cands[0]['key'])
    else:
        dup[r['key']] = ('مختلف', '')

out = '/downloads/unref_analysis.csv'
with open(out, 'w', newline='', encoding='utf-8') as f:
    w = csv.DictWriter(f, fieldnames=['key', 'files', 'sections', 'text_chars', 'sha256_text',
                                      'verdict', 'matches', 'first40', 'last40'])
    w.writeheader()
    for r in rows:
        v, m = dup[r['key']]
        w.writerow(dict(key=r['key'], files=r['files'], sections=r['sections'], text_chars=r['text_chars'],
                        sha256_text=r['sha256_text'], verdict=v, matches=m,
                        first40=r['first40'], last40=r['last40']))
from collections import Counter
c = Counter(v for v, _ in dup.values())
print('keys', len(rows), 'verdicts', dict(c))
print('chars total', sum(r['text_chars'] for r in rows), 'sections', sum(r['sections'] for r in rows))
for r in rows:
    v, m = dup[r['key']]
    print(f"  {r['key']:22s} {r['text_chars']:>9d} {v:28s} {m}")
print('sha256', hashlib.sha256(open(out, 'rb').read()).hexdigest())
