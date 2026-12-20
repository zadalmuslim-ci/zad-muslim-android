#!/usr/bin/env python3
"""Export oi books as .txt.gz, choosing whichever pack actually carries the volumes (corpus first, then oi_new6, then zadlib)."""
import sys, os, json, gzip, hashlib, re
sys.path.insert(0, os.path.dirname(os.path.abspath(__file__)))
import book_export as BE
from gate_content import guard, ContentRejected
from zpk_index import Pack

PACKS = ['/downloads/zad_corpus.pack', '/downloads/oi_new6.pack', '/downloads/zadlib.pack']

def pick(key):
    for p in PACKS:
        if not os.path.exists(p):
            continue
        k = Pack(p)
        if BE.vol_names(k, key):
            return p, k
    return None, None

def export(key, outdir='/tmp/books'):
    path, pack = pick(key)
    if pack is None:
        return {'key': key, 'error': 'no volumes in any pack'}
    secs = BE.sections(pack, key)
    os.makedirs(outdir, exist_ok=True)
    lines = []
    chars = 0
    for t, x in secs:
        title = re.sub(r'\s+', ' ', t).strip()
        if title:
            lines.append(title)
        for ln in x.replace('\r', '').split('\n'):
            flat = re.sub(r'[ \t\u00a0]+', ' ', ln).strip()
            if flat:
                lines.append(flat)
                chars += len(flat)
    body = ('\n'.join(lines) + '\n').encode('utf-8')
    guard(body, key)   # بوابة المحتوى: ترفع قبل كتابة الملف
    p = os.path.join(outdir, key + '.txt.gz')
    with gzip.open(p, 'wb', compresslevel=9) as f:
        f.write(body)
    return {'key': key, 'pack': os.path.basename(path), 'vols': len(BE.vol_names(pack, key)), 'units': len(secs),
            'chars': chars, 'raw_bytes': len(body), 'gz': os.path.getsize(p), 'path': p,
            'sha': hashlib.sha256(body).hexdigest()}

if __name__ == '__main__':
    for k in sys.argv[1:]:
        print(json.dumps(export(k), ensure_ascii=False), flush=True)
