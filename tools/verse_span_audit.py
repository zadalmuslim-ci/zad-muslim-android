#!/usr/bin/env python3
# -*- coding: utf-8 -*-
"""تدقيق محتوى أقواس الآيات: هل اللي جوّه ﴿…﴾ قرآن؟

قاعدة الهيكل: إزالة التشكيل والضبط والتطويل، ثم الحروف الضعيفة (ا و ي ى ء أ إ آ ٱ ؤ ئ).

ثلاث درجات لكل قوس:
  OK   : هيكل اللي جوّه موجود حرفيًا في هيكل حروف المصحف.
  WARN : مش حرفي، لكن كلماته موجودة في المصحف بالترتيب (اقتباس مبتور) أو التشابه ≥ 0.75
         (فرق رسم). تنويع من المصدر: يتسجل ولا يوقف البناء.
  FAIL : كلام مش من المصحف بأي شكل (شرح مفسر). يوقف البناء.

الاستعمال:
  python3 tools/verse_span_audit.py <targets...> --quran <quran.js> [--tsv out.tsv] [--json]
كود الخروج: ١ لو فيه FAIL · ٠ لو مفيش (حتى لو فيه WARN).
"""
import difflib, io, json, os, re, sys, unicodedata

HAR = re.compile('[\u064B-\u0652\u0670\u0653-\u0655\u06D6-\u06ED]')
WEAK = set('اوىيءأإآٱؤئ')
SPAN = re.compile('\ufd3f([^\ufd3e]*)\ufd3e')


def skel(u):
    u = HAR.sub('', unicodedata.normalize('NFC', u))
    u = re.sub('\u0640', '', u)
    u = re.sub('[^\u0621-\u063A\u0641-\u064A\u0671-\u06D3]', '', u)
    return ''.join(ch for ch in u if ch not in WEAK)


def words(u):
    return [skel(w) for w in re.split(r'[^\w\u0600-\u06FF]+', u) if skel(w)]


def subsequence(ws, Q):
    pos = 0
    for w in ws:
        i = Q.find(w, pos)
        if i < 0:
            return False
        pos = i + len(w)
    return True


def best_similarity(q, Q):
    if len(q) < 8:
        return 0.0
    best = 0.0
    start = 0
    for _ in range(4):
        i = Q.find(q[:6], start)
        if i < 0:
            break
        w = Q[max(0, i - 15):i + len(q) + 15]
        best = max(best, difflib.SequenceMatcher(None, q, w, autojunk=False).ratio())
        start = i + 1
    return best


def classify(span, Q, SRC=None):
    q = skel(span)
    if not q:
        return None
    if SRC is not None and q in SRC:
        return 'OK'          # نص المصدر نفسه جوّه قوس — الحقيقة الأرضية
    if q in Q:
        return 'OK'
    ws = words(span)
    if subsequence(ws, Q):
        return 'WARN'
    if ws and sum(1 for w in ws if w in Q) >= 0.7 * len(ws):
        return 'WARN'
    if best_similarity(q, Q) >= 0.75:
        return 'WARN'
    return 'FAIL'


def load_quran(path):
    t = io.open(path, encoding='utf-8').read()
    s = t[t.find('DB.quran=') + len('DB.quran='):]
    surahs, _ = json.JSONDecoder().raw_decode(s)
    return skel(' '.join(v for su in surahs for v in su['v']))


def load_source_braces(path):
    """هيكل حروف كل اللي جوّه { } في المصدر، متصل."""
    t = io.open(path, encoding='utf-8', errors='replace').read()
    parts = re.findall('\\{([^}]*)\\}', t)
    return skel(' '.join(parts))


def files_of(targets):
    out = []
    for t in targets:
        if os.path.isdir(t):
            for dp, dn, fn in os.walk(t):
                dn[:] = [d for d in dn if d not in ('build', '.git')]
                out += [os.path.join(dp, f) for f in fn if f.endswith(('.js', '.json'))]
        else:
            out.append(t)
    return sorted(set(out))


def main(argv):
    quran_path = tsv = None
    if '--quran' in argv:
        quran_path = argv[argv.index('--quran') + 1]
    if '--tsv' in argv:
        tsv = argv[argv.index('--tsv') + 1]
    src_path = argv[argv.index('--source') + 1] if '--source' in argv else None
    skip = {'--quran', quran_path, '--tsv', tsv, '--json', '--source', src_path}
    targets = [a for a in argv if a not in skip and not a.startswith('--')] or ['.']
    if not quran_path:
        print('لازم --quran <quran.js>')
        return 2
    Q = load_quran(quran_path)
    SRC = load_source_braces(src_path) if src_path else None
    rows, total, fails, warns = [], 0, 0, 0
    for p in files_of(targets):
        try:
            txt = io.open(p, encoding='utf-8', errors='replace').read()
        except OSError:
            continue
        spans = SPAN.findall(txt)
        if not spans:
            continue
        f = w = 0
        for s in spans:
            c = classify(s, Q, SRC)
            if c is None:
                continue
            total += 1
            if c == 'FAIL':
                f += 1
                rows.append({'class': 'FAIL', 'file': p, 'span': s.replace('\n', ' ')[:300]})
            elif c == 'WARN':
                w += 1
                rows.append({'class': 'WARN', 'file': p, 'span': s.replace('\n', ' ')[:300]})
        fails += f
        warns += w
        print('  %s · أقواس %d · FAIL %d · WARN %d' % (p, len(spans), f, w))
    print('# إجمالي %d قوس · FAIL (كلام مش قرآني) %d = %.2f%% · WARN (اقتباس مبتور/فرق رسم) %d'
          % (total, fails, 100.0 * fails / max(1, total), warns))
    if tsv:
        with io.open(tsv, 'w', encoding='utf-8') as fh:
            fh.write('class\tfile\tspan\n')
            for r in rows:
                fh.write('%s\t%s\t%s\n' % (r['class'], r['file'], r['span']))
        print('# الجدول: %s' % tsv)
    if '--json' in argv:
        print(json.dumps({'spans': total, 'fail': fails, 'warn': warns, 'rows': rows[:200]}, ensure_ascii=False))
    return 1 if fails else 0


if __name__ == '__main__':
    sys.exit(main(sys.argv[1:]))
