#!/usr/bin/env python3
# -*- coding: utf-8 -*-
"""Run every canary in this directory. Each one plants its own defect and must fail on it."""
import glob, os, subprocess, sys
HERE = os.path.dirname(os.path.abspath(__file__))
fail = 0
files = sorted(glob.glob(os.path.join(HERE, 'canary_*.py'))) + sorted(glob.glob(os.path.join(HERE, '..', 'canary_*.py')))
for f in files:
    r = subprocess.run([sys.executable, f], capture_output=True, text=True, timeout=300)
    last = [l for l in r.stdout.strip().splitlines() if l.strip()][-1:] or ['<no output>']
    print('%-34s exit=%d  %s' % (os.path.basename(f), r.returncode, last[0]))
    if r.returncode != 0:
        fail += 1
        print(r.stdout[-600:])
print('SELFTEST', 'PASS' if fail == 0 else 'FAIL (%d)' % fail)
sys.exit(1 if fail else 0)
