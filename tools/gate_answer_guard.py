#!/usr/bin/env python3
# © زاد المسلم · 2026
"""بوابة الحمايّة: التطبيق **ما يجبش على سؤال مش في المكتبة**.

السبب (مقيس ٢١ ديسمبر ٢٠٢٦): قبل شرط الجواب، «إيه سعر الدولار النهاردة؟» رجّع ترجمة
«سعر بن سوادة»، و«حكم التأمين الصحي» رجّع حديث في الإسناد. تطبيق ديني بيخمّن = كارثة.

البوابة بتشغّل `tools/AnswerBench.kt` (نفس `zadcore.AnswerEngine` اللي الشاشة بتنادي عليه) على:
  · `tools/answer_gold_noanswer.tsv` — ١٠ أسئلة **مش في المكتبة** ⇒ كلهم لازم «مفيش نص».
  · `tools/answer_gold_fiqh.tsv`     — ٣٤ سؤال فقهي جوابهم موجود ⇒ على الأقل ٣٢ لازم ياخدوا جواب.

الاستخدام:
  python3 tools/gate_answer_guard.py --index build/oi_search.idx --docs build/docs.tsv \
      --offsets build/offsets.tsv --kotlinc "$(which kotlinc)" [--cats app/src/main/assets/oi_books.json]
"""
import argparse, json, os, subprocess, sys, tempfile

def cats_file(books, out):
    d = json.load(open(books, encoding='utf-8'))
    with open(out, 'w', encoding='utf-8') as o:
        for b in d.get('books', []):
            if b.get('cat'):
                o.write('%s\t%s\n' % (b['key'], b['cat']))

def build_bench(tree, kotlinc, work):
    cls = os.path.join(work, 'classes'); os.makedirs(cls, exist_ok=True)
    srcs = [os.path.join(tree, 'core/src/main/kotlin/zadcore', f) for f in
            ('AnswerEngine.kt', 'SearchNorm.kt', 'SearchIndex.kt', 'SearchEngine.kt', 'LibFastRows.kt',
             'LibFastRoute.kt', 'LibSearch.kt', 'LibFast.kt', 'ReadFail.kt')]
    srcs.append(os.path.join(tree, 'tools/AnswerBench.kt'))
    missing = [s for s in srcs if not os.path.exists(s)]
    if missing:
        sys.exit('مصدر ناقص: %s' % missing)
    r = subprocess.run([kotlinc, '-nowarn', '-d', cls] + srcs, capture_output=True, text=True)
    if r.returncode != 0:
        sys.exit('فشل ترجمة الهارنس:\n' + (r.stderr or r.stdout)[-2000:])
    stdlib = os.path.join(os.path.dirname(os.path.dirname(os.path.abspath(kotlinc))), 'lib', 'kotlin-stdlib.jar')
    return cls + (os.pathsep + stdlib if os.path.exists(stdlib) else '')

def run(cp, tree, index, docs, offsets, gold, cats):
    r = subprocess.run([os.environ.get('JAVA', 'java'), '-Xmx700m', '-Dfile.encoding=UTF-8', '-cp', cp,
                        'AnswerBenchKt', '--index', index, '--gold', gold, '--offsets', offsets,
                        '--docs', docs, '--cats', cats], capture_output=True, text=True)
    if r.returncode != 0:
        sys.exit('فشل الهارنس:\n' + (r.stderr or r.stdout)[-2000:])
    return r.stdout

def main():
    ap = argparse.ArgumentParser()
    ap.add_argument('--tree', default=os.path.dirname(os.path.dirname(os.path.abspath(__file__))))
    ap.add_argument('--index', required=True)
    ap.add_argument('--docs', required=True)
    ap.add_argument('--offsets', required=True)
    ap.add_argument('--kotlinc', default=os.environ.get('KOTLINC') or 'kotlinc')
    ap.add_argument('--cats', default=None)
    a = ap.parse_args()
    work = tempfile.mkdtemp(prefix='answer_guard_')
    cats = a.cats
    if cats is None:
        cats = os.path.join(work, 'cats.tsv')
        cats_file(os.path.join(a.tree, 'app/src/main/assets/oi_books.json'), cats)
    cp = build_bench(a.tree, a.kotlinc, work)
    bad = 0
    # ١) اللي مش في المكتبة: صفر جواب مسموح
    out = run(cp, a.tree, a.index, a.docs, a.offsets, os.path.join(a.tree, 'tools/answer_gold_noanswer.tsv'), cats)
    for line in out.splitlines():
        if not line.startswith('Q\t'):
            continue
        c = line.split('\t')
        if c[2] != 'NO_TEXT':
            print('FAIL no-answer سؤال %s رجّع %s — %s' % (c[1], c[2], c[6] if len(c) > 6 else ''))
            bad += 1
    # ٢) اللي في المكتبة: ٣٢ من ٣٤ على الأقل
    out = run(cp, a.tree, a.index, a.docs, a.offsets, os.path.join(a.tree, 'tools/answer_gold_fiqh.tsv'), cats)
    answered = sum(1 for l in out.splitlines() if l.startswith('Q\t') and l.split('\t')[2] == 'ANSWER')
    total = sum(1 for l in out.splitlines() if l.startswith('Q\t'))
    if answered < 32:
        print('FAIL answers %d/%d < 32' % (answered, total))
        bad += 1
    print('answer-guard: no-answer ok · answers %d/%d · %s' % (answered, total, 'FAIL' if bad else 'PASS'))
    sys.exit(1 if bad else 0)

if __name__ == '__main__':
    main()
