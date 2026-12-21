#!/usr/bin/env python3
"""بيبني قايمة الإجابات المقبولة لكل سؤال: قسم الـgold + كل قسم في الفهرس عنوانه
نفس عنوان قسم الـgold (نفس الباب في كتاب تاني). الباب الواحد بيتكرر في كتب كتير،
وكلهم إجابة صحيحة للسؤال — فالمطابقة على قسم واحد بتظلم البحث.

المخرج: accept_<set>.tsv  qid / gold_key / title / n_accept / accept_keys
"""
import re
import sys

DIAC = re.compile('[\u064b-\u0652\u0670\u0640]')


def norm(s):
    s = DIAC.sub('', s)
    for a, b in (('أ', 'ا'), ('إ', 'ا'), ('آ', 'ا'), ('ٱ', 'ا'), ('ى', 'ي'), ('ة', 'ه')):
        s = s.replace(a, b)
    s = re.sub(r'ms\d+', '', s)
    s = re.sub(r'[^\w\s]', ' ', s)
    s = re.sub(r'\d+', '', s)
    return re.sub(r'\s+', ' ', s).strip()


def main():
    if len(sys.argv) < 4:
        print('usage: accept_map.py pairs.tsv gold.tsv out.tsv')
        return 2
    pairs, gold, out = sys.argv[1], sys.argv[2], sys.argv[3]
    titles = {}
    for line in open(pairs, encoding='utf-8'):
        p = line.rstrip('\n').split('\t')
        if len(p) >= 4:
            titles[p[0] + '#' + p[2]] = p[3]
    by = {}
    for k, t in titles.items():
        by.setdefault(norm(t), []).append(k)
    rows = []
    for line in open(gold, encoding='utf-8'):
        p = line.rstrip('\n').split('\t')
        if not p or not p[0].strip() or p[0].lower() in ('question', 'سؤال'):
            continue
        rows.append((p[0], p[1].strip() + '#' + p[2].strip()))
    with open(out, 'w', encoding='utf-8') as w:
        w.write('qid\tgold_key\ttitle\tn_accept\taccept_keys\n')
        for i, (q, key) in enumerate(rows, 1):
            t = ' '.join(titles.get(key, '').split())
            nt = norm(t)
            alts = [k for k in by.get(nt, []) if k != key]
            if len(t) < 8 or len(alts) > 40:
                alts = []
            w.write('%d\t%s\t%s\t%d\t%s\n' % (i, key, t[:80], len(alts) + 1, ';'.join([key] + alts)))
    print('ACCEPT %s rows=%d' % (out, len(rows)))
    return 0


if __name__ == '__main__':
    sys.exit(main())
