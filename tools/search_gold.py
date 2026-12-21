#!/usr/bin/env python3
# © زاد المسلم · 2026
"""قياس البحث على gold — top-1/top-3/top-10/p50/p95 + قايمة الفشل + rc.

مدخل gold (تاب سباريتد، أول سطر عناوين):
  question <TAB> expected_book_key <TAB> expected_section_id

بيقيس من **مسار الشاشة** (`LibFastRoute` → `LibFastRows`، نفس اللي `CorpusSearchIndex` بينادي عليه)،
مش من محرك تاني. ولو السؤال إجابته المتوقعة **مش موجودة في الفهرس أصلًا**، بيتحسب **gold غلط** ويفشل
التشغيل — لأن رقم على سؤال مش موجود في الكوربس مش رقم.

الاستخدام:
  python3 tools/search_gold.py --tree . --index oi_search.idx --gold gold.tsv [--corpus docs.tsv] [--pairs pairs.tsv]
"""
import argparse
import os
import statistics
import subprocess
import sys
import tempfile

KOTLINC = os.environ.get('KOTLINC') or 'kotlinc'


def read_gold(path):
    rows = []
    for line in open(path, encoding='utf-8'):
        if not line.strip() or line.startswith('#'):
            continue
        a = line.rstrip('\n').split('\t')
        if a[0].strip().lower() in ('question', 'سؤال'):
            continue
        if len(a) < 3:
            continue
        # العمود التالت ممكن يكون رقم قسم، أو `book:section` (زي gold v7) — بنفكّه لنفس الشكل.
        sec = a[2].strip()
        book = a[1].strip()
        if ':' in sec:
            bk, _, n = sec.partition(':')
            if not book:
                book = bk.strip()
            sec = n.strip()
        rows.append((a[0].strip(), book, sec))
    return rows


def corpus_index(path):
    """key#section -> عنوان القسم (من docs.tsv) — للتحقق من الـgold ولتفسير الفشل."""
    out = {}
    if not path or not os.path.isfile(path):
        return out
    for line in open(path, encoding='utf-8'):
        a = line.split('\t')
        if len(a) >= 4:
            out[a[0] + '#' + a[2]] = a[3]
    return out


def norm(s):
    """تطبيع خفيف للتشخيص بس (مش محرك البحث): تشكيل وألف/همزة/تاء مربوطة."""
    s = ''.join(ch for ch in s if not ('\u064b' <= ch <= '\u0652' or ch == '\u0670'))
    for a, b in (('أ', 'ا'), ('إ', 'ا'), ('آ', 'ا'), ('ٱ', 'ا'), ('ى', 'ي'), ('ة', 'ه')):
        s = s.replace(a, b)
    return s


def in_title(question, title):
    """هل إجابة السؤال في عنوان القسم نفسه؟ (يقيس سهولة الـgold، مش أداء البحث)"""
    qw = [w for w in norm(question).split() if len(w) > 2]
    if not qw:
        return False
    tw = norm(title)
    hit = sum(1 for w in qw if w in tw)
    return hit >= 2 and hit * 2 >= len(qw)


