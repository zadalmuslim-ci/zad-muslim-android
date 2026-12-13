#!/usr/bin/env python3
"""Release gate: the shard exit rule really fails a shard that failed.

Why: on run 49109171256 shard 1/20 printed `SHARD_FAIL=11` and the job still went green, so
"18/20 succeeded" meant "18 finished". The rule now lives in tools/shard_exit_gate.sh and the
workflow calls it; this gate plants the inputs and checks the script's exit code, so the rule
cannot rot back into an `exit 0`.

Each case writes a shard_numbers.txt into a throwaway directory, runs the script, and asserts the
exit code. The script is executed, not parsed: a text check would pass on a script that never
reaches the exit it claims.

Usage: gate_shard_exit.py [--selftest]
Exit 0 when the rule holds for every planted case, 1 otherwise.
"""
import os
import shutil
import subprocess
import sys
import tempfile

SCRIPT = 'tools/shard_exit_gate.sh'


def run(script, numbers):
    d = tempfile.mkdtemp()
    try:
        if numbers is not None:
            open(os.path.join(d, 'shard_numbers.txt'), 'w', encoding='utf-8').write(numbers)
        p = subprocess.run(['bash', script, d], capture_output=True, text=True)
        return p.returncode, (p.stdout + p.stderr).strip()
    finally:
        shutil.rmtree(d, ignore_errors=True)


def main(argv):
    src = os.path.dirname(os.path.dirname(os.path.dirname(os.path.abspath(__file__))))
    script = os.path.join(src, SCRIPT)
    if not os.path.isfile(script):
        print('::error::SCRIPT_MISSING ' + SCRIPT)
        print('FAIL')
        return 1
    cases = [
        # (name, shard_numbers.txt contents or None, expected exit code)
        ('green shard', 'RAN=22 PASS=22 FAIL=0 NO_XML=0 SKIPPED=0\n', 0),
        ('eleven failures', 'RAN=22 PASS=11 FAIL=11 NO_XML=0 SKIPPED=1\n', 1),
        ('nine failures', 'RAN=22 PASS=13 FAIL=9 NO_XML=0 SKIPPED=0\n', 1),
        ('zero xml', 'RAN=0 PASS=0 FAIL=0 NO_XML=22 SKIPPED=0\n', 1),
        ('no counters file', None, 1),
        ('counters without FAIL', 'RAN=22 PASS=22 SKIPPED=0\n', 1),
    ]
    bad = 0
    for name, numbers, want in cases:
        rc, out = run(script, numbers)
        ok = rc == want
        print('%s %s rc=%d want=%d %s' % ('SELFTEST_OK' if ok else 'SELFTEST_FAIL', name, rc, want,
                                          out.splitlines()[0] if out else ''))
        bad += 0 if ok else 1
    print('SELFTEST %d/%d' % (len(cases) - bad, len(cases)))
    print('PASS' if bad == 0 else 'FAIL')
    return 0 if bad == 0 else 1


if __name__ == '__main__':
    sys.exit(main(sys.argv[1:]))
