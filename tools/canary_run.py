#!/usr/bin/env python3
"""canary_run.py — حقن أعطال حقيقية وتشغيل التست المقابل.

الفكرة: لكل ملف تست، نلاقي ملف الإنتاج اللي بيغطيه، ونحقن عطل واحد في دالة
**التست بيناديها فعلاً**، ونشغّل التست. التست اللي بيفضل أخضر والعطل جوّه
ما بيمسكش العطل.

الاستخدام:
  python3 tools/canary_run.py --shard 0 --shards 8 --mutations 3 --out canary-0.tsv

ملاحظة على التكلفة: كل عطل = تشغيل Gradle كامل للـtask ده (دقيقة إلى دقيقتين).
لذلك الشغل مقسّم شرائح، والنتيجة بتتكتب سطرًا بسطر عشان أي قطع ما يضيّعش الشغل.

المخرج: TSV بالأعمدة
  file · target · injected_defects · caught · verdict · per_defect
والحكم من ٣ حالات بس: مسك كل الأعطال · مسك بعضهم · مسك صفر.
"""
import argparse, csv, os, re, shutil, subprocess, sys, tempfile, time

ROOTS = ['app/src/main/java', 'app/src/main/kotlin', 'core/src/main/kotlin', 'zpk/src/main']
TESTS = 'app/src/test'

MUTS = [
    (re.compile(r'(?<![<>=!])\s>=\s'), ' > '),
    (re.compile(r'(?<![<>=!])\s<=\s'), ' < '),
    (re.compile(r'(?<![<>=!])\s>\s'), ' >= '),
    (re.compile(r'(?<![<>=!])\s<\s'), ' <= '),
    (re.compile(r'\+ 1\b'), '+ 2'),
    (re.compile(r'- 1\b'), '- 2'),
    (re.compile(r'\breturn true\b'), 'return false'),
    (re.compile(r'\breturn false\b'), 'return true'),
]


def kt_files(root):
    for dp, dn, fn in os.walk(root):
        for f in fn:
            if f.endswith('.kt'):
                yield os.path.join(dp, f)


def functions(text):
    """(name, start, end) لأي دالة جسمها بين قوسين."""
    out = []
    for m in re.finditer(r'\bfun\s+(?:<[^>]*>\s*)?(?:[\w.<>?]+\.)?(\w+)\s*\(', text):
        i = m.end(); depth = 1
        while i < len(text) and depth:
            depth += {'(': 1, ')': -1}.get(text[i], 0); i += 1
        while i < len(text) and text[i] in ' \t\r\n:':
            i += 1
        if i < len(text) and text[i] == '{':
            j = i; d = 0
            while j < len(text):
                d += {'{': 1, '}': -1}.get(text[j], 0)
                if d == 0:
                    break
                j += 1
            out.append((m.group(1), i, j + 1))
    return out


def pick_mutations(src, test_txt, want):
    fns = functions(src)
    called = [s for (n, a, b) in fns if re.search(r'\b' + re.escape(n) + r'\s*\(', test_txt)
              for s in [(a, b)]]
    spans = called or [(a, b) for (_, a, b) in fns] or [(0, len(src))]
    picked = []
    for pat, rep in MUTS:
        if len(picked) >= want:
            break
        for (a, b) in spans:
            m = pat.search(src[a:b])
            if m:
                picked.append((a + m.start(), a + m.end(), m.group(0).strip(), rep.strip()))
                break
    return picked


def target_for(test_path, prod_by_name):
    txt = open(test_path, encoding='utf-8').read()
    best, score = None, 0
    for name, path in prod_by_name.items():
        c = len(re.findall(r'\b' + re.escape(name) + r'\b', txt))
        if c > score:
            best, score = path, c
    return best


def gradle_test(cls, workdir):
    r = subprocess.run(['./gradlew', '--no-daemon', '-q', ':app:testDebugUnitTest',
                        '--tests', cls], cwd=workdir, capture_output=True, text=True, timeout=1800)
    return r.returncode == 0, (r.stdout or '')[-500:]


def progress(i, total, name, k, t0):
    """سطر تقدّم لكل حالة — بـflush.

    2026-12-14 (مقاس · رن 49237811149): الخطوة طبعَت سطر واحد («شريحة 0/8: 58 ملف من 457»)
    وبعدها ٢٠.٦ دقيقة صمت، والـJVMs شغالة. الشغل الحقيقي والتيبّس شكلهم واحد من برّه.
    """
    print('[%d/%d] file=%s mut=%d elapsed=%ds' % (i, total, name, k, int(time.time() - t0)),
          flush=True)


