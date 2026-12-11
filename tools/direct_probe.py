#!/usr/bin/env python3
"""Shape probe for the 54 direct books: which pack carries each file, how the file is written."""
import sys, os, json, re
sys.path.insert(0, os.path.dirname(os.path.abspath(__file__)))
from zpk_index import Pack

PACKS = ['/downloads/zadlib_apk_new.pack', '/downloads/gap252_new.pack', '/downloads/zadlib_vol2.pack', '/downloads/oi_new6.pack']
packs = [(p, Pack(p)) for p in PACKS if os.path.exists(p)]

def read(path):
    for p, k in packs:
        if path in k.entries:
            return p, k.read(path)
    return None, None

books = json.load(open('/tmp/direct_books3.json'))['books']
out = []
for b in books:
    f = b['files'][0]
    p, raw = read(f)
    txt = raw.decode('utf-8', 'replace') if raw else ''
    kind = 'none'
    if txt:
        if 'DB.fiqhBooks[' in txt: kind = 'fiqhBooks'
        elif re.search(r'\]\s*=\s*\[', txt): kind = 'array'
        elif re.search(r'=\s*\{', txt): kind = 'object'
        else: kind = 'other'
    idx = None
    if '/' in f:
        d = f.rsplit('/', 1)[0]
        for p2, k2 in packs:
            for e in k2.entries:
                if e.startswith(d + '/') and 'index' in e:
                    idx = e
                    break
            if idx: break
    out.append(dict(key=b['key'], name=b['name'], files=len(b['files']), first=f, pack=(os.path.basename(p) if p else None),
                    kind=kind, idx=idx, head=txt[:200].replace('\n', ' ')))
json.dump(out, open('/tmp/direct_probe.json', 'w'), ensure_ascii=False, indent=0)
for o in out:
    print(f"{o['key'][:34]:36s} {o['files']:>3} {str(o['pack'])[:16]:17s} {o['kind']:11s} {(o['idx'] or '-'):28s} {o['head'][:70]}")