def main():
    ap = argparse.ArgumentParser()
    ap.add_argument('--tree', default=os.path.dirname(os.path.dirname(os.path.abspath(__file__))))
    ap.add_argument('--index', required=True)
    ap.add_argument('--gold', required=True)
    ap.add_argument('--corpus', default=None, help='docs.tsv للتحقق إن إجابة السؤال موجودة في الفهرس')
    ap.add_argument('--pairs', default=None)
    ap.add_argument('--kotlinc', default=None)
    ap.add_argument('--limit', type=int, default=10)
    ap.add_argument('--dump', default=None,
                    help='اكتب توب-N لكل سؤال (مفتاح + عنوان) في الملف ده — ده أساس المعيار الرسمي')
    ap.add_argument('--openable', default=None,
                    help='zsi_keys.tsv — الأسئلة اللي إجابتها في كتاب مش قابل للفتح بتتشال وتتعدّ')
    a = ap.parse_args()

    tree = os.path.abspath(a.tree)
    gold = read_gold(a.gold)
    dropped = []
    if a.openable:
        ok_books = set()
        for line in open(a.openable, encoding='utf-8'):
            if line.startswith('#') or not line.strip():
                continue
            f = line.rstrip('\n').split('\t')
            if len(f) >= 2 and f[1].strip():
                ok_books.add(f[0].strip())
        keep = []
        for row in gold:
            (keep if row[1] in ok_books else dropped).append(row)
        gold = keep
    if not gold:
        print('FAIL مفيش أسئلة قابلة للقياس في ' + a.gold + (' (كلها في كتب مش قابلة للفتح)' if a.openable else ''))
        return 2
    corpus = corpus_index(a.corpus)
    have = set(corpus)

    with tempfile.TemporaryDirectory() as tmp:
        # الملف اللي بيتقاس هو الـgold بعد الاستبعاد — عشان الأرقام تخص نفس المجموعة.
        gold_for_run = os.path.join(tmp, 'gold_kept.tsv')
        if True:
            gold_for_run = os.path.join(tmp, 'gold_kept.tsv')
            with open(gold_for_run, 'w', encoding='utf-8') as w:
                w.write('question\texpected_book_key\texpected_section_id\n')
                for q, bk, sec in gold:
                    w.write(q + '\t' + bk + '\t' + sec + '\n')
        classes = os.path.join(tmp, 'classes')
        src = [os.path.join(tree, 'core/src/main/kotlin/zadcore', f) for f in
               ('SearchNorm.kt', 'SearchIndex.kt', 'SearchEngine.kt', 'LibFast.kt', 'LibFastRoute.kt',
                'LibFastRows.kt', 'LibSearch.kt', 'ZsiDocs.kt', 'ReadFail.kt')]
        src.append(os.path.join(tree, 'tools/SearchGold.kt'))
        kc = a.kotlinc or KOTLINC
        r = subprocess.run([kc, '-nowarn', '-d', classes] + src, capture_output=True, text=True)
        if r.returncode != 0:
            print('FAIL kompile: ' + (r.stderr or r.stdout)[-1200:])
            return 2
        stdlib = os.path.join(os.path.dirname(os.path.dirname(os.path.abspath(kc))), 'lib', 'kotlin-stdlib.jar')
        cp = classes + (os.pathsep + stdlib if os.path.exists(stdlib) else '')
        cmd = ['java', '-Xmx2g', '-Dfile.encoding=UTF-8', '-cp', cp,
               'SearchGoldKt', '--index', a.index, '--gold', gold_for_run, '--limit', str(a.limit)]
        if a.pairs:
            cmd += ['--pairs', a.pairs]
        run = subprocess.run(cmd, capture_output=True, text=True)
        if run.returncode != 0:
            print('FAIL run: ' + (run.stderr or run.stdout)[-1200:])
            return 2
        out = run.stdout

    lines = [l for l in out.splitlines() if l.startswith('Q\t')]
    opens = {}
    for l in out.splitlines():
        if l.startswith('O\t'):
            p = l.split('\t')
            opens[p[1]] = (int(p[2]), int(p[3]))
    dfs = {}
    for l in out.splitlines():
        if l.startswith('T\t'):
            p = l.split('\t')
            dfs[p[1]] = [(x.split('=')[0], int(x.split('=')[1])) for x in p[2].split(',') if '=' in x]
    head = [l for l in out.splitlines() if l.startswith('INDEX ')]
    if head:
        print(head[0])
    if len(lines) != len(gold):
        print('FAIL عدد النتايج %d مش %d' % (len(lines), len(gold)))
        return 2

    t1 = t3 = t10 = 0
    b1 = b3 = b10 = 0
    times = []
    misses = []
    not_in_index = []
    slow = 0
    for (q, want, sec), line in zip(gold, lines):
        p = line.split('\t')
        ms = int(p[2]); source = p[3]; ids = p[4].split(',') if len(p) > 4 and p[4] else []
        times.append(ms)
        if source != 'index':
            slow += 1
        target = want + '#' + sec
        if have and target not in have:
            not_in_index.append((p[1], target))
        if ids[:1] == [target]:
            t1 += 1
        if target in ids[:3]:
            t3 += 1
        if target in ids[:10]:
            t10 += 1
        # مطابقة على مستوى الكتاب: هل الكتاب الصح موجود في توب-١٠؟ (آلي، مش محتاج عين)
        got_books = [k.split('#')[0] for k in ids]
        if got_books[:1] == [want]:
            b1 += 1
        if want in got_books[:3]:
            b3 += 1
        if want in got_books[:10]:
            b10 += 1
        else:
            misses.append((p[1], target, ids[:3], ids[:10], dfs.get(p[1], []), q))

    if a.dump:
        with open(a.dump, 'w', encoding='utf-8') as w:
            for (q, want, sec), line in zip(gold, lines):
                p = line.split('\t')
                ids = p[4].split(',') if len(p) > 4 and p[4] else []
                w.write('Q%s\t%s\twant=%s#%s\n' % (p[1], q, want, sec))
                for i, k in enumerate(ids[:a.limit], 1):
                    w.write('   %d) %s | %s\n' % (i, k, ' '.join(corpus.get(k, '').split())[:90]))
    n = len(gold)
    s = sorted(times)
    p50 = statistics.median(times) if times else 0
    p95 = s[min(len(s) - 1, int(len(s) * 0.95))]
    print('GOLD n=%d top1=%d top3=%d top10=%d p50=%dms p95=%dms slow_path=%d' % (n, t1, t3, t10, p50, p95, slow))
    print('BOOK n=%d top1=%d top3=%d top10=%d (الكتاب الصح في التوب-١٠، مش القسم)' % (n, b1, b3, b10))
    if dropped:
        print('DROPPED %d سؤال إجابته في كتاب مش قابل للفتح (مش بيتقاس)' % len(dropped))
    if opens:
        tgt = [v[0] for v in opens.values() if v[0] >= 0]
        top = [v[1] for v in opens.values() if v[1] >= 0]
        if tgt:
            print('OPEN-target %d/%d (قسم الإجابة اتفتح)' % (sum(tgt), len(tgt)))
        if top:
            print('OPEN-top1 %d/%d (أول نتيجة اتفتحت)' % (sum(top), len(top)))
    if corpus:
        easy = [qid for (qid, want, got, top10, qdf, q) in [(p[1], want + '#' + sec, None, None, None, q)
                                                            for (q, want, sec) in gold]
                if in_title(q, corpus.get(want + '#' + sec, ''))]
        print('GOLD-EASY %d سؤال إجابته في عنوان القسم نفسه (من %d)' % (len(easy), n))
    for qid, want, got, top10, qdf, q in misses:
        print('MISS q%s want=%s got=%s' % (qid, want, ','.join(got)))
    if misses:
        print('FAILURE-BREAKDOWN')
        no_term = wrong_book = right_book = near = 0
        for qid, want, got, top10, qdf, q in misses:
            wb = want.split('#')[0]
            if any(d.split('#')[0] == wb for d in top10):
                right_book += 1
                near += 1
            else:
                wrong_book += 1
            if any(df == 0 for _, df in qdf):
                no_term += 1
        print('  no-term-in-index=%d (كلمة من السؤال مش في الفهرس)' % no_term)
        print('  right-book-wrong-section=%d (الكتاب صح، القسم مش في التوب-١٠)' % right_book)
        print('  wrong-book=%d (مفيش قسم من الكتاب الصح في التوب-١٠)' % wrong_book)
        print('  (المجموع %d سؤال فاشل)' % len(misses))
    if not_in_index:
        for qid, want in not_in_index:
            print('GOLD-ERROR q%s إجابته المتوقعة %s مش في الفهرس' % (qid, want))
        print('FAIL %d سؤال إجابته مش في الفهرس — الـgold محتاج تصحيح' % len(not_in_index))
        return 1
    return 0


if __name__ == '__main__':
    sys.exit(main())
