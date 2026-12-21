#!/usr/bin/env python3
# -*- coding: utf-8 -*-
"""G-NAME: أسماء المقاييس المطبوعة من `ContentCycleSuite` — الاسم اللي بيتغيّر بيسكت بوابة بتدوّر عليه.

السبب (2026-12-21، مقاس): `k059` كان بيطبع `books_catalogue_n_matches_files`، وبعد ما القاعدة اتغيّرت
بقى يطبع `books_catalogue_n_matches_parts`. أي بوابة أو تقرير بيدوّر على الاسم القديم **مش بيلاقي
حاجة، وبيعدّي بصفر، ويبان أخضر** — وده «البوابة الكذّابة» بشكل تاني. الاسم مش تفصيلة: هو العقد بين
التست والبوابة اللي بتقرا مخرجاته.

القاعدة: مجموعة أسماء المقاييس متسجّلة في `tools/CCYCLE_METRICS.txt` (سطر = `<رقم> <الاسم>`).
أي إضافة أو شيل أو إعادة تسمية لازم تتكتب في الملف في **نفس الدفعة**، وإلا البوابة بتحمرّ بالاسم
القديم والجديد. ومفيش اسمين متكرّرين، ومفيش اسم فاضي.

الاستخدام:
    python3 tools/gate_metric_names.py .            # يقارن المصدر باللقطة
    python3 tools/gate_metric_names.py . --update   # يكتب اللقطة من المصدر (عند تغيير مقصود)
    python3 tools/gate_metric_names.py --selftest   # كاناري: إعادة تسمية لازم تمسك
"""
import argparse
import os
import re
import sys
import tempfile

SUITE = os.path.join('app', 'src', 'test', 'java', 'com', 'zadmuslim', 'app2', 'ContentCycleSuite.kt')
SNAPSHOT = os.path.join('tools', 'CCYCLE_METRICS.txt')
REPORT = re.compile(r'report\(\s*(\d+)\s*,\s*"([^"]+)"')


def metrics(root):
    p = os.path.join(root, SUITE)
    if not os.path.isfile(p):
        return None
    out = []
    for m in REPORT.finditer(open(p, encoding='utf-8', errors='replace').read()):
        out.append((int(m.group(1)), m.group(2)))
    return out


def load_snapshot(root):
    p = os.path.join(root, SNAPSHOT)
    if not os.path.isfile(p):
        return None
    out = []
    for line in open(p, encoding='utf-8'):
        line = line.strip()
        if not line or line.startswith('#'):
            continue
        n, _, name = line.partition(' ')
        out.append((int(n), name.strip()))
    return out


def compare(current, saved):
    """يرجّع (added, removed) — الفرق بين اللي في المصدر واللي في اللقطة."""
    cur = set(current)
    old = set(saved)
    return sorted(cur - old), sorted(old - cur)


def check(root):
    cur = metrics(root)
    if cur is None:
        return False, 'مفيش %s — مفيش قياس' % SUITE
    names = [n for _, n in cur]
    dups = sorted({n for n in names if names.count(n) > 1})
    if dups:
        return False, 'اسم مقياس مكرّر (بوابة هتقرا واحد منهم بس): %s' % dups
    empty = [k for k, n in cur if not n.strip()]
    if empty:
        return False, 'اسم مقياس فاضي في الأرقام: %s' % empty
    saved = load_snapshot(root)
    if saved is None:
        return False, 'مفيش %s — اللقطة غايبة، فمفيش عقد' % SNAPSHOT
    added, removed = compare(cur, saved)
    if added or removed:
        return False, ('أسماء المقاييس اتغيّرت بلا تحديث اللقطة · جديد=%s · مش موجود=%s '
                       '— حدّث %s في نفس الدفعة' % (added, removed, SNAPSHOT))
    return True, 'أسماء المقاييس مطابقة للقطة · عددها %d' % len(cur)


def update(root):
    cur = metrics(root) or []
    with open(os.path.join(root, SNAPSHOT), 'w', encoding='utf-8') as f:
        f.write('# أسماء المقاييس المطبوعة من ContentCycleSuite — العقد بين التست والبوابات.\n')
        f.write('# سطر = <رقم> <الاسم>. أي تغيير هنا لازم يقابله تغيير في المصدر، والعكس.\n')
        for n, name in cur:
            f.write('%d %s\n' % (n, name))
    print('WROTE %s (%d metrics)' % (SNAPSHOT, len(cur)))
    return 0


def selftest():
    ok = True
    with tempfile.TemporaryDirectory() as d:
        os.makedirs(os.path.join(d, 'app/src/test/java/com/zadmuslim/app2'))
        os.makedirs(os.path.join(d, 'tools'))
        suite = os.path.join(d, SUITE)
        open(suite, 'w', encoding='utf-8').write(
            'report(1, "alpha_ok", ok, fail)\nreport(2, "beta_ok", ok, fail)\n')
        update(d)
        good, _ = check(d)
        if not good:
            print('CANARY FAIL: الشجرة السليمة اتمسكت'); ok = False
        # إعادة تسمية بلا تحديث اللقطة = FAIL
        open(suite, 'w', encoding='utf-8').write(
            'report(1, "alpha_ok", ok, fail)\nreport(2, "beta_renamed", ok, fail)\n')
        good, msg = check(d)
        if good or 'beta_renamed' not in msg:
            print('CANARY FAIL: إعادة التسمية ما اتمسكتش:', msg); ok = False
        # تكرار اسم = FAIL
        open(suite, 'w', encoding='utf-8').write(
            'report(1, "alpha_ok", ok, fail)\nreport(2, "alpha_ok", ok, fail)\n')
        update(d)
        good, msg = check(d)
        if good or 'مكرّر' not in msg:
            print('CANARY FAIL: التكرار ما اتمسكش:', msg); ok = False
    print('SELFTEST=' + ('OK' if ok else 'FAIL'))
    return ok


def main():
    ap = argparse.ArgumentParser()
    ap.add_argument('root', nargs='?', default='.')
    ap.add_argument('--update', action='store_true')
    ap.add_argument('--selftest', action='store_true')
    a = ap.parse_args()
    if a.selftest:
        return 0 if selftest() else 1
    if a.update:
        return update(a.root)
    ok, msg = check(a.root)
    print(('G_NAME=OK ' if ok else 'G_NAME=FAIL ') + msg)
    return 0 if ok else 1


if __name__ == '__main__':
    sys.exit(main())
