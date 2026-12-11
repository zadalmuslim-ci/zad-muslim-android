#!/usr/bin/env python3
"""Export one book of the shipped corpus as plain text: one line per section (title TAB text)."""
import sys, os, re, json, lzma, gzip, hashlib, glob
sys.path.insert(0, os.path.dirname(os.path.abspath(__file__)))
from zpk_index import Pack
from gate_content import guard, ContentRejected

PACKS = ['/downloads/zad_corpus.pack', '/downloads/zad_corpus_2m_v2.pack', '/downloads/zadlib.pack']


def open_pack(path=None):
    for p in ([path] if path else PACKS):
        if os.path.exists(p):
            return p, Pack(p)
    raise SystemExit('no corpus pack')


def vol_names(pack, key):
    out = []
    for n in pack.entries:
        if not n.startswith('data/oi_lz/'):
            continue
        base = n[len('data/oi_lz/'):]
        if not base.endswith('.lzma'):
            continue
        stem = base[:-5]
        m = re.fullmatch(re.escape(key) + r'(\d+)', stem)
        if m:
            out.append((int(m.group(1)), n))
        elif stem == key:
            out.append((0, n))
    return [n for _, n in sorted(out)]


def unjs(txt):
    """The file is a JS assignment holding one JSON array; take the array and decode it."""
    m = re.search(r'\]\s*=\s*(\[)', txt)
    if not m:
        return None
    i = m.start(1)
    try:
        return json.JSONDecoder().raw_decode(txt, i)[0]
    except Exception:
        pass
    j = txt.rfind(']')
    if j < i:
        return None
    body = txt[i:j + 1]
    body = re.sub(r'([{,]\s*)([A-Za-z_$][\w$]*)\s*:', r'\1"\2":', body)
    body = body.replace("\\'", "'")
    try:
        return json.loads(body)
    except Exception:
        return None


def sections(pack, key):
    secs = []
    for name in vol_names(pack, key):
        comp = pack.read(name)
        raw = lzma.decompress(comp, format=lzma.FORMAT_ALONE)
        txt = raw.decode('utf-8', 'replace')
        arr = unjs(txt)
        if arr is None:
            secs.append(('?unparsed:' + name, txt))
            continue
        for row in arr:
            if isinstance(row, list) and len(row) >= 2 and isinstance(row[0], str) and isinstance(row[1], str):
                secs.append((row[0], row[1]))
    return secs


def export(key, outdir='/tmp/books'):
    path, pack = open_pack()
    secs = sections(pack, key)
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
    sha = hashlib.sha256(body).hexdigest()
    return {'key': key, 'pack': os.path.basename(path), 'vols': len(vol_names(pack, key)), 'units': len(secs),
            'chars': chars, 'raw_bytes': len(body), 'gz': os.path.getsize(p), 'path': p, 'sha': sha}


if __name__ == '__main__':
    keys = sys.argv[1:] or ['z083']
    for k in keys:
        r = export(k)
        print(json.dumps(r, ensure_ascii=False))
