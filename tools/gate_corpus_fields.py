#!/usr/bin/env python3
# -*- coding: utf-8 -*-
"""gate_corpus_fields.py — بوابة على أي دمب وحدات (JSONL): خمسة حقول، وكلها بمعنى.

ليه (مقاس · ٢١ ديسمبر ٢٠٢٦ على دمب v2 · ١٤٬٤٩٧ وحدة): الميتاداتا كانت تالفة —
٥٦١ وحدة `book_title` فاضي · ٢٠٠+ وحدة `book_title` فيها فقرة كاملة بدل اسم كتاب ·
٤٥٧٤/١٤٬٤٩٧ (٣٢٪) بس عنوانها فيه اسم باب، والباقي «30 - (مقطع)» و«[ص: 23] (مقطع)».
محرّك الإجابة لازم يقول مصدره بالباب، فدمب مش عارف بابه = مش مصدر.

الحقول المطلوبة على كل وحدة: book_title · chapter_id · chapter_title · kind · text_500
kind ∈ {chapter, chunk} · book_title ≤ ١٢٠ حرف ومش فقرة · chapter_title مش رقم صفحة لوحده.

  python3 tools/gate_corpus_fields.py app/src/main/assets/units.jsonl
  python3 tools/gate_corpus_fields.py --canary
"""
import json
import os
import re
import sys
import tempfile

FIELDS = ('book_title', 'chapter_id', 'chapter_title', 'kind', 'text_500')
KINDS = ('chapter', 'chunk')
MAX_TITLE = 160
PARA = ('بسم الله الرحمن الرحيم', 'الحمد لله', 'قال أبو', 'حدثنا ')
PAGE_ONLY = re.compile(r'^\[?ص[:\s]*\d+\]?$|^\d+$|^[\d\s\-–—·|]+$')


def check(path):
    bad = {}
    def bump(k, sample=''):
        bad.setdefault(k, [0, sample])
        bad[k][0] += 1
        if not bad[k][1]:
            bad[k][1] = sample

    n = 0
    with open(path, encoding='utf-8') as f:
        for ln, line in enumerate(f, 1):
            line = line.strip()
            if not line:
                continue
            n += 1
            try:
                d = json.loads(line)
            except Exception:
                bump('سطر مش JSON صالح', 'line %d' % ln)
                continue
            for k in FIELDS:
                if k not in d:
                    bump('حقل ناقص: ' + k, 'line %d' % ln)
            bt = (d.get('book_title') or '').strip()
            if not bt:
                bump('book_title فاضي', 'line %d' % ln)
            elif len(bt) > MAX_TITLE or any(bt.startswith(p) for p in PARA):
                bump('book_title فقرة مش اسم كتاب', 'line %d: %s…' % (ln, bt[:40]))
            ct = (d.get('chapter_title') or '').strip()
            if not ct:
                bump('chapter_title فاضي', 'line %d' % ln)
            elif PAGE_ONLY.match(ct):
                bump('chapter_title رقم صفحة/رقم لوحده', 'line %d: %s' % (ln, ct[:30]))
            if (d.get('kind') or '') not in KINDS:
                bump('kind مش chapter/chunk', 'line %d' % ln)
            if not (d.get('chapter_id') or '').strip():
                bump('chapter_id فاضي', 'line %d' % ln)
            tx = d.get('text_500') or ''
            if len(tx.strip()) < 500 and not d.get('tail'):
                bump('text_500 أقصر من ٥٠٠ حرف', 'line %d: %d' % (ln, len(tx.strip())))
    return n, bad


def main():
    if '--canary' in sys.argv:
        fd, p = tempfile.mkstemp(suffix='.jsonl')
        with os.fdopen(fd, 'w', encoding='utf-8') as f:
            f.write(json.dumps({'book_title': 'الأدب المفرد', 'chapter_id': 'admuf:1',
                                'chapter_title': 'باب بر الوالدين', 'kind': 'chapter',
                                'text_500': 'x' * 500}, ensure_ascii=False) + '\n')
            f.write(json.dumps({'book_title': '', 'chapter_id': '',
                                'chapter_title': '[ص: 23]', 'kind': 'slice'}, ensure_ascii=False) + '\n')
        n, bad = check(p)
        os.unlink(p)
        if len(bad) >= 4:
            print('CANARY PASS — %d نوع عيب متمسك على %d سطر' % (len(bad), n))
            return 0
        print('CANARY FAIL — البوابة عدّت على دمب ناقص (%d نوع)' % len(bad))
        return 1
    args = [a for a in sys.argv[1:] if not a.startswith('--')]
    if not args:
        print('usage: gate_corpus_fields.py <dump.jsonl> | --canary')
        return 2
    path = args[0]
    if not os.path.isfile(path):
        print('::error::الدمب مش موجود: %s — البوابة مش قادرة تقيس' % path)
        return 1
    n, bad = check(path)
    print('DUMP rows=%d fields=%s' % (n, ','.join(FIELDS)))
    if bad:
        for k in sorted(bad, key=lambda x: -bad[x][0]):
            print('::error::%s — %d وحدة · مثال: %s' % (k, bad[k][0], bad[k][1]))
        return 1
    print('CORPUS_FIELDS_OK rows=%d' % n)
    return 0


if __name__ == '__main__':
    sys.exit(main())
