#!/usr/bin/env python3
"""Release gate: a generated file is changed by its generator, never by hand.

Why: Integrity.kt carries a GENERATED header on line 4 and it was still edited by hand on
2026-12-13 — twice, once by an agent fixing a pin and once by an agent fixing the same pin the
other way. The next `sync_pins.py` run reverted both, so the tree only looked fixed in between.
A header is a comment; nobody reads it under pressure. This gate reads it for you.

`tools/gate/generated_files.tsv` is the register:  path<TAB>sha256<TAB>generator
A file whose bytes no longer match its recorded hash was changed without a regeneration, so the
gate fails and names both the file and the command that is allowed to change it. To accept a new
content, run the generator and record the new hash in the same commit.

Usage: gate_generated_files.py [--tree DIR] [--record] [--selftest]
  --record   rewrite the hashes from the tree (run it right after the generator, never by hand)
Exit 0 when every generated file matches its record, 1 otherwise.
"""
import hashlib
import os
import shutil
import sys
import tempfile

REGISTER = 'tools/gate/generated_files.tsv'


def sha(p):
    h = hashlib.sha256()
    with open(p, 'rb') as f:
        for b in iter(lambda: f.read(1 << 20), b''):
            h.update(b)
    return h.hexdigest()


def rows(root):
    p = os.path.join(root, REGISTER)
    if not os.path.isfile(p):
        return None
    out = []
    for i, line in enumerate(open(p, encoding='utf-8'), 1):
        line = line.rstrip('\n')
        if not line.strip() or line.lstrip().startswith('#'):
            continue
        parts = line.split('\t')
        out.append((parts[0], parts[1] if len(parts) > 1 else '',
                    parts[2] if len(parts) > 2 else '', i))
    return out


def check(root):
    """(ok, problems, measured)."""
    problems = []
    rs = rows(root)
    if rs is None:
        return False, ['REGISTER_MISSING ' + REGISTER], {'checked': 0, 'mismatch': 0}
    checked = mismatch = 0
    for path, want, gen, line in rs:
        full = os.path.join(root, path)
        if not want or not gen:
            problems.append('ROW_MALFORMED line %d (%s)' % (line, path))
            continue
        if not os.path.isfile(full):
            problems.append('GENERATED_MISSING %s (line %d)' % (path, line))
            continue
        checked += 1
        got = sha(full)
        if got != want:
            mismatch += 1
            problems.append('HAND_EDITED %s — %s… != %s… · regenerate with: %s'
                            % (path, got[:12], want[:12], gen))
    return not problems, problems, {'checked': checked, 'mismatch': mismatch}


def record(root):
    rs = rows(root) or []
    out = ['# path\tsha256\tgenerator — run the generator, then --record. Never edit the file.']
    for path, _want, gen, _line in rs:
        full = os.path.join(root, path)
        out.append('%s\t%s\t%s' % (path, sha(full) if os.path.isfile(full) else '', gen))
    open(os.path.join(root, REGISTER), 'w', encoding='utf-8').write('\n'.join(out) + '\n')
    print('recorded %d rows' % (len(out) - 1))


def selftest():
    """Plant each defect in a throwaway tree and prove the gate catches it."""
    src = os.path.dirname(os.path.dirname(os.path.dirname(os.path.abspath(__file__))))
    cases = []
    tmp = tempfile.mkdtemp()
    try:
        root = os.path.join(tmp, 'tree')
        os.makedirs(os.path.join(root, os.path.dirname(REGISTER)))
        gen = os.path.join(root, 'tools/sync_pins.py')
        os.makedirs(os.path.dirname(gen), exist_ok=True)
        open(gen, 'w').write('# stand-in\n')
        made = os.path.join(root, 'Integrity.kt')
        open(made, 'w', encoding='utf-8').write('val A = 1\n')

        # 1. no register at all
        ok, probs, _ = check(root)
        cases.append(('no register', ok is False and any(p.startswith('REGISTER_MISSING') for p in probs), probs[:1]))

        # 2. a recorded file that still matches passes
        open(os.path.join(root, REGISTER), 'w', encoding='utf-8').write(
            'Integrity.kt\t%s\ttools/sync_pins.py\n' % sha(made))
        ok, probs, m = check(root)
        cases.append(('recorded and clean', ok is True and m['checked'] == 1, probs[:1]))

        # 3. the hand edit: one character changed, generator not run
        open(made, 'w', encoding='utf-8').write('val A = 2\n')
        ok, probs, m = check(root)
        cases.append(('hand edited', ok is False and m['mismatch'] == 1
                      and any(p.startswith('HAND_EDITED Integrity.kt') and 'sync_pins.py' in p for p in probs),
                      probs[:1]))

        # 4. a generated file deleted from the tree
        os.remove(made)
        ok, probs, _ = check(root)
        cases.append(('generated missing', ok is False
                      and any(p.startswith('GENERATED_MISSING Integrity.kt') for p in probs), probs[:1]))

        # 5. --record accepts the new bytes, and the gate goes green only after that
        open(made, 'w', encoding='utf-8').write('val A = 3\n')
        record(root)
        ok, probs, m = check(root)
        cases.append(('recorded after regeneration', ok is True and m['checked'] == 1, probs[:1]))
    finally:
        shutil.rmtree(tmp, ignore_errors=True)
    bad = 0
    for name, passed, evidence in cases:
        print('%s %s %s' % ('SELFTEST_OK' if passed else 'SELFTEST_FAIL', name, evidence))
        bad += 0 if passed else 1
    print('SELFTEST %d/%d' % (len(cases) - bad, len(cases)))
    return 1 if bad else 0


def main(argv):
    if '--selftest' in argv:
        return selftest()
    root = argv[argv.index('--tree') + 1] if '--tree' in argv else '.'
    if '--record' in argv:
        record(root)
        return 0
    ok, problems, m = check(root)
    print('CHECKED=%d MISMATCH=%d' % (m['checked'], m['mismatch']))
    for x in problems:
        print('::error::' + x)
    print('PASS' if ok else 'FAIL')
    return 0 if ok else 1


if __name__ == '__main__':
    sys.exit(main(sys.argv[1:]))
