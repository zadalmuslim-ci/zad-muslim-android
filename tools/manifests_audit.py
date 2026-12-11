import re, os

Q = chr(34)

# ---------- assets ----------
man = {}
for l in open('assets_sha256-d91e388e.txt', encoding='utf-8'):
    if l.startswith('#'):
        continue
    p = l.rstrip().split('\t')
    if len(p) == 3:
        man[p[0]] = (int(p[1]), p[2])
print('assets entries', len(man))
print('assets total bytes', sum(v[0] for v in man.values()))

src = open('src7b/app/src/main/java/com/zadmuslim/app2/Integrity.kt', encoding='utf-8').read()
pat = Q + '([^' + Q + ']+)' + Q + ' to Pair[(]' + Q + '([0-9a-f]{64})' + Q + ', ([0-9]+)L[)]'
integ = dict((n, (s, int(b))) for n, s, b in re.findall(pat, src))
print('Integrity entries', len(integ))

ok = 0
bad = []
for name, (sha, size) in integ.items():
    if name in man:
        b, s2 = man[name]
        if b == size and s2 == sha:
            ok += 1
        else:
            bad.append((name, size, b, s2 == sha))
print('integrity full match (sha+size)', ok, 'mismatch', len(bad))
for x in bad[:5]:
    print('  BAD', x)

unpinned = [n for n in man if n not in integ]
print('unpinned assets', len(unpinned))
for n in sorted(unpinned):
    print('  UNPIN', n, man[n][0])

# does the code reference each unpinned asset?
code = []
for root, dirs, files in os.walk('src7b/app/src/main'):
    for f in files:
        if f.endswith('.kt'):
            code.append(open(os.path.join(root, f), encoding='utf-8', errors='replace').read())
blob = chr(10).join(code)
ref = 0
for n in sorted(unpinned):
    base = n.rsplit('/', 1)[-1]
    stem = base.split('.')[0]
    hit = (base in blob) or (stem in blob)
    if hit:
        ref += 1
    else:
        print('  UNREFERENCED', n)
print('unpinned referenced by code', ref, 'of', len(unpinned))

# ---------- pack index ----------
packs = {}
rows = []
for l in open('pack_index-0c691592.txt', encoding='utf-8'):
    if l.startswith('#'):
        continue
    p = l.rstrip().split('\t')
    if len(p) == 5:
        rows.append(p)
        packs.setdefault(p[0], []).append(p)
print('index rows', len(rows))
for k in sorted(packs):
    print('  pack', k, 'entries', len(packs[k]), 'bytes', sum(int(x[2]) for x in packs[k]))
oi = packs.get('oi_new6.pack', [])
print('oi_new6 entries', len(oi))
for x in oi:
    print('  ', x[1], x[2], x[3])
