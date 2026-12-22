#!/usr/bin/env python3
# -*- coding: utf-8 -*-
"""gate_steps_dryrun.py — تشغيل بوابات الـworkflow فعلًا قبل الدفع.

ليه (2026-12-22، عيب حقيقى كلّف رن كامل): خطوة `بوابة عدد الشاردات` في
`app-tests.yml` كان آخرها سطر `PY` سايب من هيريدوك قديم. الخطوة وقعت في ٧ ثواني
(`bash: line 4: PY: command not found`, rc=127)، والشاردات ١٢ و١٤ ما اشتغلوش خالص.
البوابة **اللي جوّه الملف** كانت سليمة — اللي كان بايظ هو **سطر التنفيذ نفسه**،
ومحدش جرّبه: `prepush_check.sh` كان بيشغّل سكربتات البوابات بس، مش نص الخطوة.

الدرس: أى خطوة `run:` في الـworkflow بتشتغل في الـCI، فلازم تتشغّل هنا كمان.

  python3 tools/gate_steps_dryrun.py --tree .        # يشغّل كل خطوات «بوابة» ويفشل بالاسم
  python3 tools/gate_steps_dryrun.py --canary        # يثبت إنه بيمسك سطر زيادة
"""
import argparse
import os
import subprocess
import sys
import tempfile

import yaml

PREFIXES = ('بوابة', 'بوابات')
JOBS = ('compile', 'shard')
# خطوات مش قابلة للتشغيل الجاف: بتحتاج نتائج رن حقيقى (ملفات XML) أو فيها `${{ matrix.* }}`
# بيتعوّض في الـCI قبل bash. بنطبعها SKIP بسببها — مش بنسكت عليها.
SKIP = {
    'بوابة التنفيذ': 'بتحتاج ملفات XML من رن حقيقى + فيها ${{ matrix.shard }} بيتعوّض في الـCI',
}


def gate_steps(doc):
    out = []
    for job in JOBS:
        for st in (doc.get('jobs', {}).get(job, {}).get('steps') or []):
            name = st.get('name') or ''
            if name.startswith(PREFIXES) and st.get('run'):
                out.append((job, name, st['run']))
    return out


def run_steps(doc, tree, env_extra=None):
    env = dict(os.environ)
    for k, v in (doc.get('env') or {}).items():
        env[str(k)] = str(v)
    if env_extra:
        env.update(env_extra)
    env.setdefault('GITHUB_EVENT_NAME', 'push')
    env['GITHUB_WORKSPACE'] = os.path.abspath(tree)
    bad = []
    for job, name, run in gate_steps(doc):
        skip = next((why for k, why in SKIP.items() if name.startswith(k)), None)
        if skip:
            print('SKIP %-12s %s — %s' % (job, name, skip))
            continue
        r = subprocess.run(['bash', '-c', run], capture_output=True, text=True,
                           env=env, cwd=tree)
        mark = 'OK ' if r.returncode == 0 else 'FAIL'
        print('%s %-12s %s' % (mark, job, name))
        if r.returncode != 0:
            bad.append((name, r.returncode, (r.stdout or '')[-400:], (r.stderr or '')[-400:]))
    return bad


def canary(tree):
    """خطوة فيها سطر زيادة لازم تفشل — وإلا الأداة مش بتقيس حاجة."""
    wf = os.path.join(tree, '.github/workflows/app-tests.yml')
    src = open(wf, encoding='utf-8').read()
    doc = yaml.safe_load(src)
    doc['jobs']['shard']['steps'].insert(0, {
        'name': 'بوابة كاناري — سطر زيادة',
        'run': 'set -euo pipefail\necho سليم\nPY\n',
    })
    bad = run_steps(doc, tree)
    if not bad:
        print('CANARY_FAIL — سطر زيادة عدّى من غير فشل')
        return 1
    print('CANARY_OK — مسك السطر الزيادة: %s (rc=%d)' % (bad[0][0], bad[0][1]))
    # والشجرة الحقيقية لازم تعدّى
    doc2 = yaml.safe_load(src)
    bad2 = run_steps(doc2, tree)
    if bad2:
        print('CANARY_FAIL — الشجرة نفسها فيها خطوة بوابة فاشلة: %s' % bad2[0][0])
        return 1
    print('CANARY_OK — كل بوابات الشجرة عدّت')
    return 0


def main():
    ap = argparse.ArgumentParser()
    ap.add_argument('--tree', default='.')
    ap.add_argument('--canary', action='store_true')
    a = ap.parse_args()
    tree = os.path.abspath(a.tree)
    wf = os.path.join(tree, '.github/workflows/app-tests.yml')
    if not os.path.isfile(wf):
        print('::error::STEP_DRYRUN — مش لاقي %s' % wf)
        return 1
    if a.canary:
        return canary(tree)
    doc = yaml.safe_load(open(wf, encoding='utf-8'))
    bad = run_steps(doc, tree)
    for name, rc, out, err in bad:
        print('::error::STEP_DRYRUN_FAIL — «%s» rc=%d | %s | %s'
              % (name, rc, out.replace('\n', ' '), err.replace('\n', ' ')))
    if bad:
        print('GATE_STEPS_DRYRUN=FAIL n=%d' % len(bad))
        return 1
    print('GATE_STEPS_DRYRUN=OK — %d خطوة بوابة اتشغّلت فعلًا وعدّت' % len(gate_steps(doc)))
    return 0


if __name__ == '__main__':
    sys.exit(main())
