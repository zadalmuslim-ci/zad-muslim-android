#!/usr/bin/env python3
# © زاد المسلم · 2026
"""بوابة على التستات نفسها: كل تست لازم يكون له سطر، والسطر لازم يثبت إنه بيفشل على الكود القديم.

**ليه:** «صفر تست فاشل» كانت بتتقري كأنها نجاح، وهي في الحقيقة غياب قياس — التست اللي عمره ما فشل
على الكود القديم مش بيثبت حاجة. السجل ده بيخلّي كل تست يعلن إثباته: على أي commit كان بيفشل، وفي
أي رن اتأكد الفشل ده.

**السجل:** `tools/gate/tests_canary.tsv`
```
test<TAB>before_ref<TAB>fails_on_before<TAB>verified_run_id<TAB>state
app/src/test/java/.../Foo.kt   1a2b3c4d   true   1234567890   proven
app/src/test/java/.../Bar.kt                       unproven
```

**الحكم:**
  · تست في `src/test/` ومالوش سطر            ⇒ فشل (تست جديد بلا إثبات)
  · سطره `proven` بس بلا `verified_run_id`   ⇒ فشل
  · سطره `proven` و`fails_on_before` مش true ⇒ فشل
  · سطره `unproven`                          ⇒ مش فشل، بيتعدّ في تقرير منفصل
  · سطر في السجل مالوش تست في الشجرة         ⇒ فشل (سطر ميت)

**الأوضاع:**
    python3 tools/gate_test_canary.py --tree .              # يحكم
    python3 tools/gate_test_canary.py --tree . --record     # يكتب سطر unproven لكل تست موجود
    python3 tools/gate_test_canary.py --selftest            # يزرع الحالتين ويتأكد من الحكم
"""
import argparse
import os
import shutil
import sys
import tempfile

REGISTRY = 'tools/gate/tests_canary.tsv'
HEADER = '# test\tbefore_ref\tfails_on_before\tverified_run_id\tstate\n'
SKIP_DIRS = {'.git', 'build', '.gradle'}


def test_files(tree):
    out = []
    for cur, dirs, names in os.walk(tree):
        dirs[:] = [d for d in dirs if d not in SKIP_DIRS]
        if '/src/test/' not in cur.replace(os.sep, '/'):
            continue
        for n in names:
            if n.endswith('.kt'):
                out.append(os.path.relpath(os.path.join(cur, n), tree).replace(os.sep, '/'))
    return sorted(out)


def load_registry(path):
    rows = {}
    if not os.path.isfile(path):
        return rows
    for ln in open(path, encoding='utf-8'):
        if not ln.strip() or ln.startswith('#'):
            continue
        c = ln.rstrip('\n').split('\t')
        while len(c) < 5:
            c.append('')
        rows[c[0].strip()] = {'before_ref': c[1].strip(), 'fails_on_before': c[2].strip(),
                              'verified_run_id': c[3].strip(), 'state': (c[4].strip() or 'unproven')}
    return rows


def judge(tree, registry_path):
    files = test_files(tree)
    rows = load_registry(registry_path)
    missing, unproven, proven, bad = [], [], [], []
    for f in files:
        r = rows.get(f)
        if r is None:
            missing.append(f)
            continue
        if r['state'] == 'unproven':
            unproven.append(f)
            continue
        problems = []
        if not r['verified_run_id']:
            problems.append('بلا verified_run_id')
        if r['fails_on_before'] != 'true':
            problems.append('fails_on_before=%r' % r['fails_on_before'])
        if problems:
            bad.append((f, problems))
        else:
            proven.append(f)
    stale = sorted(set(rows) - set(files))

    print('SCANNED=%d' % len(files))
    print('CANARY tests=%d proven=%d unproven=%d missing_row=%d bad_row=%d stale_row=%d'
          % (len(files), len(proven), len(unproven), len(missing), len(bad), len(stale)))
    for f in missing[:10]:
        print('::error::تست بلا سطر في %s: %s' % (registry_path, f))
    for f, p in bad[:10]:
        print('::error::سطر ناقص في %s: %s (%s)' % (registry_path, f, ', '.join(p)))
    for f in stale[:10]:
        print('::error::سطر في السجل مالوش تست في الشجرة: %s' % f)
    # تقرير منفصل: القديم غير المُثبت. مش فشل، بس رقمه لازم يتقرا.
    print('UNPROVEN_REPORT %d/%d تست موجود وبلا إثبات إنه بيفشل على الكود القديم'
          % (len(unproven), len(files)))
    if len(unproven) <= 5:
        for f in unproven:
            print('  UNPROVEN %s' % f)
    ok = not missing and not bad and not stale
    print('CANARY %s' % ('PASS' if ok else 'FAIL'))
    return 0 if ok else 1


