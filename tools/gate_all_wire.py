#!/usr/bin/env python3
# -*- coding: utf-8 -*-
"""gate_all_wire — يوصّل تقرير `gate_all` بالبناء **fail-closed** بلا استثناءات صامتة.

ليه (أمر محمد 2026-12-14): `gate_all.py` كان موجود ومحدش بيناديه من أي وركفلو،
و١٥+ موديول بوابة «متوصلين على الورق». بوابة محدش بيشغّلها = صفر حماية.

القاعدة هنا:
  · أي `FAIL` أو `BROKEN` ⇒ خروج ١ (الرن يفشل).
  · أي حاجة **مش مقاسة** (SKIP / N/A) لازم تكون في `tools/GATE_ALL_UNMEASURED.txt` **بالاسم**.
    الاسم الجديد اللي مش في الملف ⇒ خروج ١. (يعني مفيش «مش مقاس» بيتولد من غير سطر مكتوب.)
  · الملف بيرصّ: السطر اللي بقى مقاس لازم يتشال، و`--prune` بيشيله.
  · `N/A` بلا سبب مكتوب ⇒ فشل (تفريغ مش تخطّي).

  python3 tools/gate_all_wire.py gates_report.json [--baseline tools/GATE_ALL_UNMEASURED.txt] [--prune]
كود الخروج: ٠ = مفيش أحمر ومفيش مش-مقاس جديد · ١ = فيه عطل · ٢ = الملف نفسه ناقص/تالف
"""
import argparse
import json
import os
import sys

BASE = os.path.join('tools', 'GATE_ALL_UNMEASURED.txt')


def load_baseline(path):
    if not os.path.isfile(path):
        return None
    out = {}
    for ln in open(path, encoding='utf-8'):
        if ln.strip() and not ln.lstrip().startswith('#'):
            q = ln.rstrip('\n').split('\t')
            if q[0].strip():
                out[q[0].strip()] = (q[1] if len(q) > 1 else '').strip()
    return out


def rows(report):
    out = []
    for r in report.get('gates', []) + report.get('subproc', []):
        out.append({'id': r.get('id'), 'verdict': r.get('verdict'), 'detail': r.get('detail') or ''})
    cov = report.get('coverage') or {}
    if cov:
        out.append({'id': 'gate_coverage', 'verdict': cov.get('verdict'), 'detail': cov.get('detail') or ''})
    return out


def main(argv):
    ap = argparse.ArgumentParser()
    ap.add_argument('report')
    ap.add_argument('--baseline', default=BASE)
    ap.add_argument('--prune', action='store_true', help='اشيل من الملف اللي بقى مقاس')
    a = ap.parse_args(argv)

    if not os.path.isfile(a.report):
        print('FAIL — تقرير gate_all مش موجود: %s (البوابة ما اتشغّلتش)' % a.report)
        return 2
    try:
        rep = json.load(open(a.report, encoding='utf-8'))
    except Exception as e:
        print('FAIL — التقرير مش JSON صالح: %s' % e)
        return 2
    rs = rows(rep)
    if not rs:
        print('FAIL — التقرير فيه صفر بوابة: بوابة بلا مدخلات مش بوابة')
        return 2

    base = load_baseline(a.baseline)
    if base is None:
        print('FAIL — ملف «المش مقاس» مش موجود: %s' % a.baseline)
        return 2

    red = [r for r in rs if r['verdict'] in ('FAIL', 'BROKEN')]
    na_noreason = [r for r in rs if r['verdict'] == 'N/A' and not r['detail'].strip()]
    unmeasured = [r for r in rs if r['verdict'] in ('SKIP', 'N/A')]
    un_ids = {r['id'] for r in unmeasured}
    new = sorted(un_ids - set(base))
    gone = sorted(set(base) - un_ids)
    measured = [r for r in rs if r['verdict'] == 'PASS']

    tally = {}
    for r in rs:
        tally[r['verdict']] = tally.get(r['verdict'], 0) + 1
    print('# gate_all_wire: total=%d %s' % (len(rs), tally))
    print('# مقيس=%d · مش-مقاس=%d (مسجّل %d) · أحمر=%d'
          % (len(measured), len(unmeasured), len(base), len(red)))

    bad = 0
    if red:
        bad = 1
        for r in red:
            print('FAIL  %-26s %s' % (r['id'], r['detail'][:110]))
    if na_noreason:
        bad = 1
        print('FAIL — N/A بلا سبب مكتوب: ' + ', '.join(r['id'] for r in na_noreason))
    if new:
        bad = 1
        print('FAIL — مش-مقاس جديد مش مسجّل في %s: %s' % (a.baseline, ', '.join(new)))
    if gone:
        print('مقيس دلوقتي وبقى بره الملف (اشيله): ' + ', '.join(gone))
        if a.prune:
            keep = [ln for ln in open(a.baseline, encoding='utf-8')
                    if ln.lstrip().startswith('#') or (ln.split('\t')[0].strip() not in gone)]
            open(a.baseline, 'w', encoding='utf-8').writelines(keep)
            print('  اتحذف — الملف بقى %d سطر' % len([x for x in keep if not x.lstrip().startswith('#')]))
    print('GATE_ALL_WIRE ' + ('PASS' if not bad else 'FAIL'))
    return 1 if bad else 0


if __name__ == '__main__':
    sys.exit(main(sys.argv[1:]))
