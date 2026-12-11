#!/usr/bin/env python3
"""LICENSES.txt must carry one line per catalogue book, every book's own licence text verbatim,
and a counted final section for older editions that have no book in the library.

Fails (exit 1) when:
- a book's licence text is missing from the file, or a book has an empty licence;
- a book line's name is not a catalogue name (orphan), or two book lines share one name;
- the final section "طبعات أقدم مطابقة" is missing, empty, or holds a different number of lines
  than the count written in its own header (the canary: deleting the section or one of its lines
  turns the gate red).
"""
import json, re, sys

ASSETS = 'app/src/main/assets'
MARK = '=== طبعات أقدم مطابقة (بلا كتاب ظاهر في المكتبة)'

books = json.load(open(ASSETS + '/oi_books.json', encoding='utf-8'))['books']
text = open(ASSETS + '/LICENSES.txt', encoding='utf-8').read()
lines = text.split('\n')

names = {b['name'].strip() for b in books}
distinct = len(names)

mark_at = [i for i, l in enumerate(lines) if l.startswith(MARK)]
head = lines[:mark_at[0]] if mark_at else lines
section = lines[mark_at[0] + 1:] if mark_at else []

book_lines = [l for l in head if l.startswith('- ') and l.count('|') >= 2]
section_lines = [l for l in section if l.startswith('- ')]
line_names = [l.split('|')[0][2:].strip() for l in book_lines]

missing = [b['key'] for b in books if b['lic'].strip() not in text]
empty = [b['key'] for b in books if not b['lic'].strip()]
orphan = [n for n in line_names if n not in names]
dup = sorted({n for n in line_names if line_names.count(n) > 1})

declared = None
if mark_at:
    m = re.search(r'—\s*(\d+)\s*سطرًا', lines[mark_at[0]])
    declared = int(m.group(1)) if m else None

print('books %d | distinct names %d | book lines %d | lic texts missing %d | empty lic %d | orphan lines %d | duplicate names %d'
      % (len(books), distinct, len(book_lines), len(missing), len(empty), len(orphan), len(dup)))
print('older-editions section: %s | declared %s | lines %d'
      % ('present' if mark_at else 'MISSING', declared, len(section_lines)))

for k in missing[:10]:
    print('  MISSING', k)
for n in orphan[:10]:
    print('  ORPHAN', n)
for n in dup[:10]:
    print('  DUPLICATE', n)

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

bad = bool(missing or empty or orphan or dup)
bad = bad or len(book_lines) != distinct
bad = bad or not mark_at or declared is None or declared != len(section_lines) or not section_lines
bad = bad or bool(no_terms)
print('LICENSES_CHECK', 'FAIL' if bad else 'PASS')
sys.exit(1 if bad else 0)
