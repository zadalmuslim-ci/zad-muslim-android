#!/usr/bin/env python3
"""Release gate: no tool script decides from a `grep ... | head`.

Why: on 2026-12-13 a report was built on `grep -n ... | head -20`. The match that mattered was
number 21, so the answer came back "there is none" and that answer reached the user. A truncated
result treated as a complete one is not a small mistake: it reads exactly like a measurement.

`| head` is fine to look at output. It is not fine inside a tool script, where the output is the
answer. Use a counter (`grep -c`) or drop the head.

Usage: gate_grep_head.py [--tree DIR] [--selftest]
Exit 0 when no tool script pipes grep into head, 1 otherwise.
"""
import os
import re
import shutil
import sys
import tempfile

# grep ... | head  (also  grep ... | tail)
# 2026-12-14 (قرار main): `head` ممنوع مطلقًا — بيخفي مطابقات لاحقة وترتيبها مش مضمون.
# `tail -1` على سجل آخر-كتابة-بتكسب حتمي، بس «حتمي» مش «واضح»: يعدي بس بسطر في
# `grep_head_allow.tsv` مكتوب فيه السبب (`path:line<TAB>السبب`). غير كده أحمر.
BAD = re.compile(r'grep\b[^\n|]*\|\s*head\b')
TAIL = re.compile(r'grep\b[^\n|]*\|\s*tail\b')
# 2026-12-14 (قرار main، بدليل من الليلة): النطاق `tools` + `.github`.
# السبب: خطوات الشِل جوّه الـworkflows هي نفس الصنف — أمر بيطلّع إجابة والإجابة بتتخد كحقيقة.
# (في نفس الليلة: `ls` رجّع 2 وقتل خطوة، و`$NF` قرا العمود الغلط، والرقم اللي طلع اتاخد كقياس.)
# بره النطاق: `app/` و`content/` — القاعدة دي بتقرا سكربتات شِل/بايثون، والكوتلن مش من مدخلاتها.
SCAN_DIRS = ('tools', '.github')
SCAN_EXT = ('.sh', '.py', '.bash', '.yml', '.yaml')  # الـworkflows نفسها: خطوة `run:` شِل
ALLOW = 'tools/gate/grep_head_allow.tsv'
SELF = 'tools/gate/gate_grep_head.py'   # the gate quotes the pattern; scanning itself always hits


def _files(root):
    for d in SCAN_DIRS:
        base = os.path.join(root, d)
        for cur, _dirs, names in os.walk(base):
            for n in names:
                if n.endswith(SCAN_EXT):
                    yield os.path.join(cur, n)


def _allowed(root):
    p = os.path.join(root, ALLOW)
    if not os.path.isfile(p):
        return set()
    out = set()
    for line in open(p, encoding='utf-8'):
        line = line.strip()
        if line and not line.startswith('#'):
            parts = line.split('\t')
            out.add(parts[0].strip())
            if len(parts) > 1 and not parts[1].strip():
                continue  # سطر استثناء بلا سبب مش استثناء
    return out


def check(root):
    problems = []
    allow = _allowed(root)
    scanned = 0
    for full in _files(root):
        rel = os.path.relpath(full, root).replace(os.sep, '/')
        if rel in allow or rel == SELF:
            continue
        scanned += 1
        for i, line in enumerate(open(full, encoding='utf-8', errors='replace'), 1):
            # Prose is not a command: a comment or a docstring may quote the pattern (this gate does).
            stripped = line.lstrip()
            if stripped.startswith(('#', '"""', "'''", '*')):
                continue
            # A registry row is a description, not a command: ("G238","grep | head ...",G238)
            if re.match(r'\s*\("G\d{3}",', line):
                continue
            if BAD.search(line):
                problems.append('GREP_HEAD %s:%d — %s' % (rel, i, line.strip()[:120]))
            elif TAIL.search(line) and ('%s:%d' % (rel, i)) not in allow:
                problems.append('GREP_TAIL %s:%d — %s  (مسموح بس بسطر في %s بسبب مكتوب)'
                                % (rel, i, line.strip()[:100], ALLOW))
    return not problems, problems, {'scanned': scanned}


def selftest():
    src = os.path.dirname(os.path.dirname(os.path.dirname(os.path.abspath(__file__))))
    cases = []
    tmp = tempfile.mkdtemp()
    try:
        root = os.path.join(tmp, 'tree')
        os.makedirs(os.path.join(root, 'tools', 'gate'))
        # clean: a counter, no pipe
        open(os.path.join(root, 'tools', 'report.py'), 'w', encoding='utf-8').write(
            'n = subprocess.run(["grep", "-c", "x", "f"])\nprint(n)\n')
        ok, probs, m = check(root)
        cases.append(('clean script', ok is True and m['scanned'] == 1, probs[:1]))

        # the planted defect: the exact line that produced the wrong answer
        open(os.path.join(root, 'tools', 'report.py'), 'w', encoding='utf-8').write(
            'x=$(grep -n dependsOn app/build.gradle.kts | head -20)\necho "$x"\n')
        ok, probs, _ = check(root)
        cases.append(('grep piped to head', ok is False
                      and any(p.startswith('GREP_HEAD tools/report.py:1') for p in probs), probs[:1]))

        # an allowlisted file is skipped
        open(os.path.join(root, ALLOW), 'w', encoding='utf-8').write('tools/report.py\n')
        ok, probs, _ = check(root)
        cases.append(('allowlisted', ok is True, probs[:1]))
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
    ok, problems, m = check(root)
    print('SCANNED=%d HITS=%d scope=%s' % (m['scanned'], len(problems), ','.join(SCAN_DIRS)))
    for x in problems:
        print('::error::' + x)
    print('PASS' if ok else 'FAIL')
    return 0 if ok else 1


if __name__ == '__main__':
    sys.exit(main(sys.argv[1:]))
