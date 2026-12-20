#!/usr/bin/env python3
"""Export a direct (non-OpenITI-catalogue) book as .txt.gz in the same shape: a title line then the text."""
import sys, os, json, re, gzip, hashlib, lzma
sys.path.insert(0, os.path.dirname(os.path.abspath(__file__)))
import book_export as BE
from gate_content import guard, ContentRejected
from zpk_index import Pack

PACKS = ['/downloads/zadlib_apk_new.pack', '/downloads/gap252_new.pack', '/downloads/zadlib_vol2.pack', '/downloads/oi_new6.pack']
IDX = {}
for p in PACKS:
    if os.path.exists(p):
        k = Pack(p)
        for e in k.entries:
            IDX.setdefault(e, k)

def dp_sections(files):
    """DB.dp["<sub>"]={meta,secs:[{t,x}]} (or {meta,verses}) inside each file."""
    out = []
    for f in files:
        k = IDX.get(f)
        if k is None:
            continue
        txt = k.read(f).decode('utf-8', 'replace')
        for m in re.finditer(r'dp\[\s*"([^"]+)"\s*\]\s*=\s*', txt):
            sub = m.group(1)
            i = m.end()
            try:
                obj = json.JSONDecoder().raw_decode(txt, i)[0]
            except Exception:
                continue
            meta = obj.get('meta') or {}
            title = meta.get('title') or sub
            for s in (obj.get('secs') or []):
                if isinstance(s, dict) and isinstance(s.get('x'), str):
                    out.append((s.get('t') or '', s['x']))
            for v in (obj.get('verses') or []):
                if isinstance(v, dict) and isinstance(v.get('x'), str):
                    out.append((v.get('t') or title, v['x']))
    return out

def export(key, files, outdir='/tmp/books'):
    secs = dp_sections(files)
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
    os.makedirs(outdir, exist_ok=True)
    p = os.path.join(outdir, key + '.txt.gz')
    with gzip.open(p, 'wb', compresslevel=9) as f:
        f.write(body)
    return {'key': key, 'pack': 'direct', 'vols': len(files), 'units': len(secs), 'chars': chars,
            'raw_bytes': len(body), 'gz': os.path.getsize(p), 'path': p, 'sha': hashlib.sha256(body).hexdigest()}

if __name__ == '__main__':
    bk = {b['key']: b for b in json.load(open('/tmp/direct_books3.json'))['books']}
    for key in sys.argv[1:]:
        b = bk[key]
        print(json.dumps(export('taht', b['files']), ensure_ascii=False), flush=True)
