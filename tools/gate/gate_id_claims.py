#!/usr/bin/env python3
"""Release gate: a gate number belongs to one owner and one purpose.

Why: two agents wrote a different gate under the same number (G228) on 2026-12-13. Both trees
were green on their own; merged, one gate silently replaced the other. Counting duplicates inside
one tree (R21) cannot see that, because each agent's tree is clean.

The claim file `tools/gate/gate_id_claims.tsv` is the allocation register:
    id<TAB>owner<TAB>purpose<TAB>date
A number is taken by writing a row before using it. This gate fails when:
  - two rows share an id with a different owner or purpose  (the G228 collision)
  - a registered gate id has no row                          (unclaimed number)
  - a row names an id that no gate registers                 (stale claim)

Usage: gate_id_claims.py [--tree DIR] [--selftest]
Exit 0 when the register and the tree agree, 1 otherwise.
"""
import os
import re
import shutil
import sys
import tempfile

CLAIMS = 'tools/gate/gate_id_claims.tsv'
BLOCKS = 'tools/gate/gate_id_blocks.tsv'
GATES = 'tools/gates.py'
GATE_DIR = 'tools/gate'

# A registered id is either a tuple entry in the registry list or a gate function.
# G\d{3,4}: G1000+ is a real gate number (G1000 shipped in the selfcheck module). A \d{3}-only
# pattern skipped it entirely, so a four digit number could be taken twice with nothing to see.
# The third element is not always a quoted string: GATES.append(("G227", _g227.NAME, _g227.gate))
# has no quote after the id, and a pattern that required one missed 23 registrations (90 seen, 113 real).
REG_RE = re.compile(r'\("(G\d{3,4})"\s*,')
DEF_RE = re.compile(r'^def (G\d{3,4})\(', re.M)


def registered_ids(root):
    """{id: [files that declare it]} from the registry list and the gate functions."""
    out = {}
    for rel in [GATES] + sorted(
        os.path.join(GATE_DIR, n) for n in os.listdir(os.path.join(root, GATE_DIR))
        if n.endswith('.py')
    ):
        p = os.path.join(root, rel)
        if not os.path.isfile(p):
            continue
        src = open(p, encoding='utf-8').read()
        for gid in set(REG_RE.findall(src)) | set(DEF_RE.findall(src)):
            out.setdefault(gid, []).append(rel)
    return out



def block_overlaps(root):
    """[(a, b, lo, hi)] where two owners were given overlapping ranges.

    Two owners on the same range is the same defect as two owners on the same number, one level up:
    neither can be told apart by the gate, so both look legal.
    """
    bl = blocks(root) or {}
    names = [n for n in bl if n != 'pre-2026-12-13']
    out = []
    for i, a in enumerate(names):
        for b in names[i + 1:]:
            # مالك ممكن يكون له أكتر من نطاق (2026-12-14) — بنقارن كل نطاق بكل نطاق
            for lo1, hi1 in bl[a]:
                for lo2, hi2 in bl[b]:
                    lo, hi = max(lo1, lo2), min(hi1, hi2)
                    if lo <= hi:
                        out.append((a, b, lo, hi))
    return out


def blocks(root):
    """{owner: (first, last)} — the range an owner may take a number from."""
    p = os.path.join(root, BLOCKS)
    if not os.path.isfile(p):
        return None
    # 2026-12-14: المالك ممكن يكون له **أكتر من بلوك** (main أدّى G690-G699 لمالك عنده G360-G379
    # أصلًا). الخريطة القديمة كانت `out[owner] = (lo, hi)` فالسطر التاني بيمسح الأول، والرقم
    # الجديد بيطلع OUT_OF_BLOCK. بقت قايمة نطاقات، والفحص بيقبل أي نطاق للمالك.
    out = {}
    for line in open(p, encoding='utf-8'):
        line = line.strip()
        if not line or line.startswith('#'):
            continue
        parts = line.split('\t')
        if len(parts) == 3 and parts[1].isdigit() and parts[2].isdigit():
            out.setdefault(parts[0], []).append((int(parts[1]), int(parts[2])))
    return out

def claims(root):
    """[(id, owner, purpose, date, lineno)] from the register."""
    p = os.path.join(root, CLAIMS)
    if not os.path.isfile(p):
        return None
    rows = []
    for i, line in enumerate(open(p, encoding='utf-8'), 1):
        line = line.rstrip('\n')
        if not line.strip() or line.lstrip().startswith('#'):
            continue
        parts = line.split('\t')
        if len(parts) < 4:
            rows.append((None, None, None, None, i))
            continue
        rows.append((parts[0], parts[1], parts[2], parts[3], i))
    return rows