def record(tree, registry_path):
    files = test_files(tree)
    rows = load_registry(registry_path)
    os.makedirs(os.path.dirname(os.path.join(tree, registry_path)) or '.', exist_ok=True)
    out = [HEADER]
    added = 0
    for f in files:
        r = rows.get(f)
        if r is None:
            r = {'before_ref': '', 'fails_on_before': '', 'verified_run_id': '', 'state': 'unproven'}
            added += 1
        out.append('%s\t%s\t%s\t%s\t%s\n' % (f, r['before_ref'], r['fails_on_before'],
                                             r['verified_run_id'], r['state']))
    open(os.path.join(tree, registry_path), 'w', encoding='utf-8').write(''.join(out))
    print('SCANNED=%d' % len(files))
    print('CANARY_RECORD tests=%d added_unproven=%d kept=%d' % (len(files), added, len(files) - added))
    return 0


def selftest():
    tmp = tempfile.mkdtemp(prefix='canary-')
    try:
        t = os.path.join(tmp, 'tree')
        os.makedirs(os.path.join(t, 'app/src/test/java/p'))
        os.makedirs(os.path.join(t, 'tools/gate'))
        # ١) تست مزروع بلا سطر ⇒ لازم تفشل
        open(os.path.join(t, 'app/src/test/java/p/Planted.kt'), 'w').write('class Planted { @Test fun a() {} }\n')
        rc = judge(t, os.path.join(t, REGISTRY))
        case1 = rc == 1
        # ٢) نفس التست بسطر كامل ⇒ لازم تعدّي
        open(os.path.join(t, REGISTRY), 'w', encoding='utf-8').write(
            HEADER + 'app/src/test/java/p/Planted.kt\t1a2b3c4d\ttrue\t1234567890\tproven\n')
        rc = judge(t, os.path.join(t, REGISTRY))
        case2 = rc == 0
        # ٣) سطر proven بلا run id ⇒ فشل
        open(os.path.join(t, REGISTRY), 'w', encoding='utf-8').write(
            HEADER + 'app/src/test/java/p/Planted.kt\t1a2b3c4d\ttrue\t\tproven\n')
        case3 = judge(t, os.path.join(t, REGISTRY)) == 1
        # ٤) unproven ⇒ مش فشل
        open(os.path.join(t, REGISTRY), 'w', encoding='utf-8').write(
            HEADER + 'app/src/test/java/p/Planted.kt\t\t\t\tunproven\n')
        case4 = judge(t, os.path.join(t, REGISTRY)) == 0
        # ٥) سطر ميت ⇒ فشل
        open(os.path.join(t, REGISTRY), 'w', encoding='utf-8').write(
            HEADER + 'app/src/test/java/p/Planted.kt\t1a2b3c4d\ttrue\t1\tproven\n'
                     'app/src/test/java/p/Gone.kt\t1a2b3c4d\ttrue\t1\tproven\n')
        case5 = judge(t, os.path.join(t, REGISTRY)) == 1
        cases = [('planted_no_row_fails', case1), ('complete_row_passes', case2),
                 ('proven_without_run_fails', case3), ('unproven_is_not_a_failure', case4),
                 ('stale_row_fails', case5)]
        bad = [n for n, ok in cases if not ok]
        print('SELFTEST %d/%d' % (len(cases) - len(bad), len(cases)))
        for n, ok in cases:
            print('  %-28s %s' % (n, 'OK' if ok else 'FAIL'))
        return 0 if not bad else 1
    finally:
        shutil.rmtree(tmp, ignore_errors=True)


def main():
    ap = argparse.ArgumentParser()
    ap.add_argument('--tree', default='.')
    ap.add_argument('--registry', default=REGISTRY)
    ap.add_argument('--record', action='store_true')
    ap.add_argument('--selftest', action='store_true')
    a = ap.parse_args()
    if a.selftest:
        return selftest()
    if a.record:
        return record(a.tree, a.registry)
    return judge(a.tree, os.path.join(a.tree, a.registry))


if __name__ == '__main__':
    sys.exit(main())
