#!/usr/bin/env python3
"""بيعدّ على الدامب: كام سؤال فيه إجابة مقبولة في أول نتيجة / في التوب-١٠."""
import sys


def main():
    if len(sys.argv) < 3:
        print('usage: score_accept.py dump.txt accept.tsv')
        return 2
    accept = {}
    for line in open(sys.argv[2], encoding='utf-8'):
        p = line.rstrip('\n').split('\t')
        if p and p[0].isdigit():
            accept[int(p[0])] = set(p[4].split(';'))
    qs = []
    for line in open(sys.argv[1], encoding='utf-8'):
        if line.startswith('Q'):
            p = line.rstrip('\n').split('\t')
            qs.append((int(p[0][1:]), []))
        elif line.strip() and line.strip()[0].isdigit():
            qs[-1][1].append(line.split('|')[0].split(')')[-1].strip())
    t1 = t10 = 0
    for qid, keys in qs:
        acc = accept.get(qid, set())
        t1 += 1 if acc & set(keys[:1]) else 0
        t10 += 1 if acc & set(keys[:10]) else 0
    print('ACCEPT n=%d top1=%d top10=%d' % (len(qs), t1, t10))
    return 0


if __name__ == '__main__':
    sys.exit(main())