def selftest_progress():
    """كاناري: السطر لازم يظهر **قبل** ما الحالات تخلص، مش في الآخر."""
    import contextlib
    import io
    buf = io.StringIO()
    t0 = time.time()
    with contextlib.redirect_stdout(buf):
        for i in range(1, 6):
            progress(i, 5, 'F%dTest' % i, 1, t0)
            if i == 1 and buf.getvalue().count('\n') < 1:
                print('SELFTEST_PROGRESS FAIL — السطر الأول ما ظهرش بعد أول حالة', flush=True)
                return 1
            time.sleep(0.05)
    lines = [l for l in buf.getvalue().split('\n') if l.strip()]
    if len(lines) != 5 or not lines[0].startswith('[1/5]'):
        print('SELFTEST_PROGRESS FAIL — %d سطر، أول سطر %r' % (len(lines), lines[:1]), flush=True)
        return 1
    print('SELFTEST_PROGRESS 5/5 — أول سطر ظهر بعد الحالة الأولى', flush=True)
    return 0


def main():
    ap = argparse.ArgumentParser()
    ap.add_argument('--shard', type=int, default=0)
    ap.add_argument('--shards', type=int, default=8)
    ap.add_argument('--mutations', type=int, default=3)
    ap.add_argument('--out', default='')
    ap.add_argument('--selftest-progress', action='store_true')
    a = ap.parse_args()
    if a.selftest_progress:
        return selftest_progress()
    if not a.out:
        ap.error('--out مطلوب')

    prod_by_name = {}
    for r in ROOTS:
        if os.path.isdir(r):
            for p in kt_files(r):
                prod_by_name[os.path.basename(p)[:-3]] = p

    tests = sorted(p for p in kt_files(TESTS) if p.endswith('Test.kt'))
    mine = [p for i, p in enumerate(tests) if i % a.shards == a.shard]
    print(f'شريحة {a.shard}/{a.shards}: {len(mine)} ملف من {len(tests)} · '
          f'أقصى حالات {len(mine) * a.mutations}', flush=True)
    t0 = time.time()
    total = max(1, len(mine) * a.mutations)
    seen = 0

    with open(a.out, 'w', newline='', encoding='utf-8') as f:
        w = csv.writer(f, delimiter='\t')
        w.writerow(['file', 'target', 'injected_defects', 'caught', 'verdict', 'per_defect'])
        f.flush()
        for tp in mine:
            cls = tp.split('/')[-1][:-3]
            pkg = re.search(r'^\s*package\s+([\w.]+)', open(tp, encoding='utf-8').read(), re.M)
            fq = (pkg.group(1) + '.' + cls) if pkg else cls
            tgt = target_for(tp, prod_by_name)
            if not tgt:
                w.writerow([fq, '—', '—', '—', 'مفيش هدف', '—']); f.flush(); continue
            src = open(tgt, encoding='utf-8').read()
            muts = pick_mutations(src, open(tp, encoding='utf-8').read(), a.mutations)
            defects, results = [], []
            for (s, e, old, new) in muts:
                seen += 1
                progress(seen, total, cls, seen, t0)
                defects.append(f'{old} -> {new}')
                tmp = tempfile.mkdtemp()
                tree = os.path.join(tmp, 't')
                shutil.copytree('.', tree, dirs_exist_ok=True,
                                ignore=shutil.ignore_patterns('.git', 'build', '.gradle'))
                mp = os.path.join(tree, tgt)
                open(mp, 'w', encoding='utf-8').write(src[:s] + new + src[e:])
                green, _ = gradle_test(fq, tree)
                results.append('survived' if green else 'caught')
                shutil.rmtree(tmp, ignore_errors=True)
            n = len(results); c = results.count('caught')
            verdict = ('مسك كل الأعطال' if n and c == n else
                       ('مسك بعضهم' if c else 'مسك صفر'))
            w.writerow([fq, tgt, ' | '.join(defects), f'{c}/{n}', verdict, ' | '.join(results)])
            f.flush()
    print('خلص %s · حالات مقيسة %d في %ds' % (a.out, seen, int(time.time() - t0)), flush=True)
    return 0


if __name__ == '__main__':
    main()
