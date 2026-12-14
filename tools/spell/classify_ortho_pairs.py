import gzip, csv, collections, re, json

NORM = str.maketrans({'أ': 'ا', 'إ': 'ا', 'آ': 'ا', 'ٱ': 'ا', 'ى': 'ي', 'ة': 'ه',
                      'ئ': 'ي', 'ؤ': 'و', 'ء': ''})

rows = list(csv.DictReader(gzip.open('/tmp/pf/tools/spell/ortho_fix_20261214.ledger.tsv.gz', 'rt', encoding='utf-8'), delimiter='\t'))
print('ledger rows', len(rows))


def cls(w, r):
    if w == r:
        return 'identical'
    if w.translate(NORM) == r.translate(NORM):
        return 'orthographic'
    if w.replace(' ', '') == r.replace(' ', ''):
        return 'space'
    return 'letters'


c = collections.Counter()
pairs = collections.Counter()
for x in rows:
    k = cls(x['wrong'], x['right'])
    c[k] += 1
    pairs[(x['wrong'], x['right'], k)] += 1
print(dict(c))
print('\ntop pairs:')
for (w, r, k), n in pairs.most_common(20):
    print('  %-10s -> %-10s %-12s %d' % (w, r, k, n))
print('\nspace rows (dangerous):')
for (w, r, k), n in pairs.most_common(400):
    if k == 'space':
        print('  %-18s -> %-18s %d' % (w, r, n))
print('\nletters rows (may change meaning) — top 25:')
i = 0
for (w, r, k), n in pairs.most_common(3000):
    if k == 'letters':
        print('  %-14s -> %-14s %d' % (w, r, n))
        i += 1
        if i >= 25:
            break
print('\nletters pairs total distinct:', sum(1 for (w, r, k) in pairs if k == 'letters'),
      'rows:', sum(n for (w, r, k), n in pairs.items() if k == 'letters'))
print('space pairs total distinct:', sum(1 for (w, r, k) in pairs if k == 'space'),
      'rows:', sum(n for (w, r, k), n in pairs.items() if k == 'space'))
