#!/usr/bin/env python3
"""Release gate: no workflow file under .github/workflows/ repeats a key in the same mapping.

Why (2026-12-21, measured): `gates.yml` carried `cancel-in-progress: true` twice inside
`concurrency` — once after the 2026-12-13 decision and once after the 2026-12-21 decision.
GitHub refuses a workflow file with a duplicate key in one mapping. It does not say so in a
step: the run is named after the file path instead of the workflow `name`, `jobs = 0`, and the
conclusion is `failure`. Ten runs (five pushes on two branches) "failed" that way while no gate
ran at all — and a `failure` with no gate name reads like a red gate, not like a dead file.

A workflow that cannot be parsed is worse than a red gate: it produces no gate line, no log and
no name to chase. This gate makes that state a named FAIL.

Usage: gate_workflow_dup_keys.py [--tree DIR] [--selftest]
Exit 0 when every workflow file has one key per mapping, 1 otherwise.
"""
import glob
import os
import sys

KEY = None
import re
KEY_RE = re.compile(r'^(\s*)((?:-\s+)*)([A-Za-z0-9_.\-]+)\s*:(\s|$)')
BLOCK_RE = re.compile(r':\s*[|>][-+0-9]*\s*(#.*)?$')


def _lines(text):
    """(lineno, raw_indent, item_indent, key) for every mapping key, block scalars skipped.

    raw_indent is the leading-space count; item_indent is where the key really sits once a
    `- ` sequence marker is counted (a list item opens a fresh mapping)."""
    out = []
    skip_deeper_than = None  # indent of the key that opened a block scalar
    for n, raw in enumerate(text.split('\n'), 1):
        if skip_deeper_than is not None:
            if raw.strip() == '' or (len(raw) - len(raw.lstrip(' '))) > skip_deeper_than:
                continue
            skip_deeper_than = None
        if not raw.strip() or raw.lstrip().startswith('#'):
            continue
        m = KEY_RE.match(raw)
        if not m:
            continue
        raw_indent = len(m.group(1))
        item_indent = raw_indent + 2 * m.group(2).count('-')
        out.append((n, raw_indent, item_indent, m.group(3), bool(m.group(2))))
        if BLOCK_RE.search(raw):
            skip_deeper_than = raw_indent
    return out


def dup_keys(path):
    """[(lineno, key, first_lineno)] for keys repeated inside one mapping."""
    found = []
    stack = []
    for n, raw_indent, item_indent, key, is_item in _lines(open(path, encoding='utf-8').read()):
        # a `- key:` starts a new mapping: everything from the previous item at this
        # indent belongs to that item and must not be compared with this one.
        while stack and stack[-1][0] > item_indent:
            stack.pop()
        if is_item:
            while stack and stack[-1][0] >= raw_indent:
                stack.pop()
        if stack and stack[-1][0] == item_indent and stack[-1][1] == key:
            found.append((n, key, stack[-1][2]))
            continue
        stack.append((item_indent, key, n))
    return found


def scan(tree):
    files = sorted(glob.glob(os.path.join(tree, '.github', 'workflows', '*.yml')) +
                   glob.glob(os.path.join(tree, '.github', 'workflows', '*.yaml')))
    bad = 0
    for f in files:
        rel = os.path.relpath(f, tree).replace(os.sep, '/')
        for n, key, first in dup_keys(f):
            bad += 1
            print('WORKFLOW_DUP_KEY %s:%d — «%s» مكرر، أول مرة في السطر %d' % (rel, n, key, first))
    print('WORKFLOW_DUP_KEYS files=%d dup=%d' % (len(files), bad))
    return bad, len(files)


def selftest():
    import tempfile
    d = tempfile.mkdtemp()
    os.makedirs(os.path.join(d, '.github', 'workflows'))
    good = os.path.join(d, '.github', 'workflows', 'good.yml')
    bad = os.path.join(d, '.github', 'workflows', 'bad.yml')
    open(good, 'w', encoding='utf-8').write(
        'name: ok\non:\n  push:\nconcurrency:\n  group: g\n  cancel-in-progress: true\n'
        'jobs:\n  a:\n    runs-on: ubuntu-latest\n    steps:\n      - name: s\n'
        '        run: |\n          echo "x:"\n          echo "y:"\n'
        '      - name: t\n        run: echo done\n')
    open(bad, 'w', encoding='utf-8').write(
        'name: bad\nconcurrency:\n  group: g\n  cancel-in-progress: true\n'
        '  cancel-in-progress: true\njobs:\n  a:\n    runs-on: ubuntu-latest\n')
    # the block scalar in good.yml carries lines that look like keys — they must not count.
    rc_bad, _ = scan(d)
    ok = (rc_bad == 1)
    print('SELFTEST dup_found=%d expected=1 %s' % (rc_bad, 'OK' if ok else 'FAIL'))
    import shutil
    shutil.rmtree(d, ignore_errors=True)
    return ok


def main():
    args = sys.argv[1:]
    if '--selftest' in args:
        return 0 if selftest() else 1
    tree = '.'
    if '--tree' in args:
        tree = args[args.index('--tree') + 1]
    bad, _ = scan(tree)
    return 0 if bad == 0 else 1


if __name__ == '__main__':
    sys.exit(main())
