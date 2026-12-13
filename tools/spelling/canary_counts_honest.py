#!/usr/bin/env python3
# -*- coding: utf-8 -*-
"""Canary: zero audited books is MISSING, never a clean pass.

The old run printed 511/511 because a skipped book still counted as done. This canary runs the
corrector twice: once with nothing to audit (must exit 2 and say MISSING) and once on a real
book (must audit at least one). A tool that says "0 findings" when it read nothing is the bug.
"""
# Gate ID: G382 (block G380-G399)
import os, subprocess, sys, tempfile, glob

HERE = os.path.dirname(os.path.abspath(__file__))
TREE = os.environ.get('ZAD_TREE', os.path.abspath(os.path.join(HERE, '..', '..')))
fail = 0

# 1) empty corpus -> MISSING, exit 2
tmp = tempfile.mkdtemp()
os.makedirs(os.path.join(tmp, 'app/src/main/assets/vol/data/oi_lz'))
os.makedirs(os.path.join(tmp, 'tools/spelling'))
for f in ('rule_corrector.py', 'quran_guard.py', 'quran_literal.py', 'gate_quran_guard.py'):
    open(os.path.join(tmp, 'tools/spelling', f), 'w').write(open(os.path.join(HERE, f), encoding='utf-8').read())
TREE_ROOT = os.path.abspath(os.path.join(HERE, '..', '..'))
for f in ('tools/spell_pairs.json', 'spelling_log.csv'):
    open(os.path.join(tmp, f), 'w').write(open(os.path.join(TREE_ROOT, f), encoding='utf-8').read())
env = dict(os.environ, ZAD_TREE=tmp, BUDGET='5')
r = subprocess.run([sys.executable, os.path.join(tmp, 'tools/spelling/rule_corrector.py')],
                   capture_output=True, text=True, env=env, timeout=60)
ok = r.returncode == 2 and 'MISSING' in r.stdout
print(('PASS' if ok else 'FAIL'), '| empty corpus -> exit %d, MISSING %s' % (r.returncode, 'MISSING' in r.stdout))
fail += 0 if ok else 1

# 2) a real tree -> at least one book audited
env2 = dict(os.environ, ZAD_TREE=TREE, BUDGET='20', ZAD_STATE=os.path.join(tmp, 'state_real.json'))
r2 = subprocess.run([sys.executable, os.path.join(HERE, 'rule_corrector.py')],
                    capture_output=True, text=True, env=env2, timeout=120)
line = [l for l in r2.stdout.splitlines() if l.startswith('audited=')]
n = int(line[0].split()[0].split('=')[1]) if line else 0
ok2 = n > 0
print(('PASS' if ok2 else 'FAIL'), '| real tree audited %d books' % n)
fail += 0 if ok2 else 1

print('CANARY', 'PASS' if fail == 0 else 'FAIL (%d)' % fail)
sys.exit(1 if fail else 0)
