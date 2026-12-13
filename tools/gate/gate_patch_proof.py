#!/usr/bin/env python3
"""Release gate: a patch counts as applied only when it applied and the result compiles.

`git apply --check` answers "does the diff look applicable", not "is the result runnable". Six
defect classes passed it on 2026-12-13, including a patch whose code did not compile. This gate
builds a throwaway repository, and proves tools/patch_proof.sh separates the two:
  - a patch that applies and compiles                => exit 0
  - a patch that applies and does NOT compile        => exit 1   (--check alone would accept it)
  - a patch that does not apply                      => exit 1
  - a missing base                                   => exit 1

Usage: gate_patch_proof.py [--selftest]
Exit 0 when the script behaves in every planted case, 1 otherwise.
"""
import os
import shutil
import subprocess
import sys
import tempfile

SCRIPT = 'tools/patch_proof.sh'

GOOD = '''--- a/mod.py
+++ b/mod.py
@@ -1 +1 @@
-x = 1
+x = 2
'''

BREAKS = '''--- a/mod.py
+++ b/mod.py
@@ -1 +1 @@
-x = 1
+def (:
'''

# The context line must really be absent: a patch whose context still matches applies at an
# offset, and git is happy to do that. The first version of this case used the right context with
# a wrong line number, it applied, and the case proved nothing (selftest 3/4 caught it).
NOPE = '''--- a/mod.py
+++ b/mod.py
@@ -1 +1 @@
-y = 9
+y = 8
'''


def sh(args, cwd=None):
    return subprocess.run(args, cwd=cwd, capture_output=True, text=True)


def build(tmp):
    repo = os.path.join(tmp, 'repo')
    os.makedirs(repo)
    sh(['git', 'init', '-q', repo])
    sh(['git', '-C', repo, 'config', 'user.email', 't@t'])
    sh(['git', '-C', repo, 'config', 'user.name', 't'])
    open(os.path.join(repo, 'mod.py'), 'w').write('x = 1\n')
    sh(['git', '-C', repo, 'add', 'mod.py'])
    sh(['git', '-C', repo, 'commit', '-qm', 'base'])
    return repo, sh(['git', '-C', repo, 'rev-parse', 'HEAD']).stdout.strip()


def case(script, repo, base, name, body):
    p = os.path.join(repo, '..', name + '.patch')
    open(p, 'w').write(body)
    r = sh(['bash', script, p, base, '--repo', repo])
    return r.returncode, (r.stdout + r.stderr).strip().splitlines()


def main(argv):
    src = os.path.dirname(os.path.dirname(os.path.dirname(os.path.abspath(__file__))))
    script = os.path.join(src, SCRIPT)
    if not os.path.isfile(script):
        print('::error::SCRIPT_MISSING ' + SCRIPT)
        print('FAIL')
        return 1
    tmp = tempfile.mkdtemp()
    bad = 0
    try:
        repo, base = build(tmp)
        cases = [
            ('applies and compiles', 'good', GOOD, 0),
            ('applies and breaks py_compile', 'breaks', BREAKS, 1),
            ('does not apply', 'nope', NOPE, 1),
        ]
        for label, name, body, want in cases:
            rc, out = case(script, repo, base, name, body)
            ok = rc == want
            print('%s %s rc=%d want=%d %s' % ('SELFTEST_OK' if ok else 'SELFTEST_FAIL',
                                              label, rc, want, out[-1] if out else ''))
            bad += 0 if ok else 1
        # a base that does not exist
        r = sh(['bash', script, os.path.join(tmp, 'good.patch'), 'deadbeef' * 5, '--repo', repo])
        ok = r.returncode != 0
        print('%s missing base rc=%d want!=0' % ('SELFTEST_OK' if ok else 'SELFTEST_FAIL', r.returncode))
        bad += 0 if ok else 1
        print('SELFTEST %d/%d' % (4 - bad, 4))
    finally:
        shutil.rmtree(tmp, ignore_errors=True)
    print('PASS' if bad == 0 else 'FAIL')
    return 0 if bad == 0 else 1


if __name__ == '__main__':
    sys.exit(main(sys.argv[1:]))
