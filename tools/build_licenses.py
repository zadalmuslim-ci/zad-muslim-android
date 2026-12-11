#!/usr/bin/env python3
"""Build LICENSES.txt from the HEAD catalogue, the old shipped file and library_editions.csv.

Rules:
- one line per distinct book name (316 catalogue rows -> 300 names), all licence texts of that
  name joined verbatim in the one line (duplicates merged, nothing shortened);
- old lines whose name is not a book name and that map to a book are appended to that book's line;
- every other old line is kept verbatim in the final counted section "طبعات أقدم مطابقة";
- legacy_editions keeps its own lines and declares every line of that final section.
"""
import collections, csv, hashlib, json, re, sys

CAT = '/downloads/oi_books-538d0219.json'
OLD = '/downloads/LICENSES-4b9f57c0.txt'
ED = 'library_editions.csv'
OUT = 'LICENSES.txt'
SIDE = 'LEGACY_DROPPED_LINES.txt'
MARK = '=== طبعات أقدم مطابقة (بلا كتاب ظاهر في المكتبة)'

books = json.load(open(CAT, encoding='utf-8'))['books']
vis = [b for b in books if not b.get('alias')]
vnames = [b['name'].strip() for b in vis]
ed = {r['key']: r for r in csv.DictReader(open(ED, encoding='utf-8', newline=''))}


def norm(s):
    s = re.sub(r'[\u064B-\u0652\u0670\u0640]', '', s)
    s = re.sub(r'[()\[\]«»،:؛.,\-–—/]', ' ', s)
    return ' '.join(s.split())


vnorm = {}
for n in vnames:
    vnorm.setdefault(norm(n), n)


def basis(k):
    r = ed.get(k)
    if not r:
        return 'غير مقيس — الصف مش في ملف الطبعات'
    return '%s — %s' % (r['state'].strip(), r['evidence_source'].strip() or 'بلا دليل مسجَّل')


by = collections.OrderedDict()
for b in books:
    by.setdefault(b['name'].strip(), []).append(b)
book_names = list(by.keys())
bset = set(book_names)

src = open(OLD, encoding='utf-8').read().split('\n')
old = [l for l in src if l.startswith('- ') and l.count('|') >= 2]


def nm(l):
    return l.removeprefix('- ').split(' | ')[0].strip()


def content(l):
    return ' · '.join(p.strip() for p in l.removeprefix('- ').split(' | ')[1:] if p.strip())


cand = [l for l in old if nm(l) not in bset]
extra = collections.defaultdict(list)
orphans = []
for l in cand:
    n = nm(l)
    k = norm(n)
    tgt = vnorm.get(k)
    if not tgt:
        hit = [v for v in book_names if norm(v) and (norm(v) in k or k in norm(v))]
        tgt = hit[0] if hit else None
    c = content(l)
    if tgt and c:
        extra[tgt].append((n, c))
    else:
        orphans.append(l)

book_lines = []
for n, rows in by.items():
    lics, bases = [], []
    for b in rows:
        lic = b['lic'].strip()
        if lic not in lics:
            lics.append(lic)
        bs = basis(b['key'])
        if bs not in bases:
            bases.append(bs)
    line = '- %s | %s | الأساس: %s' % (n, ' | '.join(lics), ' · '.join(bases))
    if n in extra:
        line += ' | نسخة أقدم مطابقة (' + ' · '.join(x for x, _ in extra[n]) + '): ' + \
                ' ؛ '.join('%s: %s' % (x, c) for x, c in extra[n])
    book_lines.append(line)

# legacy block: keep only mappings whose line still exists, point every target at a visible book or
# "(بلا كتاب ظاهر)", and declare every line of the final section.
attr_names = set(book_names) | {nm(l) for l in orphans}

def fix_target(k, v):
    if v in set(vnames):
        return v
    m = vnorm.get(norm(v))
    if m:
        return m
    if k in set(vnames):
        return k
    return '(بلا كتاب ظاهر)'


legacy = []
declared = set()
for l in src:
    if not l.startswith('legacy_editions:'):
        continue
    body = l.removeprefix('legacy_editions:').strip()
    at = body.index(' => ')
    k, v = body[:at].strip(), body[at + 4:].strip()
    if k not in attr_names or k in declared:
        continue
    legacy.append('legacy_editions: %s => %s' % (k, fix_target(k, v)))
    declared.add(k)

added = 0
for l in orphans:
    n = nm(l)
    if n not in declared and n not in set(vnames):
        legacy.append('legacy_editions: %s => (بلا كتاب ظاهر)' % n)
        declared.add(n)
        added += 1

# book lines whose name belongs to an alias row must say which visible book they belong to.
bykey = {b['key']: b for b in books}
for b in books:
    n = b['name'].strip()
    if n in set(vnames) or n in declared:
        continue
    tgt, seen = b.get('alias'), set()
    while tgt in bykey and bykey[tgt].get('alias') and tgt not in seen:
        seen.add(tgt)
        tgt = bykey[tgt]['alias']
    tname = bykey.get(tgt, {}).get('name', '').strip()
    legacy.append('legacy_editions: %s => %s' % (n, tname if tname in set(vnames) else '(بلا كتاب ظاهر)'))
    declared.add(n)
    added += 1

leg_start = [i for i, l in enumerate(src) if l.startswith('legacy_editions:')][0]
book_end = [i for i, l in enumerate(src) if l.startswith('- ') and l.count('|') >= 2][-1]
head = src[:leg_start]
tail = src[book_end + 1:]

sec = ['', '============================================================',
       '%s — %d سطرًا ===' % (MARK, len(orphans)),
       'سطور إسناد لطبعات أقدم مش ليها كتاب في المكتبة الحالية: محفوظة بنصها كامل جوه التطبيق، ومفيش كتاب بيتحسب منها.',
       '============================================================', ''] + orphans

out = '\n'.join(head + legacy + book_lines + tail + sec) + '\n'
open(OUT, 'w', encoding='utf-8', newline='\n').write(out)
open(SIDE, 'w', encoding='utf-8', newline='\n').write('\n'.join(orphans) + '\n')

blob = out.encode()
print('books %d | distinct names %d | book lines %d' % (len(books), len(book_names), len(book_lines)))
print('old lines %d | already a book name %d | candidates %d | merged into %d books (%d lines) | section %d'
      % (len(old), len(old) - len(cand), len(cand), len(extra), sum(len(v) for v in extra.values()), len(orphans)))
print('legacy %d (new %d)' % (len(legacy), added))
print('LICENSES.txt %d bytes | %d lines | sha256 %s' % (len(blob), out.count('\n'), hashlib.sha256(blob).hexdigest()))
