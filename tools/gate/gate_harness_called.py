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


def scan(root):
    gpy = os.path.join(root, 'tools', 'gates.py')
    wf_dir = os.path.join(root, '.github', 'workflows')
    if not os.path.isfile(gpy):
        return None, 'MISSING tools/gates.py'
    src = open(gpy, encoding='utf-8').read()
    imported = set(re.findall(r'^\s*import\s+([A-Za-z_][A-Za-z0-9_]*)', src, re.M))
    wf = ''
    for p in sorted(glob.glob(os.path.join(wf_dir, '*.yml'))) + sorted(glob.glob(os.path.join(wf_dir, '*.yaml'))):
        wf += open(p, encoding='utf-8', errors='replace').read()
    mods = sorted(glob.glob(os.path.join(root, 'tools', 'gate_*.py'))) + \
        sorted(glob.glob(os.path.join(root, 'tools', 'gate', '*.py')))
    checked, orphans = 0, []
    for p in mods:
        base = os.path.basename(p)[:-3]
        if base in SKIP:
            continue
        text = open(p, encoding='utf-8', errors='replace').read()
        if "__name__ == '__main__'" not in text and '__name__ == "__main__"' not in text:
            continue          # مكتبة، مش أداة بتنفّذ
        checked += 1
        if base in imported or base in wf:
            continue
        orphans.append(base)
    return (checked, orphans), ''


def gate(root='.'):
    res, err = scan(root)
    if res is None:
        return False, err
    checked, orphans = res
    if checked == 0:
        return False, 'صفر أداة بوابة اتفحصت — الفحص مش قايس حاجة (FAIL مش PASS)'
    if orphans:
        return False, '%d/%d أداة بوابة مالهاش مستدعٍ: %s' % (len(orphans), checked, ' · '.join(orphans[:6]))
    return True, '%d/%d أداة بوابة ليها مستدعٍ (مستوردة في gates.py أو في workflow)' % (checked, checked)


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