def _base(root):
    """جذر سجل التخصيص: الشجرة لو فيها tools/gate، وإلا مجلد الوحدة نفسه.
    2026-12-13: الشجرة المصنوعة في gates.py --selftest مالهاش tools/gate خالص،
    فالبوابة كانت بتطلع BROKEN بـFileNotFoundError بدل ما تقيس."""
    if os.path.isdir(os.path.join(root, GATE_DIR)):
        return root
    return os.path.dirname(os.path.dirname(os.path.dirname(os.path.abspath(__file__))))


def check(root):
    """(ok, problems, measured)."""
    root = _base(root)
    problems = []
    reg = registered_ids(root)
    rows = claims(root)
    if rows is None:
        return False, ['CLAIMS_MISSING ' + CLAIMS], {'registered': len(reg), 'claims': 0}
    by_id = {}
    for gid, owner, purpose, date, line in rows:
        if gid is None:
            problems.append('CLAIM_MALFORMED line %d' % line)
            continue
        by_id.setdefault(gid, []).append((owner, purpose, line))
    for gid, owners in sorted(by_id.items()):
        if len(owners) > 1:
            seen = {(o, p) for o, p, _ in owners}
            if len(seen) > 1:
                problems.append('CLAIM_DUPLICATE %s claimed %d times: %s'
                                % (gid, len(owners), ' | '.join('%s/%s' % (o, p) for o, p, _ in owners)))
    bl = blocks(root)
    for a, b, lo, hi in block_overlaps(root):
        problems.append('BLOCK_OVERLAP %s and %s both own G%d-G%d' % (a, b, lo, hi))
    if bl is not None:
        for gid, owners in sorted(by_id.items()):
            for owner, purpose, line in owners:
                if owner not in bl:
                    problems.append('OWNER_WITHOUT_BLOCK %s owner=%s (line %d) — give the owner a row in %s'
                                    % (gid, owner, line, BLOCKS))
                # An owner is an agent id, or one of the two reserved names. A descriptive name
                # ("redtests", "a11y-agent") collides with the real owner's row and looks like a
                # block conflict, so it is a defect on its own.
                if owner not in ('main', 'pre-2026-12-13') and not owner.startswith('agent-'):
                    problems.append('OWNER_NOT_AN_ID %s owner=%s (line %d) — an owner is agent-… , main or pre-2026-12-13'
                                    % (gid, owner, line))
        for gid, owners in sorted(by_id.items()):
            num = int(gid[1:])
            for owner, purpose, line in owners:
                if owner in bl:
                    ranges = bl[owner]
                    if not any(lo <= num <= hi for lo, hi in ranges):
                        problems.append('OUT_OF_BLOCK %s owner=%s block=%s (line %d)'
                                        % (gid, owner, ' · '.join('G%d-G%d' % r for r in ranges), line))
    for gid in sorted(reg):
        if gid not in by_id:
            problems.append('UNCLAIMED %s registered in %s' % (gid, ','.join(reg[gid])))
    # Staleness is only decidable for owners whose gates live on this branch. A claim from another
    # owner describes a gate on their branch; calling it stale here would be a false positive.
    local = {'main', 'pre-2026-12-13'}
    for gid in sorted(by_id):
        if gid in reg:
            continue
        if any(o in local for o, _, _ in by_id[gid]):
            problems.append('STALE_CLAIM %s claimed but no gate registers it' % gid)
    measured = {'registered': len(reg), 'claims': len(by_id)}
    return not problems, problems, measured



def remote_claims(root):
    """{id: {(owner, purpose): [refs]}} across every local and remote branch that carries the register.

    A claim written on one branch is invisible to another branch's tree, so two agents can take the
    same number and both trees stay clean (G219/G220 did exactly that on 2026-12-13). Union the
    register over the refs and the collision shows up before the merge, not after.
    """
    import subprocess
    def git(*a):
        return subprocess.run(['git', '-C', root] + list(a), capture_output=True, text=True)
    refs = []
    for pat in ('refs/heads', 'refs/remotes'):
        r = git('for-each-ref', '--format=%(refname:short)', pat)
        refs += [x for x in r.stdout.split() if x and not x.endswith('/HEAD')]
    out = {}
    for ref in refs:
        r = git('show', '%s:%s' % (ref, CLAIMS))
        if r.returncode != 0:
            continue
        for line in r.stdout.splitlines():
            line = line.strip()
            if not line or line.startswith('#'):
                continue
            parts = line.split('\t')
            if len(parts) < 4:
                continue
            out.setdefault(parts[0], {}).setdefault((parts[1], parts[2]), []).append(ref)
    return out, refs


