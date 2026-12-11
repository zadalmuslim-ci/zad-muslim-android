#!/usr/bin/env python3
"""LICENSES.txt must carry one line per catalogue book, and every book's own licence text verbatim.
Fails (exit 1) when a line is missing, an extra line has no book, or a licence text is not verbatim.
"""
import json, sys

ASSETS = 'app/src/main/assets'
books = json.load(open(ASSETS + '/oi_books.json', encoding='utf-8'))['books']
text = open(ASSETS + '/LICENSES.txt', encoding='utf-8').read()
lines = [l for l in text.split('\n') if l.startswith('- ') and l.count('|') >= 2]

missing = [b['key'] for b in books if b['lic'].strip() not in text]
empty = [b['key'] for b in books if not b['lic'].strip()]
names = {b['name'].strip() for b in books}
orphan = [l.split('|')[0][2:].strip() for l in lines if l.split('|')[0][2:].strip() not in names]
print('books %d | book lines %d | lic texts missing %d | empty lic %d | orphan lines %d'
      % (len(books), len(lines), len(missing), len(empty), len(orphan)))
for k in missing[:10]: print('  MISSING', k)
for o in orphan[:10]: print('  ORPHAN', o)
# ---- terms section: every licence family actually used must have a terms line ----
FAMILIES = {
    'الملك العام': 'الملك العام',
    'CC BY 4.0': 'CC BY 4.0',
    'CC BY-SA 4.0': 'CC BY-SA 4.0',
    'CC-BY-SA-4.0': 'CC BY-SA 4.0',
    'CC0-1.0': 'CC0 1.0',
    'CC0': 'CC0 1.0',
    'MIT': 'MIT',
    'QuranEnc': 'QuranEnc',
    'quranpedia': 'quranpedia.net',
    'binbaz': 'binbaz.org.sa',
    'islamweb-terms': 'إسلام ويب',
}
used = set()
for b in books:
    lic = b.get('lic', '')
    for k, fam in FAMILIES.items():
        if k in lic:
            used.add(fam)
try:
    mz = json.load(open(ASSETS + '/adhan/muezzins.json', encoding='utf-8'))
    for r in mz:
        for k, fam in FAMILIES.items():
            if k in str(r.get('licence', '')):
                used.add(fam)
except Exception:
    pass
no_terms = [f for f in sorted(used) if f not in text]
print('licence families used %d | without a terms line %d' % (len(used), len(no_terms)))
for f in no_terms:
    print('  NO TERMS', f)
bad = bool(missing or empty or orphan) or len(lines) != len(books) or bool(no_terms)
print('LICENSES_CHECK', 'FAIL' if bad else 'PASS')
sys.exit(1 if bad else 0)
