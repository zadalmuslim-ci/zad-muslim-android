#!/usr/bin/env python3
# -*- coding: utf-8 -*-
"""G84b — spelling regression gate for the book corpus.

Every word that was corrected in a book file (rows of spelling_log.csv under
app/src/main/assets/vol/data/oi_lz/) must stay corrected. If the same wrong spelling comes back in a
new build, this gate fails and names the book and the word.
Usage: gate_spelling_regression.py [ROOT]
"""
import lzma, os, re, sys, json, collections

AR = 'ءآأؤإئابةتثجحخدذرزسشصضطظعغفقكلمنهوىي'


def main():
    root = sys.argv[1] if len(sys.argv) > 1 else '.'
    log = os.path.join(root, 'spelling_log.csv')
    if not os.path.exists(log):
        print('G84b: SKIP — no spelling_log.csv')
        return 0
    want = collections.defaultdict(set)
    for line in open(log, encoding='utf-8'):
        p = line.rstrip('\n').split(',')
        if len(p) < 5 or '/oi_lz/' not in p[0]:
            continue
        try:
            para = int(p[1])
        except ValueError:
            continue
        want[p[0]].add((para, p[3]))
    bad = []
    for path, words in sorted(want.items()):
        full = os.path.join(root, path)
        if not os.path.exists(full):
            bad.append((path, 'MISSING FILE'))
            continue
        raw = lzma.decompress(open(full, 'rb').read()).decode('utf-8', 'replace')
        m = re.search(r'DB\.oi\["[^"]+"\]\s*=\s*(\[.*\]);?\s*$', raw.strip(), re.S)
        if not m:
            bad.append((path, 'NO-ROWS'))
            continue
        rows = json.loads(m.group(1))
        for para, w in words:
            body = rows[para][1] if para < len(rows) and len(rows[para]) > 1 else ''
            if re.search(r'(?<![' + AR + '])' + re.escape(w) + r'(?![' + AR + '])', body):
                bad.append((path + ':' + str(para), w))
    if bad:
        print('G84b: FAIL — %d regression(s)' % len(bad))
        for p, w in bad[:20]:
            print('   ', p, w)
        return 1
    print('G84b: PASS — %d files, %d words stay corrected' % (len(want), sum(len(v) for v in want.values())))
    return 0


if __name__ == '__main__':
    sys.exit(main())