def check_remote(root):
    """(ok, problems, measured) for the cross-branch view."""
    problems = []
    table, refs = remote_claims(root)
    for gid, owners in sorted(table.items()):
        if len(owners) > 1:
            problems.append('CLAIM_CROSS_BRANCH %s: %s' % (
                gid, ' | '.join('%s/%s on %s' % (o, p, ','.join(sorted(set(r))[:3]))
                                for (o, p), r in sorted(owners.items()))))
    return not problems, problems, {'ids': len(table), 'refs': len(refs)}

def _seed(root, ids):
    with open(os.path.join(root, CLAIMS), 'w', encoding='utf-8') as f:
        f.write('# id\towner\tpurpose\tdate — write a row before using a number\n')
        for gid in sorted(ids):
            f.write('%s\tpre-2026-12-13\tregistered before the register existed\t2026-12-13\n' % gid)


def selftest():
    """Plant each defect in a throwaway tree and prove the gate catches it."""
    src = os.path.dirname(os.path.dirname(os.path.dirname(os.path.abspath(__file__))))
    cases = []
    tmp = tempfile.mkdtemp()
    try:
        root = os.path.join(tmp, 'tree')
        os.makedirs(os.path.join(root, GATE_DIR))
        shutil.copy(os.path.join(src, GATES), os.path.join(root, GATES))
        for n in os.listdir(os.path.join(src, GATE_DIR)):
            if n.endswith('.py'):
                shutil.copy(os.path.join(src, GATE_DIR, n), os.path.join(root, GATE_DIR, n))
        reg = registered_ids(root)

        # 1. no register at all
        ok, probs, _ = check(root)
        cases.append(('no register', ok is False and any(p.startswith('CLAIMS_MISSING') for p in probs), probs[:1]))

        # 2. a clean register passes
        _seed(root, reg)
        ok, probs, m = check(root)
        cases.append(('seeded register', ok is True, probs[:2]))

        # 3. the G228 collision: the same number claimed by two owners
        p = os.path.join(root, CLAIMS)
        first = sorted(reg)[0]
        open(p, 'a', encoding='utf-8').write(
            '%s\tagent-b\tأيقونات غير متمايزة\t2026-12-13\n' % first)
        ok, probs, _ = check(root)
        cases.append(('duplicate claim', ok is False
                      and any(x.startswith('CLAIM_DUPLICATE ' + first) for x in probs), probs[:2]))

        # 4. an unclaimed registered number
        lines = [l for l in open(p, encoding='utf-8') if not l.startswith(first + '\t')]
        open(p, 'w', encoding='utf-8').writelines(lines)
        ok, probs, _ = check(root)
        cases.append(('unclaimed id', ok is False
                      and any(x.startswith('UNCLAIMED ' + first) for x in probs), probs[:1]))

        # 5. a stale claim for a number no gate uses. Pick a number the tree really does not use:
        # a hardcoded one can already be registered, and then this case would plant a duplicate
        # instead of a stale claim and prove nothing.
        free = next('G%03d' % n for n in range(900, 1000) if 'G%03d' % n not in reg)
        # The owner must be one whose gates live on this branch, otherwise the new staleness scope
        # skips the row and the case proves nothing (this exact slip shipped a 4/5 once).
        open(p, 'a', encoding='utf-8').write('%s\tmain\tلا بوابة بهذا الرقم\t2026-12-13\n' % free)
        ok, probs, _ = check(root)
        cases.append(('stale claim', ok is False
                      and any(x.startswith('STALE_CLAIM ' + free) for x in probs), probs[:1]))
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
    root = '.'
    if '--tree' in argv:
        root = argv[argv.index('--tree') + 1]
    ok, problems, m = check(root)
    print('CLAIMED=%d REGISTERED=%d' % (m['claims'], m['registered']))
    if '--remote' in argv:
        rok, rproblems, rm = check_remote(root)
        print('CROSS_BRANCH_IDS=%d REFS=%d' % (rm['ids'], rm['refs']))
        problems += rproblems
        ok = ok and rok
    for x in problems:
        print('::error::' + x)
    print('PASS' if ok else 'FAIL')
    return 0 if ok else 1


if __name__ == '__main__':
    sys.exit(main(sys.argv[1:]))
