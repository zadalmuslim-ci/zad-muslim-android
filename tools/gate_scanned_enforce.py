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
import re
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


SCANNED_NUM = re.compile(r'SCANNED=(\d+)')
EMPTY_OK_RE = re.compile(r'EMPTY_OK=([^\s·،]+)')


def enforce(tree, only=None, quiet=False):
    gates = gate_files(tree, only)
    silent, ok, zero_declared, zero_silent, timed_out = [], [], [], [], []
    for g in gates:
        out, rc = run_gate(g, tree)
        name = os.path.basename(g)
        if rc == -9:
            timed_out.append(name)
            continue
        m = SCANNED_NUM.search(out)
        if m is None:
            # مفيش `SCANNED=<رقم>` — التوكن وحده مش كفاية: `SCANNED=` بلا رقم = مش مقيس.
            silent.append(name)
            continue
        n = int(m.group(1))
        if n > 0:
            ok.append(name)
            continue
        # SCANNED=0: مسموح **بإعلان**، مش بالصمت.
        e = EMPTY_OK_RE.search(out)
        reason = (e.group(1) if e else '').strip()
        if reason and reason not in ('-', '—', '0', 'None', 'null'):
            zero_declared.append(name)
        else:
            zero_silent.append(name)
    print('SCANNED=%d' % len(gates))
    print('SCANNED_ENFORCE gates=%d with_SCANNED=%d zero_declared=%d zero_silent=%d without=%d timeout=%d'
          % (len(gates), len(ok), len(zero_declared), len(zero_silent), len(silent), len(timed_out)))
    for n in silent:
        print('::error::بوابة بتحكم بلا SCANNED=: %s' % n)
    for n in zero_silent:
        print('::error::بوابة عدّادها صفر بلا EMPTY_OK=<سبب>: %s — صفر مدخل مش نجاح' % n)
    if not quiet:
        for n in ok:
            print('  OK      %s' % n)
        for n in zero_declared:
            print('  EMPTY_OK %s' % n)
        for n in timed_out:
            print('  TIMEOUT %s' % n)
    verdict = 'PASS' if not (silent or zero_silent) else 'FAIL'
    print('SCANNED_ENFORCE %s' % verdict)
    return 0 if verdict == 'PASS' else 1


def selftest():
    tmp = tempfile.mkdtemp(prefix='scanned-')
    try:
        t = os.path.join(tmp, 'tree')
        g = os.path.join(t, 'tools/gate')
        os.makedirs(g)

        def mk(name, body):
            open(os.path.join(g, name), 'w', encoding='utf-8').write(body)

        # عدّاد موجب ⇒ PASS
        mk('gate_good.py', 'import sys\nprint("SCANNED=3")\nprint("GOOD PASS")\nsys.exit(0)\n')
        # بلا SCANNED خالص ⇒ FAIL
        mk('gate_silent.py', 'import sys\nprint("SILENT PASS")\nsys.exit(0)\n')
        # SCANNED= بلا رقم ⇒ FAIL (التوكن وحده مش قياس)
        mk('gate_nodigit.py', 'import sys\nprint("SCANNED=")\nprint("NODIGIT PASS")\nsys.exit(0)\n')
        # SCANNED=0 بلا إعلان ⇒ FAIL
        mk('gate_zero.py', 'import sys\nprint("SCANNED=0")\nprint("ZERO PASS")\nsys.exit(0)\n')
        # SCANNED=0 مع EMPTY_OK=<سبب> ⇒ PASS
        mk('gate_zero_ok.py',
           'import sys\nprint("SCANNED=0")\nprint("EMPTY_OK=الشجرة بلا ملفات مصادر في هذا الفحص")\n'
           'print("ZERO_DECLARED PASS")\nsys.exit(0)\n')
        # SCANNED=0 مع EMPTY_OK= فاضي ⇒ FAIL (الإعلان لازم يقول سبب)
        mk('gate_zero_emptyok.py',
           'import sys\nprint("SCANNED=0")\nprint("EMPTY_OK=")\nprint("ZERO_EMPTY PASS")\nsys.exit(0)\n')
        cases = [
            ('gate_with_scanned_passes', {'gate_good.py'}, 0),
            ('gate_without_scanned_fails', {'gate_silent.py'}, 1),
            ('scanned_token_without_digit_fails', {'gate_nodigit.py'}, 1),
            ('scanned_zero_without_empty_ok_fails', {'gate_zero.py'}, 1),
            ('scanned_zero_with_empty_ok_passes', {'gate_zero_ok.py'}, 0),
            ('scanned_zero_with_empty_reason_fails', {'gate_zero_emptyok.py'}, 1),
            ('mixed_set_fails', {'gate_good.py', 'gate_zero.py'}, 1),
        ]
        good = 0
        for name, only, want in cases:
            rc = enforce(t, only=only, quiet=True)
            hit = rc == want
            good += 1 if hit else 0
            print('  %-40s rc=%d (متوقع %d) %s' % (name, rc, want, 'OK' if hit else 'FAIL'))
        print('SELFTEST %d/%d' % (good, len(cases)))
        return 0 if good == len(cases) else 1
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
