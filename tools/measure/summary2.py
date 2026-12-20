import os, re, sys, json, collections
sys.path.insert(0, '/tmp/an')
os.chdir('/tmp/zad')
sys.path.insert(0, 'tools')
import importlib.util
spec = importlib.util.spec_from_file_location('inv', '/tmp/an/inv.py')

# re-use the stripper + parser from inv.py without running its main body
src = open('/tmp/an/inv.py', encoding='utf-8').read()
head = src.split('# ---------------------------------------------------------------- index')[0]
ns = {}
exec(head, ns)
strip_comments = ns['strip_comments']
parse_decls = ns['parse_decls']
IDENT = ns['IDENT']

MAIN = ['app/src/main/java', 'core/src/main/kotlin', 'zpk/src/main/kotlin',
        'content/src/main/kotlin', 'cryptolab/src/main/kotlin', 'benchmark/src/main/java']
files = []
seen = set()
for d in MAIN:
    for dp, dn, fn in os.walk(d):
        for f in fn:
            if f.endswith('.kt'):
                p = os.path.realpath(os.path.join(dp, f))
                if p not in seen:
                    seen.add(p)
                    files.append(os.path.relpath(p, '.'))
files.sort()

code, lines = {}, {}
for r in files:
    raw = open(r, encoding='utf-8', errors='replace').read()
    lines[r] = raw.count('\n') + 1
    code[r] = strip_comments(raw)

decls = []
for r in files:
    decls.extend(parse_decls(r, code[r]))

by_name_files = collections.defaultdict(set)
for r in files:
    for tok in set(IDENT.findall(code[r])):
        by_name_files[tok].add(r)

top = [d for d in decls if d['container'] is None and not d['private'] and not d['override']]
rows = []
for r in files:
    mine = [d for d in top if d['file'] == r]
    users = set()
    for d in mine:
        users |= (by_name_files.get(d['name'], set()) - {r})
    rows.append((lines[r], len(users), r, len(mine)))
rows.sort(reverse=True)
print('=== TOP 15 BY SIZE (lines, distinct consuming files, top-level decls) ===')
for L, u, r, n in rows[:15]:
    print('%5d  users=%-3d decls=%-3d %s' % (L, u, n, r))

print('\n=== TOP 10 BY CONSUMERS ===')
for L, u, r, n in sorted(rows, key=lambda x: -x[1])[:10]:
    print('users=%-3d lines=%-5d %s' % (u, L, r))

# ---- unused res files
res_dirs = ['app/src/main/res/drawable', 'app/src/main/res/drawable-nodpi', 'app/src/main/res/raw',
            'app/src/main/res/layout', 'app/src/main/res/xml']
res_files = []
for d in res_dirs:
    if not os.path.isdir(d):
        continue
    for f in os.listdir(d):
        p = os.path.join(d, f)
        if os.path.isfile(p):
            res_files.append(p)
for d in ('app/src/main/res',):
    for dp, dn, fn in os.walk(d):
        if 'mipmap' in dp:
            for f in fn:
                res_files.append(os.path.join(dp, f))

all_text = '\n'.join(open(p, encoding='utf-8', errors='replace').read()
                     for p in files) + '\n'
xml_text = []
for dp, dn, fn in os.walk('app/src/main/res'):
    for f in fn:
        if f.endswith('.xml'):
            xml_text.append(open(os.path.join(dp, f), encoding='utf-8', errors='replace').read())
man = open('app/src/main/AndroidManifest.xml', encoding='utf-8').read()
all_text += '\n'.join(xml_text) + man
unused_res = []
for p in res_files:
    base = os.path.basename(p)
    stem = base.split('.')[0]
    if stem in ('ic_launcher', 'ic_launcher_round', 'ic_launcher_background', 'ic_launcher_foreground'):
        continue
    if stem in all_text or base in all_text:
        continue
    unused_res.append((os.path.getsize(p), p))
unused_res.sort(reverse=True)
print('\n=== UNUSED RES FILES: %d, %.2f MB ===' % (len(unused_res), sum(s for s, _ in unused_res) / 1048576))
for s, p in unused_res[:12]:
    print('%8d %s' % (s, p))

# ---- path list duplication (how many files repeat the same asset path)
paths = set()
for r in files:
    for m in re.finditer(r'"((?:vol/)?data/[^"]+\.(?:lzma|js|json|pack))"', code[r]):
        paths.add(m.group(1))
print('\n=== asset paths named in Kotlin: %d distinct ===' % len(paths))
holders = collections.Counter()
for p in list(paths)[:400]:
    for r in files:
        if p in code[r]:
            holders[r] += 1
for r, n in holders.most_common(8):
    print('%-70s %d paths' % (r, n))

# how many non-kotlin files repeat the full path list
dup_lists = []
for cand in ('app/src/main/assets/content_manifest.txt', 'tools/MANIFEST_ALL.tsv', 'tools/assets_sha256.txt',
             'tools/TREE_MANIFEST.txt', 'tools/corpus_pack.manifest'):
    if os.path.isfile(cand):
        txt = open(cand, encoding='utf-8', errors='replace').read()
        hit = sum(1 for p in list(paths) if p in txt)
        dup_lists.append((cand, hit, len(paths)))
print('\n=== path lists in other files ===')
for c, h, t in dup_lists:
    print('%-45s %d of %d paths' % (c, h, t))
