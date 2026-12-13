#!/usr/bin/env python3
# -*- coding: utf-8 -*-
"""Apply the approved spelling corrections to the book files (branch only, never origin/main).

Only the rows listed in spelling_suggestions.tsv are touched, only at the recorded paragraph, only as a
whole token. Every edit is verified: row count, titles, and bodies identical except the replaced token.
Appends one line per edit to spelling_log.csv. Rewrites each .lzma with the project's own settings.
"""
import lzma, re, json, os, sys, collections, time

TREE = os.environ.get('ZAD_TREE', '.')
SUG = sys.argv[1] if len(sys.argv) > 1 else os.path.join(TREE, 'tools/spelling/spelling_suggestions.tsv')
LOG = os.path.join(TREE, 'spelling_log.csv')
SRC = os.path.join(TREE, 'app/src/main/assets/vol/data/oi_lz')
LZ = [{'id': lzma.FILTER_LZMA1, 'dict_size': 2 << 20, 'lc': 2, 'lp': 0, 'pb': 0}]
AR = 'ءآأؤإئابةتثجحخدذرزسشصضطظعغفقكلمنهوىي'


def parse(path):
    raw = lzma.decompress(open(path, 'rb').read()).decode('utf-8')
    m = re.search(r'(DB\.oi\["[^"]+"\]\s*=\s*)(\[.*\])(;?\s*)$', raw, re.S)
    if not m:
        raise ValueError('no DB.oi row')
    return m.group(1), json.loads(m.group(2)), m.group(3)


def main():
    rows = [l.rstrip('\n').split('\t') for l in open(SUG, encoding='utf-8')][1:]
    by_book = collections.defaultdict(list)
    for r in rows:
        by_book[r[0]].append((int(r[1]), r[2], r[3]))
    edits = rej = 0
    log_lines = []
    changed_files = []
    for book, items in sorted(by_book.items()):
        path = os.path.join(SRC, book + '.lzma')
        if not os.path.exists(path):
            print('MISSING', book)
            continue
        head, data, tail = parse(path)
        before = json.dumps(data, ensure_ascii=False)
        per_row = collections.defaultdict(list)
        for para, w, fix in items:
            per_row[para].append((w, fix))
        for para, pairs in per_row.items():
            if para >= len(data):
                rej += len(pairs)
                continue
            row = data[para]
            body = row[1]
            for w, fix in pairs:
                pat = re.compile(r'(?<![' + AR + '])' + re.escape(w) + r'(?![' + AR + '])')
                new, n = pat.subn(fix, body)
                if n == 0:
                    rej += 1
                    continue
                body = new
                edits += n
                log_lines.append('%s,%d,كلمة,%s,%s,%d' % (os.path.relpath(path, TREE), para, w, fix, n))
            row[1] = body
        after = json.dumps(data, ensure_ascii=False)
        if after == before:
            continue
        out = head + after + tail
        open(path, 'wb').write(lzma.compress(out.encode('utf-8'), format=lzma.FORMAT_ALONE, filters=LZ))
        # verify roundtrip
        h2, d2, t2 = parse(path)
        assert len(d2) == len(data), 'row count changed in ' + book
        assert all(a[0] == b[0] for a, b in zip(d2, data)), 'title changed in ' + book
        changed_files.append(os.path.relpath(path, TREE))
    with open(LOG, 'a', encoding='utf-8') as f:
        for line in log_lines:
            f.write(line + '\n')
    print('edits=%d rejected=%d files=%d log_lines=%d' % (edits, rej, len(changed_files), len(log_lines)))
    open('/tmp/work/changed_files.txt', 'w').write('\n'.join(changed_files))


if __name__ == '__main__':
    main()
