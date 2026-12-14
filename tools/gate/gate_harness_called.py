#!/usr/bin/env python3
# -*- coding: utf-8 -*-
"""G672 — كل أداة بوابة ليها مستدعٍ فعلي: مستوردة في gates.py، أو منادى عليها في workflow.

العطل اللي بتمنعه (مقيس 2026-12-14): `tools/gate/gate_source_truth.py` عنده ١١ كاناري كلهم PASS،
و`--check` بتاعه بيطبع سطر ويرجع ٠ من غير ما ينفّذ فحص واحد، ومفيش أي workflow بينادي الملف.
⇒ ١١ بوابة كاناريهم بيقولوا «شغالة» ومحدش بينفّذهم على الشجرة أبدًا. البوابة اللي محدش بينفّذها
مش بوابة — دي تعليق في ملف، والكاناري بيخليها تبان شغالة وده أسوأ.

القاعدة: أي ملف بوابة (`tools/gate_*.py` أو `tools/gate/*.py`) فيه `if __name__ == '__main__'`
لازم يكون واحد من الاتنين:
  (أ) مستورد في `tools/gates.py` (فبينفّذ جوّه سجل البوابات)، أو
  (ب) اسمه موجود في واحد من `.github/workflows/*.yml` (خطوة بتناديه).
غير كده = FAIL باسم الملف.

  python3 tools/gate/gate_harness_called.py --tree .
  python3 tools/gate/gate_harness_called.py --tree . --selftest
"""
import argparse
import glob
import os
import re
import shutil
import sys
import tempfile

NAME = "كل أداة بوابة ليها مستدعٍ فعلي (مستوردة في gates.py أو منادى عليها في workflow)"
SKIP = {'gate_common', 'gate_id_claims', 'gate_harness_called', '__init__'}


def _call_types(root):
    """كل مسارات الاستدعاء الفعلية، بنوعها — مش `import` بس.

    2026-12-14 (G672): الفحص القديم كان بيدوّر على `import X` في أول سطر أو اسم الملف في نص
    الـworkflow. أربع طرق استدعاء موجودة في الشجرة كانت بتتفوّت، فـ٥٧ أداة شغالة اتقال عليها «ميتة»:
      · `tools/gate_all.py` قايمة SUBPROC (بتتنفّذ كـsubprocess من `verify.yml`)
      · `tools/gates.py` بينادي بالمسار: `os.path.join(here, 'X.py')` أو `_gate_mod_path(root, "X.py")`
      · `importlib.import_module("X")`
      · `app/build.gradle.kts` بينفّذها وقت التغليف (verifySigning)
    و`gate_all-artifact` مش استدعاء حقيقي: `gate_all._subproc_job` بترجّع SKIP قبل أي محاولة.
    """
    out = {}
    gpy = os.path.join(root, 'tools', 'gates.py')
    src = open(gpy, encoding='utf-8').read() if os.path.isfile(gpy) else ''
    for m in re.findall(r'^\s*import\s+([A-Za-z_][A-Za-z0-9_]*)', src, re.M):
        out.setdefault(m, set()).add('direct')
    for m in re.findall(r'import_module\(\s*["\']([A-Za-z0-9_]+)["\']', src):
        out.setdefault(m, set()).add('importlib')
    for m in re.findall(r'["\']([A-Za-z0-9_]+)\.py["\']', src):
        out.setdefault(m, set()).add('path')
    ga = os.path.join(root, 'tools', 'gate_all.py')
    if os.path.isfile(ga):
        gasrc = open(ga, encoding='utf-8').read()
        for m, mode in re.findall(r'\(\s*["\']([A-Za-z0-9_]+)["\']\s*,\s*["\'](root|artifact|dir)["\']', gasrc):
            out.setdefault(m, set()).add('gate_all-' + mode)
    for p in sorted(glob.glob(os.path.join(root, '.github', 'workflows', '*.yml'))) + \
            sorted(glob.glob(os.path.join(root, '.github', 'workflows', '*.yaml'))):
        wf = open(p, encoding='utf-8', errors='replace').read()
        for m in re.findall(r'([A-Za-z0-9_]+)\.py', wf):
            out.setdefault(m, set()).add('workflow')
    gr = os.path.join(root, 'app', 'build.gradle.kts')
    if os.path.isfile(gr):
        gsrc = open(gr, encoding='utf-8', errors='replace').read()
        for m in re.findall(r'([A-Za-z0-9_]+)\.py', gsrc):
            out.setdefault(m, set()).add('gradle')
    return out


