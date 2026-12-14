#!/usr/bin/env python3
# © زاد المسلم · 2026
"""عدّاد لكل موديول — من ملفات JUnit XML نفسها، مفيش رقم واحد ملزوق.

ليه: العدّاد القديم في `judge` كان بيقرا `app/build/test-results` بس، فكان **أعمى** عن
`:core` و`:zpk` و`:content` — تستات بتفشل هناك والرقم بيطلع زي الفل. و«رقم واحد للكل»
بيخفي نفس العيب. فالمخرج هنا صف لكل موديول، والاسم بيقول هو بيقيس إيه.

الاستخدام:
    python3 tools/ci/per_module_counts.py --tree . [--out per-module-counts.tsv]

المخرج: سطر لكل موديول (tests/failures/errors/skipped/xml) + ملف TSV.
كود الخروج: 1 لو موديول عنده ملفات تست ومفيش له ولا XML (يعني ما اتقاسش)،
و1 لو الإجمالي صفر. «ما قاسناش» مش نجاح، والموديول اللي ملهوش تستات بيتكتب N/A.
"""
import argparse
import glob
import os
import sys
import xml.etree.ElementTree as ET

MODULES = [
    ('core', ':core:test'),
    ('zpk', ':zpk:test'),
    ('content', ':content:test'),
    ('app', ':app:testDebugUnitTest'),
]


def count(module):
    xmls = glob.glob(os.path.join(module, 'build', 'test-results', '**', '*.xml'), recursive=True)
    t = f = e = s = 0
    for p in xmls:
        try:
            r = ET.parse(p).getroot()
        except Exception:
            continue
        suites = [r] if r.tag == 'testsuite' else list(r.iter('testsuite'))
        for ts in suites:
            t += int(ts.get('tests', 0) or 0)
            f += int(ts.get('failures', 0) or 0)
            e += int(ts.get('errors', 0) or 0)
            s += int(ts.get('skipped', 0) or 0)
    return t, f, e, s, len(xmls)


def test_sources(module):
    n = 0
    for pat in ('*.kt', '*.java'):
        n += len(glob.glob(os.path.join(module, 'src', 'test', '**', pat), recursive=True))
    return n


def main():
    ap = argparse.ArgumentParser()
    ap.add_argument('--tree', default='.')
    ap.add_argument('--out', default='')
    a = ap.parse_args()
    os.chdir(a.tree)

    rows, bad, total = [], [], 0
    for mod, task in MODULES:
        t, f, e, s, n = count(mod)
        srcs = test_sources(mod)
        total += t
        if srcs and n == 0:
            state = 'FAIL-بلا-XML'          # عنده تستات وما اتقاسش
            bad.append('%s: %d ملف تست · صفر XML (%s)' % (mod, srcs, task))
        elif not srcs:
            state = 'N/A-بلا-تستات'
        else:
            state = 'OK'
        rows.append((mod, task, t, f, e, s, n, srcs, state))
        print('MODULE %s (%s): tests=%d failures=%d errors=%d skipped=%d xml=%d src=%d · %s'
              % (mod, task, t, f, e, s, n, srcs, state))
        print('::notice::عدّاد %s لوحده — %s: tests=%d failures=%d errors=%d skipped=%d xml=%d'
              % (mod, task, t, f, e, s, n))

    if a.out:
        os.makedirs(os.path.dirname(a.out) or '.', exist_ok=True)
        with open(a.out, 'w', encoding='utf-8') as fh:
            fh.write('module\ttask\ttests\tfailures\terrors\tskipped\txml\tsrc_tests\tstate\n')
            for r in rows:
                fh.write('\t'.join(str(x) for x in r) + '\n')
        print('COUNTED_BY=per_module_counts.py · الملف: %s' % a.out)

    if total == 0:
        print('::error::العدّاد: صفر تست في الأربعة — التستات ما اشتغلتش، وصفر مش نجاح')
        return 1
    if bad:
        for b in bad:
            print('::error::العدّاد: %s' % b)
        return 1
    return 0


if __name__ == '__main__':
    sys.exit(main())
