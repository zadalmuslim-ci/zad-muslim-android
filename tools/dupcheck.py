#!/usr/bin/env python3
"""For the agent's 21 'duplicate' keys: is each one a word-subset of some other catalogue book (or a direct book)?"""
import sys, os, json, re, lzma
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
AR = re.compile(r'[\u0621-\u063A\u0641-\u064A\u0671-\u06D3]+'); DIA = re.compile('[\u064B-\u0652\u0670\u0640]')
def words(t):
    o=set()
    for w in AR.findall(DIA.sub('',t)):
        if len(w)>=2: o.add(w.replace('أ','ا').replace('إ','ا').replace('آ','ا').replace('ٱ','ا').replace('ى','ي').replace('ة','ه'))
    return o
def oi_text(key):
    pat=re.compile(r'^data/oi_lz/'+re.escape(key)+r'\d+\.lzma$'); single='data/oi_lz/'+key+'.lzma'
    fs=[e for e in IDX if pat.match(e)] or ([single] if single in IDX else [])
    out=[]
    for e in fs:
        try: t=lzma.decompress(IDX[e].read(e), format=lzma.FORMAT_ALONE).decode('utf-8','replace')
        except Exception: continue
        a=BE.unjs(t)
        if a is None: out.append(t); continue
        for r in a:
            if isinstance(r,list) and len(r)>1 and isinstance(r[1],str): out.append(r[1])
    return ' '.join(out)
TARGETS='z069 z077 z043 ibnqyzad ibnqywabil ibnqydawa ibnqyfawaid ibnqytibb ojt oki olc omj oir umdat fb166 nw137 bk110 ms109 tm140 oid umm'.split()
oi=[b['key'] for b in json.load(open('/tmp/kt/zad2/app/src/main/assets/oi_books.json'))['books'] if not b.get('alias')]
W={k:words(oi_text(k)) for k in TARGETS if oi_text(k)}
for t in TARGETS:
    w=W.get(t)
    if not w: print(f'{t:14s} EMPTY'); continue
    best=None
    for k in oi:
        if k==t or k not in W and False: pass
        if k==t: continue
        wk=W.get(k) or words(oi_text(k))
        if not wk: continue
        W[k]=wk
        inter=len(w&wk)
        if best is None or inter>best[1]: best=(k,inter,len(wk),len(w)-inter,len(wk)-inter)
    if best:
        k,inter,lw,a,b=best
        verdict='مكرر (T ⊆ X)' if a==0 else ('X ⊆ T' if b==0 else 'مختلف')
        print(f'{t:14s} best={k:14s} T={len(w):>6} X={lw:>6} T-X={a:>6} X-T={b:>6} {verdict}')
