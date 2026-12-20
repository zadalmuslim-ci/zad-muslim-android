#!/usr/bin/env python3
"""Streaming containment sweep: every direct book against every visible oi book, one oi book at a time (bounded memory)."""
import sys, os, json, re, lzma, time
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
        if len(w) >= 2:
            out.add(w.replace('أ', 'ا').replace('إ', 'ا').replace('آ', 'ا').replace('ٱ', 'ا').replace('ى', 'ي').replace('ة', 'ه'))
    return out

def oi_files(key):
    pat = re.compile(r'^data/oi_lz/' + re.escape(key) + r'(\d+)\.lzma$')
    single = 'data/oi_lz/' + key + '.lzma'
    vols = sorted((int(m.group(1)), e) for e in IDX for m in [pat.match(e)] if m)
    return [e for _, e in vols] or ([single] if single in IDX else [])

def oi_text(key):
    parts = []
    for e in oi_files(key):
        try:
            txt = lzma.decompress(IDX[e].read(e), format=lzma.FORMAT_ALONE).decode('utf-8', 'replace')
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

oi = [b for b in json.load(open('/tmp/kt/zad2/app/src/main/assets/oi_books.json'))['books'] if not b.get('alias')]
dr = json.load(open('/tmp/direct_books3.json'))['books']
dr += [dict(key='fat', name='مجموع فتاوى ابن تيمية', files=['data/fat_v%02d.js' % i for i in range(1, 36)]),
       dict(key='data/riyad', name='رياض الصالحين', files=['data/riyad.js'])]

STATE = '/tmp/sweep_state.json'
st = json.load(open(STATE)) if os.path.exists(STATE) else {'next': 0, 'best': {}, 'alias': []}
dw = {}
for b in dr:
    w = words(direct_text(b['files']))
    if w:
        dw[b['key']] = w
st.setdefault('dsize', {})['sizes'] = {k: len(v) for k, v in dw.items()}
t0 = time.time()
i = st['next']
while i < len(oi) and time.time() - t0 < 70:
    b = oi[i]
    w = words(oi_text(b['key']))
    if w:
        for dk, d in dw.items():
            inter = len(d & w)
            j = inter / max(1, len(d | w))
            cur = st['best'].get(dk)
            if cur is None or j > cur['jac']:
                st['best'][dk] = dict(oi=b['key'], jac=round(j, 3), d_minus_o=len(d) - inter, o_minus_d=len(w) - inter)
            if len(w) - inter == 0:
                rec = dict(direct=dk, oi=b['key'], jac=round(j, 3), d_minus_o=len(d) - inter, ow=len(w))
                if rec not in st['alias']:
                    st['alias'].append(rec)
    i += 1
st['next'] = i
json.dump(st, open(STATE, 'w'), ensure_ascii=False)
print('done oi', i, 'of', len(oi), '| elapsed', int(time.time() - t0), 's')
print('alias candidates so far:')
for r in st['alias']:
    print('  ', r)
