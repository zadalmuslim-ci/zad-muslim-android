#!/usr/bin/env python3
"""Deeper shape probe: for each direct book, the JS globals it defines and the structure of the payload."""
import sys, os, json, re
sys.path.insert(0, os.path.dirname(os.path.abspath(__file__)))
from zpk_index import Pack

PACKS = ['/downloads/zadlib_apk_new.pack', '/downloads/gap252_new.pack', '/downloads/zadlib_vol2.pack', '/downloads/oi_new6.pack']
packs = [(p, Pack(p)) for p in PACKS if os.path.exists(p)]
IDX = {}
for p, k in packs:
    for e in k.entries:
        IDX.setdefault(e, (p, k))

def read(path):
    v = IDX.get(path)
    return (v[0], v[1].read(path)) if v else (None, None)

def payload(txt):
    m = re.search(r'\]\s*=\s*(\[|\{)', txt)
    if m:
        i = m.start(1)
        try:
            return json.JSONDecoder().raw_decode(txt, i)[0]
        except Exception:
            j = txt.rfind(']' if txt[i] == '[' else '}')
            body = txt[i:j + 1]
            body = re.sub(r'([{,]\s*)([A-Za-z_$][\w$]*)\s*:', r'\1"\2":', body).replace("\\'", "'")
            try:
                return json.loads(body)
            except Exception:
                return 'PARSE_FAIL'
    m = re.search(r'fiqhBooks\[\s*"([^"]+)"\s*\]\s*=\s*(\{|\[)', txt)
    if m:
        i = m.start(2)
        try:
            return json.JSONDecoder().raw_decode(txt, i)[0]
        except Exception:
            return 'PARSE_FAIL'
    return None

books = json.load(open('/tmp/direct_books3.json'))['books']
rows = []
for b in books:
    shapes = []
    for f in b['files'][:3]:
        p, raw = read(f)
        txt = raw.decode('utf-8', 'replace') if raw else ''
        glob = re.findall(r'(?:window\.|DB\.)([A-Za-z_0-9]+)', txt[:400])
        pl = payload(txt)
        if isinstance(pl, list):
            e0 = pl[0] if pl else None
            shape = 'list[%d] first=%s' % (len(pl), (('list[%d]' % len(e0)) if isinstance(e0, list) else (('map'+str(sorted(e0)[:4])) if isinstance(e0, dict) else type(e0).__name__)))
        elif isinstance(pl, dict):
            shape = 'map' + str(sorted(pl)[:5])
        else:
            shape = str(pl)[:20]
        shapes.append(dict(file=f, glob=glob[:3], shape=shape))
    rows.append(dict(key=b['key'], name=b['name'], files=len(b['files']), shapes=shapes))
json.dump(rows, open('/tmp/direct_shape.json', 'w'), ensure_ascii=False, indent=0)
for r in rows:
    s = r['shapes'][0]
    print(f"{r['key'][:30]:32s} {r['files']:>3} glob={str(s['glob'])[:34]:36s} {s['shape'][:70]}")
