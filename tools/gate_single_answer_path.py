#!/usr/bin/env python3
# © زاد المسلم · 2026
"""بوابة **باب واحد للجواب**: مفيش شاشة تفتح الفهرس أو تجيب جواب من غير `Answers`/`AnswerEngine`.

السبب (٢١ ديسمبر ٢٠٢٦): كان فيه ٥ مداخل — `AnswerScreen` بتنادي `CorpusSearchIndex.search`،
و`LibTextSearch` و`UnifiedSearchScreen` و`IdeasBatch2` و`MainActivity` كمان. طول ما فيه أكتر من
مدخل، فيه أكتر من جواب، والمستخدم بيشوف اتنين ويفتكرهم حقيقة واحدة.

القاعدة: أي نداء لـ`CorpusSearchIndex.search(` أو `BookSearch.search(` أو `LibFastRoute.search(`
أو `AnswerEngine.ask(` مسموح **بس** جوه `Answers.kt`. أي ملف تاني = FAIL.

الكاناري (`--canary`) بيحط مخالفة مصطنعة ويتأكد إن البوابة بترمي — بوابة ما بتفشلش على عيب
مزروع مش بوابة.

  python3 tools/gate_single_answer_path.py --tree .
  python3 tools/gate_single_answer_path.py --tree . --canary
"""
import argparse, os, re, sys

ALLOWED = {'Answers.kt', 'CorpusSearchIndex.kt'}
CALLS = re.compile(r'\b(CorpusSearchIndex\.search|BookSearch\.search|LibFastRoute\.search|AnswerEngine\.ask)\s*\(')
# الشاشات بس: `core` هو المحرك نفسه، و`CorpusSearchIndex` هو مالك الفهرس — مش أبواب تانية.
ROOTS = [os.path.join('app', 'src', 'main', 'java')]

def scan(tree, extra=None):
    hits = []
    files = []
    for root in ROOTS:
        base = os.path.join(tree, root)
        for dirpath, _, names in os.walk(base):
            for n in names:
                if n.endswith('.kt'):
                    files.append(os.path.join(dirpath, n))
    if extra:
        files.append(extra)
    for f in files:
        if os.path.basename(f) in ALLOWED:
            continue
        try:
            for i, line in enumerate(open(f, encoding='utf-8'), 1):
                if line.lstrip().startswith('//') or line.lstrip().startswith('*'):
                    continue
                if CALLS.search(line):
                    hits.append((f, i, line.strip()[:120]))
        except UnicodeDecodeError:
            continue
    return hits

def main():
    ap = argparse.ArgumentParser()
    ap.add_argument('--tree', default='.')
    ap.add_argument('--canary', action='store_true')
    a = ap.parse_args()
    if a.canary:
        tmp = os.path.join(a.tree, 'app/src/main/java/com/zadmuslim/app2/CanarySinglePath.kt')
        os.makedirs(os.path.dirname(tmp), exist_ok=True)
        open(tmp, 'w', encoding='utf-8').write(
            'package com.zadmuslim.app2\n'
            'object CanarySinglePath {\n'
            '    fun bad(q: String) = CorpusSearchIndex.search(q)\n'
            '}\n')
        try:
            hits = scan(a.tree)
            if not hits:
                print('CANARY FAILED: البوابة ما شافتش المخالفة المزروعة')
                sys.exit(1)
            print('canary: البوابة شافت المخالفة (سطر %d) — PASS' % hits[0][1])
            sys.exit(0)
        finally:
            os.remove(tmp)
    hits = scan(a.tree)
    if hits:
        for f, i, l in hits:
            print('FAIL %s:%d  %s' % (f, i, l))
        print('single-answer-path: FAIL (%d نداء بره Answers.kt)' % len(hits))
        sys.exit(1)
    print('single-answer-path: PASS — كل نداءات الجواب والفهرس من Answers.kt')

if __name__ == '__main__':
    main()