def scan(root):
    gpy = os.path.join(root, 'tools', 'gates.py')
    if not os.path.isfile(gpy):
        return None, 'MISSING tools/gates.py'
    calls = _call_types(root)
    mods = sorted(glob.glob(os.path.join(root, 'tools', 'gate_*.py'))) + \
        sorted(glob.glob(os.path.join(root, 'tools', 'gate', '*.py')))
    checked, orphans, unmeasured = 0, [], []
    for p in mods:
        base = os.path.basename(p)[:-3]
        if base in SKIP:
            continue
        text = open(p, encoding='utf-8', errors='replace').read()
        if "__name__ == '__main__'" not in text and '__name__ == "__main__"' not in text:
            continue          # مكتبة، مش أداة بتنفّذ
        checked += 1
        kinds = calls.get(base, set())
        if not kinds:
            orphans.append(base)
            continue
        live = {k for k in kinds if k != 'gate_all-artifact'}
        if not live:
            unmeasured.append(base)
    return (checked, orphans, unmeasured), ''


def gate(root='.'):
    res, err = scan(root)
    if res is None:
        return False, err
    checked, orphans, unmeasured = res
    if checked == 0:
        return False, 'صفر أداة بوابة اتفحصت — الفحص مش قايس حاجة (FAIL مش PASS)'
    if orphans:
        return False, '%d/%d أداة بوابة مالهاش مستدعٍ: %s' % (len(orphans), checked, ' · '.join(orphans[:6]))
    if unmeasured:
        return False, ('%d/%d أداة اسمها في gate_all بموديل artifact — بتتخطى قبل أي محاولة '
                       '(gate_all._subproc_job) ⇒ UNMEASURED مش مستدعاة: %s'
                       % (len(unmeasured), checked, ' · '.join(unmeasured[:6])))
    return True, ('%d/%d أداة بوابة ليها مستدعٍ حقيقي '
                  '(direct/importlib/path/gate_all-root/dir/workflow/gradle)' % (checked, checked))


def selftest():
    d = tempfile.mkdtemp()
    try:
        os.makedirs(os.path.join(d, 'tools', 'gate'), exist_ok=True)
        os.makedirs(os.path.join(d, '.github', 'workflows'), exist_ok=True)
        open(os.path.join(d, 'tools', 'gates.py'), 'w', encoding='utf-8').write(
            'import gate_called as _x\nGATES = [("G1", "x", _x.gate)]\n')
        open(os.path.join(d, '.github', 'workflows', 'ci.yml'), 'w', encoding='utf-8').write(
            'steps:\n  - run: python3 tools/gate_in_wf.py --tree .\n')
        for name in ('gate_called', 'gate_in_wf', 'gate_orphan'):
            open(os.path.join(d, 'tools', 'gate', name + '.py'), 'w', encoding='utf-8').write(
                'def gate(root="."):\n    return True, "ok"\n\n'
                "if __name__ == '__main__':\n    print(gate())\n")
        ok1 = gate(d)
        os.remove(os.path.join(d, 'tools', 'gate', 'gate_orphan.py'))
        ok2 = gate(d)
        os.makedirs(os.path.join(d, 'tools', 'gate', 'sub'), exist_ok=True)
        for f in ('gate_called.py', 'gate_in_wf.py'):
            os.remove(os.path.join(d, 'tools', 'gate', f))
        ok3 = gate(d)   # صفر أداة ⇒ FAIL
        good = (not ok1[0]) and ok2[0] and (not ok3[0]) and ('gate_orphan' in ok1[1])
        print('  مزروع بلا مستدعٍ: %s — %s' % ('FAIL (المطلوب)' if not ok1[0] else 'PASS (غلط!)', ok1[1]))
        print('  الكل مستدعى: %s — %s' % ('PASS' if ok2[0] else 'FAIL (غلط!)', ok2[1]))
        print('  صفر أداة: %s — %s' % ('FAIL (المطلوب)' if not ok3[0] else 'PASS (غلط!)', ok3[1]))
        print('CANARY %s' % ('PASS' if good else 'FAIL'))
        return 0 if good else 1
    finally:
        shutil.rmtree(d, ignore_errors=True)


def main():
    ap = argparse.ArgumentParser()
    ap.add_argument('--tree', default='.')
    ap.add_argument('--selftest', action='store_true')
    a = ap.parse_args()
    if a.selftest:
        return selftest()
    ok, msg = gate(a.tree)
    print('GATE HARNESS-CALLED: %s — %s' % ('OK' if ok else 'FAIL', msg))
    return 0 if ok else 1


if __name__ == '__main__':
    sys.exit(main())
