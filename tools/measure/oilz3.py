import json, os, re, collections
os.chdir('/tmp/zad')
D = 'app/src/main/assets/vol/data/oi_lz'
books = json.load(open('app/src/main/assets/oi_books.json', encoding='utf-8'))
books = books['books'] if isinstance(books, dict) else books
visible = {b['key']: b for b in books if not b.get('hidden') and not b.get('alias')}
hidden = {b['key'] for b in books if b.get('hidden')}
alias = {b['key'] for b in books if b.get('alias')}
part_of = {}
for k, b in visible.items():
    for p in (b.get('parts') or []):
        pk = p.split('|')[0].strip()
        if pk:
            part_of[pk] = k
known = sorted(set(list(visible) + list(part_of)), key=len, reverse=True)

rows = []
for f in sorted(os.listdir(D)):
    if not f.endswith('.lzma'):
        continue
    name = f[:-5]
    rows.append((f, os.path.getsize(os.path.join(D, f)), name))

# group volume files per key
vols = collections.defaultdict(dict)
idx = {}
other = []
for f, size, name in rows:
    hit = None
    is_idx = name.endswith('_idx')
    base = name[:-4] if is_idx else name
    for k in known:
        if base == k:
            hit = (k, 0, True)
            break
        if not is_idx and base.startswith(k) and base[len(k):].isdigit():
            hit = (k, int(base[len(k):]), False)
            break
    if hit is None:
        for k in sorted(hidden | alias, key=len, reverse=True):
            if base == k or (not is_idx and base.startswith(k) and base[len(k):].isdigit()):
                hit = (k, int(base[len(k):]) if not is_idx else 0, is_idx)
                break
    if hit is None:
        other.append((f, size, name))
        continue
    k, v, isidx = hit
    if isidx:
        idx[k] = (f, size)
    else:
        vols[k][v] = (f, size)

# contiguity: extendWithFiles probes 1.. until a miss
reach, unreach = [], []
for k, d in vols.items():
    nums = sorted(d)
    contiguous_to = 0
    for i in range(1, len(nums) + 1):
        if i in d:
            contiguous_to = i
        else:
            break
    for v in nums:
        f, size = d[v]
        if k in visible and v <= contiguous_to:
            reach.append((f, size, k, v, 'visible-book', 'reachable', 'OiPaths.volumePath + OiLib.kt:162 extendWithFiles (contiguous 1..%d)' % contiguous_to))
        elif k in part_of and v == 1:
            reach.append((f, size, k, v, 'group-part', 'reachable', 'OiLib.kt:238 groupVolumes'))
        elif k in hidden:
            unreach.append((f, size, k, v, 'hidden-book', 'unreachable', 'OiLib.kt:92 drops hidden rows'))
        elif k in alias:
            unreach.append((f, size, k, v, 'alias-row', 'unreachable', 'OiLib.kt:95 alias'))
        else:
            unreach.append((f, size, k, v, 'gap', 'unreachable', 'volume %d beyond contiguous probe 1..%d' % (v, contiguous_to)))
for k, (f, size) in idx.items():
    if k in visible or k in part_of:
        reach.append((f, size, k, 'idx', 'visible-book', 'reachable', 'OiLib.kt:124/139/242'))
    elif k in hidden:
        unreach.append((f, size, k, 'idx', 'hidden-book', 'unreachable', 'OiLib.kt:92'))
    else:
        unreach.append((f, size, k, 'idx', 'alias-row', 'unreachable', 'OiLib.kt:95'))

tpl = []
for f, size, name in other:
    if re.fullmatch(r'bidayan\d+', name) or name.startswith('fiqh_') or name == 'tafsir_sadi_qenc':
        tpl.append((f, size, name, '-', 'template', 'reachable', 'AskCatalog.kt:25 / FiqhTopics.kt:37 / Tafsir.kt:42'))
    else:
        unreach.append((f, size, name, '-', 'no-catalogue-key', 'unreachable', 'no catalogue row matches'))

allr = reach + tpl
print('total', len(allr) + len(unreach))
print('reachable', len(allr), '%.1f MB' % (sum(x[1] for x in allr) / 1048576))
print('unreachable', len(unreach), '%.1f MB' % (sum(x[1] for x in unreach) / 1048576))
print('unreachable states', dict(collections.Counter(x[4] for x in unreach)))
print('fiqh files', sum(1 for x in tpl if x[0].startswith('fiqh_')), 'bidayan', sum(1 for x in tpl if x[0].startswith('bidayan')))

with open('/downloads/OI_LZ_REACHABILITY.tsv', 'w', encoding='utf-8') as f:
    f.write('file\tbytes\tkey\tvolume\tcatalogue_state\tverdict\tpath_reference\n')
    for r in sorted(allr + unreach, key=lambda x: (x[5], -x[1])):
        f.write('\t'.join(str(x) for x in r) + '\n')
