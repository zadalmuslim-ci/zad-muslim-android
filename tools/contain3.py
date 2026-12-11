#!/usr/bin/env python3
"""Containment with every pack consulted for oi volumes (incl. oi_new6 single-file books)."""
import sys, os, json, re, lzma
sys.path.insert(0, os.path.dirname(os.path.abspath(__file__)))
import book_export as BE
from zpk_index import Pack

PACKS = ['/downloads/zad_corpus.pack', '/downloads/oi_new6.pack', '/downloads/zadlib.pack',
         '/downloads/zadlib_apk_new.pack', '/downloads/gap252_new.pack', '/downloads/zadlib_vol2.pack']
P = []
for p in PACKS:
    if os.path.exists(p):
        P.append((os.path.basename(p), Pack(p)))
IDX = {}
for name, k in P:
    for e in k.entries:
        IDX.setdefault(e, (name, k))

AR = re.compile(r'[\u0621-\u063A\u0641-\u064A\u0671-\u06D3]+')
DIA = re.compile('[\u064B-\u0652\u0670\u0640]')

def words(text):
    text = DIA.sub('', text)
    out = set()
    for w in AR.findall(text):
        if len(w) < 2:
            continue
        out.add(w.replace('أ', 'ا').replace('إ', 'ا').replace('آ', 'ا').replace('ٱ', 'ا').replace('ى', 'ي').replace('ة', 'ه'))
    return out

def read_entry(path):
    v = IDX.get(path)
    if v is None:
        return None
    return v[1].read(path)

def oi_files(key):
    pat = re.compile(r'^data/oi_lz/' + re.escape(key) + r'(\d*)\.lzma$')
    vols = [(int(m.group(1)) if m.group(1) else 0, e) for e in IDX for m in [pat.match(e)] if m]
    return [e for _, e in sorted(vols)]

def oi_text(key):
    parts = []
    for e in oi_files(key):
        raw = read_entry(e)
        if raw is None:
            continue
        try:
            txt = lzma.decompress(raw, format=lzma.FORMAT_ALONE).decode('utf-8', 'replace')
        except Exception:
            continue
        arr = BE.unjs(txt)
        if arr is None:
            parts.append(txt)
            continue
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
        raw = read_entry(f)
        if raw is None:
            continue
        t = raw.decode('utf-8', 'replace')
        parts.append(re.sub(r'/\*.*?\*/', ' ', t, flags=re.S))
    return ' '.join(parts)

def run(pairs):
    db = {b['key']: b for b in json.load(open('/tmp/direct_books3.json'))['books']}
    db['fat'] = dict(key='fat', name='مجموع فتاوى ابن تيمية', files=['data/fat_v%02d.js' % i for i in range(1, 36)])
    db['data/riyad'] = dict(key='data/riyad', name='رياض الصالحين', files=['data/riyad.js'])
    rows = []
    for dk, ok in pairs:
        d = db[dk]
        dw, ow = words(direct_text(d['files'])), words(oi_text(ok))
        r = dict(direct=dk, oi=ok, files=len(oi_files(ok)), dw=len(dw), ow=len(ow),
                 d_minus_o=len(dw - ow), o_minus_d=len(ow - dw))
        rows.append(r)
        print(f"{dk[:28]:30s} {ok:8s} files={r['files']:>2} D={r['dw']:>7} O={r['ow']:>7} D-O={r['d_minus_o']:>6} O-D={r['o_minus_d']:>6}")
    json.dump(rows, open('/tmp/contain3.json', 'w'), ensure_ascii=False, indent=1)

PAIRS = [
    ('data:أسباب النزول', 'asbab'), ('data:صحيح ابن خزيمة', 'khuz'), ('data:الأدب المفرد', 'admuf'),
    ('data/riyad', 'oir'), ('data/riyad', 'ry12014'),
    ('data:بداية المجتهد ونهاية المقتصد', 'bidaya'), ('dp:تهذيب التهذيب لابن حجر', 'taht'),
    ('dp:الفقه الأكبر', 'x063'), ('dp:السيرة النبوية لابن هشام', 'ibnhs'),
]
if __name__ == '__main__':
    run(PAIRS)
