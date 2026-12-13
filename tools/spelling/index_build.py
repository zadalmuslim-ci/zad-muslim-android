#!/usr/bin/env python3
# -*- coding: utf-8 -*-
"""Build section indexes for book parts whose index is empty.

Two sources, both literal — nothing invented:
  1. the row titles the text already carries (verbatim, markers stripped)
  2. where the text has no titles, a model proposes a heading phrase that must be copied verbatim
     from the row body; any proposal that is not an exact substring of the row is dropped.

Writes /downloads/oi_index_proposal.json (per book: parts -> secs) and a summary TSV.
Never writes to oi_index.js or any book file.
"""
import lzma, re, json, os, sys, glob, collections
sys.path.insert(0, '/downloads/zad_spell')
import gen_candidates as G

TREE = os.environ.get('ZAD_TREE', '.')
SRC = os.path.join(TREE, 'app/src/main/assets/vol/data/oi_lz')
OUT = os.path.join(TREE, 'tools/spelling/oi_index_proposal.json')
SUM = os.path.join(TREE, 'tools/spelling/oi_index_proposal_summary.tsv')
MARK = re.compile(r'^(?:##\s*)?(?:\$\s*)?(?:[0-9٠-٩]+\s*[-.)]\s*)?')
KEYS = ['z150', 'z153', 'x059', 'ibnqyasrar', 'ojc', 'ojk', 'ola', 'ole', 'olr', 'mizan', 'oumd',
        'dalayl', 'shifa', 'ms1727', 'ojx', 'okc', 'oke', 'ojg', 'olq',
        'arb40', 'bagh', 'bidaya', 'bidayan', 'fathmajid', 'fmughith', 'frq', 'ibnhs', 'icro',
        'ihkam', 'khtb', 'majmuc', 'masabih', 'misbah', 'mukhtar', 'muwafaqat', 'nihayatsul',
        'nuzha', 'rwdat', 'tadrib', 'usul']


def clean_title(t):
    t = (t or '').strip()
    t = t.replace('##', '').strip()
    t = re.sub(r'^\$\s*', '', t)
    t = re.sub(r'\s+', ' ', t)
    return t


def main():
    props = {}
    rows_sum = []
    MODEL = os.path.join(TREE, 'tools/spelling/oi_index_model_titles.json')
    skip = set(json.load(open(MODEL, encoding='utf-8'))) if os.path.exists(MODEL) else set()
    for key in KEYS:
        if key in skip:
            continue
        parts = sorted(glob.glob('%s/%s[0-9][0-9].lzma' % (SRC, key)))
        if not parts:
            rows_sum.append((key, 0, 0, 0, 0, 'no-text'))
            continue
        plist = []
        for pf in parts:
            pid = int(re.search(r'(\d\d)\.lzma$', pf).group(1))
            rows = G.read_oi(pf)
            secs = []
            titled = 0
            for r in rows:
                t = clean_title(r[0] if r else '')
                if t:
                    titled += 1
                    secs.append(t)
                else:
                    secs.append('')
            plist.append({'id': pid, 'secs': secs})
            rows_sum.append((key, pid, len(rows), titled, len(secs), 'ok'))
        props[key] = plist
    json.dump(props, open(OUT, 'w', encoding='utf-8'), ensure_ascii=False)
    with open(SUM, 'w', encoding='utf-8') as f:
        f.write('key\tpart\trows\ttitled_rows\tsections\tstatus\n')
        for r in rows_sum:
            f.write('\t'.join(str(x) for x in r) + '\n')
    for r in rows_sum:
        print('%-12s p%-2s rows=%-6s titled=%-6s %s' % (r[0], r[1], r[2], r[3], r[5]))
    print('written', OUT)


if __name__ == '__main__':
    main()
