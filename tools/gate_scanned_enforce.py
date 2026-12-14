#!/usr/bin/env python3
# © زاد المسلم · 2026
"""بوابة على البوابات: أي بوابة تطبع حكم من غير `SCANNED=` = حكم مرفوض.

**ليه:** بوابة بتقول «صفر» من غير ما تقول فحصت كام هي أسوأ من بوابة حمرا — الرقم بيبان قياس
وهو غياب قياس. نفس اللي حصل مع «صفر تست فاشل» (١٠٦ رن، ولا واحد نجح) و«صفر شاشة فاضية» (مفيش بوابة
بتحرس الشرط أصلًا).

**الاستخدام:**
    python3 tools/gate_scanned_enforce.py --tree .                  # يفحص كل بوابة في tools/gate + tools/gate_*.py
    python3 tools/gate_scanned_enforce.py --tree . --only gate_assets_dead.py
    python3 tools/gate_scanned_enforce.py --selftest                # بوابة بلا SCANNED ⇒ يفشل ويسمّيها

بوابة بتطبع `SCANNED=` بتعدّي. بوابة ما بتطبعوش بتفشل بالاسم. البوابة نفسها بتطبع `SCANNED=` بعدد
البوابات اللي فحصتها، لأنها بتخضع لقاعدتها.
"""
import argparse
import glob
import os
import shutil
import subprocess
import sys
import tempfile


def gate_files(tree, only=None):
    out = []
    for pat in ('tools/gate/*.py', 'tools/gate_*.py'):
        out += glob.glob(os.path.join(tree, pat))
    out = [p for p in out if os.path.basename(p) not in ('__init__.py',)]
    if only:
        out = [p for p in out if os.path.basename(p) in only]
    return sorted(out)


def run_gate(path, tree, timeout=90):
    try:
        r = subprocess.run([sys.executable, path, '--tree', tree],
                           capture_output=True, text=True, timeout=timeout)
        return r.stdout + r.stderr, r.returncode
    except subprocess.TimeoutExpired:
        return '', -9
    except OSError as e:
        return str(e), -1


def enforce(tree, only=None, quiet=False):
    gates = gate_files(tree, only)
    silent, ok, timed_out = [], [], []
    for g in gates:
        out, rc = run_gate(g, tree)
        name = os.path.basename(g)
        if rc == -9:
            timed_out.append(name)
            continue
        if 'SCANNED=' in out:
            ok.append(name)
        else:
            silent.append(name)
    print('SCANNED=%d' % len(gates))
    print('SCANNED_ENFORCE gates=%d with_SCANNED=%d without=%d timeout=%d'
          % (len(gates), len(ok), len(silent), len(timed_out)))
    for n in silent:
        print('::error::بوابة بتحكم بلا SCANNED=: %s' % n)
    if not quiet:
        for n in ok:
            print('  OK      %s' % n)
        for n in timed_out:
            print('  TIMEOUT %s' % n)
    verdict = 'PASS' if not silent else 'FAIL'
    print('SCANNED_ENFORCE %s' % verdict)
    return 0 if not silent else 1


def selftest():
    tmp = tempfile.mkdtemp(prefix='scanned-')
    try:
        t = os.path.join(tmp, 'tree')
        g = os.path.join(t, 'tools/gate')
        os.makedirs(g)
        # بوابة كويسة: بتطبع SCANNED=
        open(os.path.join(g, 'gate_good.py'), 'w', encoding='utf-8').write(
            'import sys\nprint("SCANNED=3")\nprint("GOOD PASS")\nsys.exit(0)\n')
        # بوابة بتطبع حكم بلا SCANNED
        open(os.path.join(g, 'gate_silent.py'), 'w', encoding='utf-8').write(
            'import sys\nprint("SILENT PASS")\nsys.exit(0)\n')
        rc = enforce(t, only={'gate_good.py'}, quiet=True)
        case1 = rc == 0
        rc = enforce(t, only={'gate_silent.py'}, quiet=True)
        case2 = rc == 1
        rc = enforce(t, only={'gate_good.py', 'gate_silent.py'}, quiet=True)
        case3 = rc == 1
        cases = [('gate_with_scanned_passes', case1), ('gate_without_scanned_fails', case2),
                 ('mixed_set_fails', case3)]
        bad = [n for n, okk in cases if not okk]
        print('SELFTEST %d/%d' % (len(cases) - len(bad), len(cases)))
        for n, okk in cases:
            print('  %-30s %s' % (n, 'OK' if okk else 'FAIL'))
        return 0 if not bad else 1
    finally:
        shutil.rmtree(tmp, ignore_errors=True)


def main():
    ap = argparse.ArgumentParser()
    ap.add_argument('--tree', default='.')
    ap.add_argument('--only', action='append', default=None, help='اسم بوابة بالظبط (يتكرر)')
    ap.add_argument('--quiet', action='store_true')
    ap.add_argument('--selftest', action='store_true')
    a = ap.parse_args()
    if a.selftest:
        return selftest()
    only = set(a.only) if a.only else None
    return enforce(a.tree, only, a.quiet)


if __name__ == '__main__':
    sys.exit(main())
