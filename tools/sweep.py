#!/usr/bin/env python3
"""Every direct book against every visible OpenITI book: distinct-word containment, cached word sets."""
import sys, os, json, re, lzma, random
sys.path.insert(0, os.path.dirname(os.path.abspath(__file__)))
import book_export as BE
from zpk_index import Pack

PACKS = ['/downloads/zad_corpus.pack', '/downloads/oi_new6.pack', '/downloads/zadlib.pack',
         '/downloads/zadlib_apk_new.pack', '/downloads/gap252_new.pack', '/downloads/zadlib_vol2.pack']
IDX = {}
for p in PACKS:
    if os.path.exists(p):
        k = Pack(p)
        for e in k.entries:
            IDX.setdefault(e, k)

AR = re.compile(r'[\u0621-\u063A\u0641-\u064A\u0671-\u06D3]+')
DIA = re.compile('[\u064B-\u0652\u0670\u0640]')

def words(text):
    out = set()
    for w in AR.findall(DIA.sub('', text)):
        if len(w) < 2:
            continue
        out.add(w.replace('أ', 'ا').replace('إ', 'ا').replace('آ', 'ا').replace('ٱ', 'ا').replace('ى', 'ي').replace('ة', 'ه'))
    return out

def oi_files(key):
    pat = re.compile(r'^data/oi_lz/' + re.escape(key) + r'(\d+)\.lzma$')
    single = 'data/oi_lz/' + key + '.lzma'
    vols = []
    for e in IDX:
        m = pat.match(e)
        if m:
            vols.append((int(m.group(1)), e))
    vols.sort()
    if not vols and single in IDX:
        vols = [(0, single)]
    return [e for _, e in vols]

def oi_text(key):
    parts = []
    for e in oi_files(key):
        raw = IDX[e].read(e)
        try:
            txt = lzma.decompress(raw, format=lzma.FORMAT_ALONE).decode('utf-8', 'replace')
        except Exception:
            continue
        arr = BE.unjs(txt)
        if arr is None:
            parts.append(txt); continue
        for row in arr:
            if isinstance(row, list) and len(row) >= 2 and isinstance(row[1], str):
                parts.append(row[1])
            elif isinstance(row, dict):
                for kk in ('x', 't', 'text'):
                    if isinstance(row.get(kk), str):
                        parts.append(row[kk])
    return ' '.join(parts)

def direct_text(files):
    parts = []
    for f in files:
        k = IDX.get(f)
        if k is None:
            continue
        parts.append(re.sub(r'/\*.*?\*/', ' ', k.read(f).decode('utf-8', 'replace'), flags=re.S))
    return ' '.join(parts)

def load(name):
    p = '/tmp/ws_%s.json' % name
    if os.path.exists(p):
        return {k: set(v) for k, v in json.load(open(p)).items()}
    return None

def save(name, d):
    json.dump({k: sorted(v) for k, v in d.items()}, open('/tmp/ws_%s.json' % name, 'w'))

oi = [b for b in json.load(open('/tmp/kt/zad2/app/src/main/assets/oi_books.json'))['books'] if not b.get('alias')]
dr = json.load(open('/tmp/direct_books3.json'))['books']
dr += [dict(key='fat', name='مجموع فتاوى ابن تيمية', files=['data/fat_v%02d.js' % i for i in range(1, 36)]),
       dict(key='data/riyad', name='رياض الصالحين', files=['data/riyad.js'])]

ow = load('oi')
if ow is None or len(ow) != len(oi):
    ow = {}
    for b in oi:
        ow[b['key']] = words(oi_text(b['key']))
    save('oi', ow)
    print('# oi word sets built:', len(ow), file=sys.stderr)
dw = {}
for b in dr:
    dw[b['key']] = words(direct_text(b['files']))
save('direct', dw)

random.seed(7)
rows = []
for b in dr:
    d = dw[b['key']]
    if not d:
        print('EMPTY', b['key']); continue
    sample = random.sample(sorted(d), min(80, len(d)))
    cands = [k for k, w in ow.items() if w and sum(1 for s in sample if s in w) >= 60]
    best = None
    for k in cands:
        w = ow[k]
        inter = len(d & w)
        j = inter / max(1, len(d | w))
        r = dict(oi=k, jac=round(j, 3), d_minus_o=len(d) - inter, o_minus_d=len(w) - inter, ow=len(w))
        if best is None or r['jac'] > best['jac']:
            best = r
        if r['o_minus_d'] == 0:
            rows.append(dict(direct=b['key'], **r))
    print(f"{b['key'][:34]:36s} D={len(d):>7} cands={len(cands):>2} best={best}")
json.dump(rows, open('/tmp/sweep_alias.json', 'w'), ensure_ascii=False, indent=1)
print('ALIAS CANDIDATES (o_minus_d = 0):')
for r in rows:
    print('  ', r)
