#!/usr/bin/env python3
# -*- coding: utf-8 -*-
"""Emit the spelling deliverables from the candidate list + whatever verdicts exist.

Classes
  error        : a real misspelling (rule-based chars, or a model-confirmed typo)
  orthography  : the only difference is a letter style (ى/ي, أ/إ/آ/ا, ة/ه) — old-print orthography,
                 separated so a mass change is never mixed with real errors
Nothing is written to any book.
"""
import json, os, collections

CAND = '/downloads/zad_spell/candidates.jsonl'
VER = '/downloads/zad_spell/word_verdicts.json'
ERR = '/downloads/spelling_suggestions.tsv'
ORT = '/downloads/spelling_suggestions_orthography.tsv'
REJ = '/downloads/spelling_rejected_by_model.tsv'
MARKS = set('\u064b\u064c\u064d\u064e\u064f\u0650\u0651\u0652\u0670\u0640')


def strip_marks(t):
    return ''.join(c for c in (t or '') if c not in MARKS)


def ortho_only(w, f):
    w, f = strip_marks(w), strip_marks(f)
    if len(w) != len(f):
        return False
    pairs = {('ى', 'ي'), ('ي', 'ى'), ('أ', 'ا'), ('إ', 'ا'), ('آ', 'ا'), ('ة', 'ه'), ('ه', 'ة')}
    seen = False
    for a, b in zip(w, f):
        if a == b:
            continue
        if (a, b) in pairs:
            seen = True
            continue
        return False
    return seen


def main():
    verdicts = json.load(open(VER, encoding='utf-8')) if os.path.exists(VER) else {}
    rows = []
    for line in open(CAND, encoding='utf-8'):
        try:
            c = json.loads(line)
        except Exception:
            continue
        w = c['word']
        v = verdicts.get(w)
        sug = conf = src = None
        if c['rule'] == 'chars':
            sug, conf, src = c['suggestion'] or '', 0.90, 'rule:chars'
        elif c['rule'] == 'exact':
            sug, conf, src = c['suggestion'], 0.90, 'rule:exact-map'
        elif c['rule'] == 'typo':
            if v and v['verdict'] == 'error' and v.get('fix'):
                # حكم موديل واحد مش كفاية: بنكتبه في ملف منفصل لحد ما يتأكد بموديل تاني
                with open('/downloads/spelling_suggestions_model_unconfirmed.tsv', 'a', encoding='utf-8') as mf:
                    mf.write('%s\t%d\t%s\t%s\t%.2f\ttypo\tmodel:%s\n' % (c['book'], c['para'], w, v['fix'], float(v.get('conf') or 0), v.get('provider', '')))
            continue
        if not sug:
            continue
        cls = 'orthography' if ortho_only(w, sug) else 'error'
        rows.append((cls, c['book'], c['para'], w, sug, '%.2f' % conf, c['rule'], src, c['ctx'][:120]))
    rows.sort(key=lambda r: (r[1], int(r[2]), r[3]))
    e = [r for r in rows if r[0] == 'error']
    o = [r for r in rows if r[0] == 'orthography']
    with open(ERR, 'w', encoding='utf-8') as f:
        f.write('book\tpara\tword\tsuggestion\tconfidence\trule\tsource\tcontext\n')
        for r in e:
            f.write('%s\t%d\t%s\t%s\t%s\t%s\t%s\t%s\n' % r[1:])
    with open(ORT, 'w', encoding='utf-8') as f:
        f.write('book\tpara\tword\tsuggestion\tconfidence\trule\tsource\tcontext\n')
        for r in o:
            f.write('%s\t%d\t%s\t%s\t%s\t%s\t%s\t%s\n' % r[1:])
    print('error rows=%d (books=%d, distinct words=%d)' % (len(e), len({r[1] for r in e}), len({r[3] for r in e})))
    print('orthography rows=%d (distinct words=%d)' % (len(o), len({r[3] for r in o})))
    print('model verdicts used=%d of %d' % (sum(1 for v in verdicts.values() if v['verdict'] == 'error'), len(verdicts)))
    print('top error words:', collections.Counter(r[3] for r in e).most_common(10))


if __name__ == '__main__':
    main()
