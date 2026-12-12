import json, re, os

d = json.load(open('app/src/main/assets/oi_books.json'))
books = d['books']
assets = set()
for root, dirs, files in os.walk('app/src/main/assets'):
    for f in files:
        assets.add(os.path.relpath(os.path.join(root, f), 'app/src/main/assets'))
for line in open('/tmp/voldata.txt'):
    line = line.strip()
    if line.startswith('app/src/main/assets/'):
        assets.add(line[len('app/src/main/assets/'):])

man = {}
for line in open('/tmp/MAN.tsv', encoding='utf-8'):
    if line.startswith('#'):
        continue
    p = line.rstrip('\n').split('\t')
    if len(p) == 3 and p[0] != 'pack':
        man[p[1]] = int(p[2])

arch = {os.path.basename(x) for x in open('/tmp/arch.txt').read().split()}
SECOND = re.compile('نسخة تانية')


def ishid(b):
    return b.get('hidden') is True or str(b.get('hidden')) == 'true'


hid = [b for b in books if ishid(b)]
vis = [b for b in books if not ishid(b)]


def declared(b):
    out = []
    for f in (b.get('files') or []):
        f = str(f)
        cands = [f, 'vol/data/' + f]
        if f.startswith('data/'):
            cands.append('vol/data/' + f[5:])
        for c in cands:
            if c in assets:
                out.append(c)
                break
    return out


def volpaths(b):
    if b.get('alias'):
        return []
    parts = b.get('parts') or []
    if parts:
        return ['vol/data/oi_lz/' + p.split('|')[0].strip() + '01.lzma' for p in parts]
    n = int(b.get('n') or 0)
    return ['vol/data/oi_lz/%s%02d.lzma' % (b['key'], i) for i in range(1, max(n, 1) + 1)]


vispaths = set()
for b in vis:
    vispaths |= set(declared(b))
    vispaths |= set(volpaths(b))

rows = []
for b in hid:
    dec = declared(b)
    vol = volpaths(b)
    inassets = [p for p in dec + vol if p in assets]
    inman = [p for p in vol if p.replace('vol/data/', 'data/') in man]
    inarch = [os.path.basename(p) for p in vol if os.path.basename(p) in arch]
    shared = sorted(set(dec + vol) & vispaths)
    rows.append(dict(key=b['key'], name=b['name'], alias=b.get('alias'),
                     second=bool(SECOND.search(str(b.get('note', '')))),
                     files=b.get('files') or [], n=b.get('n'), dec=dec, vol=vol[:4],
                     inassets=inassets, inman=inman, inarch=inarch, shared=shared,
                     cat=b['cat'], note=b.get('note') or ''))

print('hidden', len(hid), 'visible', len(vis))
c = {'alias': 0, 'second': 0, 'inassets': 0, 'inman': 0, 'inarch': 0, 'none': 0, 'shared': 0}
for r in rows:
    if r['alias']:
        c['alias'] += 1
    elif r['second']:
        c['second'] += 1
    elif r['inassets']:
        c['inassets'] += 1
    elif r['inman']:
        c['inman'] += 1
    elif r['inarch']:
        c['inarch'] += 1
    else:
        c['none'] += 1
    if r['shared']:
        c['shared'] += 1
print(c)
json.dump(rows, open('/tmp/hidrows.json', 'w'), ensure_ascii=False, indent=0)

print('--- rows with shipped asset, not alias')
for r in rows:
    if r['inassets'] and not r['alias']:
        print('SHIPPED', r['key'], r['name'][:40], r['inassets'][:2], 'shared=', r['shared'][:2], 'second=', r['second'])
print('--- rows with no pack and no archive and no asset')
for r in rows:
    if not (r['alias'] or r['inassets'] or r['inman'] or r['inarch']):
        print('NONE', r['key'], r['name'][:50], r['vol'][:2], r['files'][:2])
