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
import ast
import os
import re
import shutil
import sys
import hashlib
import tempfile

# grep ... | head  (also  grep ... | tail)
# 2026-12-14 (قرار main): `head` ممنوع مطلقًا — بيخفي مطابقات لاحقة وترتيبها مش مضمون.
# `tail -1` على سجل آخر-كتابة-بتكسب حتمي، بس «حتمي» مش «واضح»: يعدي بس بسطر في
# `grep_head_allow.tsv` مكتوب فيه السبب (`path:line<TAB>السبب`). غير كده أحمر.
# 2026-12-14 (مقيس في نفس الليلة): القاعدة القديمة كانت بتطلب `grep` قبل الـpipe، فالسطر اللي
# خبّى ٤١ بوابة من ٤٤ — `python3 tools/gates.py . 2>&1 | tee gates.log | tail -60` — عدّى منها
# لأن مفيش `grep` فيه. القاعدة بقت على **أي** pipe لمخرج بيحمل إجابة، مش على `grep` بس:
# `tee … | tail -N` · `cat x | head -N` · `python … | tail -N` · `awk … | head`.
BAD = re.compile(r'\|\s*head\b')
TAIL = re.compile(r'\|\s*tail\b')
# في ملفات بايثون السطر مش أمر: ممكن يكون regex أو نص جوّه كود. فالقاعدة الواسعة للشِل والـYAML،
# وفي بايثون تفضل مربوط بالـ`grep` (اللي هو أمر جوّه نص، مش تعبير).
GREP_BAD = re.compile(r'grep\b[^\n|]*\|\s*head\b')
GREP_TAIL = re.compile(r'grep\b[^\n|]*\|\s*tail\b')
SHELLISH = ('.sh', '.bash', '.yml', '.yaml')
TAIL_F = re.compile(r'\|\s*tail\s+-[fF]\b')   # متابعة تفاعلية = عرض، مش حكم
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


def _canary_spans(full):
    """أسطر كاناري في ملف بايثون: بيانات مزروعة، مش سكربت بيتنفّذ.

    2026-12-14 (مقيس): البوابة كانت بتحمرّ على `tools/gates.py` بسبب سطر الكاناري اللي جواها
    (`("tools/zz_canary_head.sh", "#!/bin/bash\\ngrep -n TODO src.txt | head -20\\n")`).
    ده بيانات اختبار مش أمر بيتنفّذ. التخطّي على **قيمة `CANARY[...]`** بمسار الـAST، مش على
    «أي string» — لأن الأمر الحقيقي ممكن يكون هو نفسه نص (`subprocess.run(["bash","-c",...])`).
    ولو `ast.parse` رمى: مفيش تخطّي ⇒ البوابة تقرا كل سطر (fail closed، مش open).
    """
    try:
        tree = ast.parse(open(full, encoding='utf-8', errors='replace').read())
    except SyntaxError:
        return set()
    spans = set()
    for node in ast.walk(tree):
        if not isinstance(node, ast.Assign):
            continue
        if not any(isinstance(t, ast.Subscript) and isinstance(getattr(t, 'value', None), ast.Name)
                   and t.value.id == 'CANARY' for t in node.targets):
            continue
        spans.update(range(node.lineno, (getattr(node, 'end_lineno', None) or node.lineno) + 1))
    return spans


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
        fixture_lines = _canary_spans(full) if full.endswith('.py') else set()
        for i, line in enumerate(open(full, encoding='utf-8', errors='replace'), 1):
            if i in fixture_lines:
                continue  # كاناري مزروع — بيانات، مش أمر
            # Prose is not a command: a comment or a docstring may quote the pattern (this gate does).
            stripped = line.lstrip()
            if stripped.startswith(('#', '"""', "'''", '*')):
                continue
            # A registry row is a description, not a command: ("G238","grep | head ...",G238)
            if re.match(r'\s*\("G\d{3}",', line):
                continue
            shell = full.endswith(SHELLISH)
            head_hit = BAD.search(line) if shell else GREP_BAD.search(line)
            tail_hit = (TAIL.search(line) and not TAIL_F.search(line)) if shell else GREP_TAIL.search(line)
            # 2026-12-21 (أمر main): الاستثناء المربوط برقم سطر بيقع لما أي سطر فوقه يتزحزح.
            # فبقى فيه مفتاح تاني: `path#sha16` = بصمة **نص السطر**. لو النص اتغيّر، البصمة
            # بتختلف والاستثناء مابيمسكش ⇒ FAIL بالاسم. (مش بيتخطّى بصمت.)
            line_sha = hashlib.sha256(line.rstrip('\n').encode('utf-8')).hexdigest()[:16]
            if head_hit:
                # 2026-12-21 (مقاس): كان `| head` ممنوع مطلقًا ومالوش سطر استثناء، فسطر
                # **عرض** زي `unzip -l "$APK" | sort -k1 -rn | head -60` (قايمة أكبر ٦٠ مدخل
                # في الـAPK) كان بيحمّر البوابة ومفيش طريقة يقول إنه عرض مش حكم — بينما
                # توثيق البوابة نفسه بيقول «`| head` is fine to look at output».
                # القاعدة بقت زي `| tail`: سطر مسموح بسبب مكتوب في grep_head_allow.tsv.
                if ('%s:%d' % (rel, i)) in allow or ('%s#%s' % (rel, line_sha)) in allow:
                    continue
                problems.append('PIPE_HEAD %s:%d — %s' % (rel, i, line.strip()[:120]))
            elif tail_hit and ('%s:%d' % (rel, i)) not in allow and ('%s#%s' % (rel, line_sha)) not in allow:
                problems.append('PIPE_TAIL %s:%d — %s  (مسموح بس بسطر في %s بسبب مكتوب)'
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
                      and any(p.startswith('PIPE_HEAD tools/report.py:1') for p in probs), probs[:1]))

        # a CANARY fixture is data, not a command (the false positive that made the gate red on itself)
        open(os.path.join(root, 'tools', 'report.py'), 'w', encoding='utf-8').write(
            'n = subprocess.run(["grep", "-c", "x", "f"])\nprint(n)\n')
        open(os.path.join(root, 'tools', 'gates.py'), 'w', encoding='utf-8').write(
            'CANARY["G238"] = ("__files__", [\n'
            '    ("tools/zz_canary_head.sh", "#!/bin/bash\\ngrep -n TODO src.txt | head -20\\n"),\n'
            '])\n')
        ok, probs, _ = check(root)
        cases.append(('canary fixture is not a hit', ok is True, probs[:1]))

        # ...but a real command in the same file is still a command, even inside a string
        with open(os.path.join(root, 'tools', 'gates.py'), 'a', encoding='utf-8') as f:
            f.write('def bad():\n    return subprocess.run(["bash", "-c", "grep -n x f | head -20"])\n'
                    'def bad2():\n    return os.system("grep -n x f|head -3")\n')
        ok, probs, _ = check(root)
        cases.append(('real command in a string still fails',
                      ok is False and any(p.startswith('PIPE_HEAD tools/gates.py:') for p in probs), probs[:1]))
        os.remove(os.path.join(root, 'tools', 'gates.py'))

        # the defect that hid 41 of 44 gates: no `grep` in the pipeline, so the old rule never saw it
        os.makedirs(os.path.join(root, '.github', 'workflows'), exist_ok=True)
        open(os.path.join(root, '.github', 'workflows', 'deliver.yml'), 'w', encoding='utf-8').write(
            'jobs:\n  d:\n    steps:\n      - run: |\n'
            '          python3 tools/gates.py . 2>&1 | tee gates.log | tail -60\n')
        ok, probs, _ = check(root)
        cases.append(('tee piped to tail with no grep fails',
                      ok is False and any('deliver.yml' in p for p in probs), probs[:1]))
        open(os.path.join(root, '.github', 'workflows', 'deliver.yml'), 'w', encoding='utf-8').write(
            'jobs:\n  d:\n    steps:\n      - run: python3 tools/gates.py . | tail -60\n')
        ok, probs, _ = check(root)
        cases.append(('python piped to tail fails',
                      ok is False and any('deliver.yml' in p for p in probs), probs[:1]))
        os.remove(os.path.join(root, '.github', 'workflows', 'deliver.yml'))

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


BASE = os.path.join('tools', 'gate', 'g238_baseline.tsv')


def _key(path, line):
    """هوية الموقع: المسار + بصمة السطر. رقم السطر بيتحرك، النص لأ."""
    return (path, hashlib.sha256(line.encode('utf-8')).hexdigest()[:16])


BASELINE_MAX_AGE_DAYS = 30


def _baseline_aged(root):
    """صفوف خط الأساس اللي عدّت ٣٠ يوم من غير ما تتصلّح. (path:line, تاريخ, عمر) — الأقدم الأول."""
    p = os.path.join(root, BASE)
    if not os.path.isfile(p):
        return []
    import datetime
    today = datetime.date.today()
    out = []
    with open(p, encoding='utf-8') as f:
        f.readline()
        for row in f:
            c = row.rstrip('\n').split('\t')
            if len(c) < 6:
                continue
            born = c[5].strip()
            try:
                d = datetime.date.fromisoformat(born)
            except Exception:
                out.append(('%s:%s' % (c[0], c[1]), born or '(بلا تاريخ)', -1))
                continue
            age = (today - d).days
            if age > BASELINE_MAX_AGE_DAYS:
                out.append(('%s:%s' % (c[0], c[1]), born, age))
    return out


def load_baseline(root):
    """(set of keys, count) — الخط المكتوب. ملف غايب ⇒ None (يعني مفيش أساس، وكل مطابقة فشل)."""
    p = os.path.join(root, BASE)
    if not os.path.isfile(p):
        return None
    keys = set()
    with open(p, encoding='utf-8') as f:
        head = f.readline()
        if not head.startswith('path'):
            return None
        for row in f:
            c = row.rstrip('\n').split('\t')
            if len(c) >= 3:
                keys.add((c[0], c[2]))
    return keys


def ratchet(root, problems):
    """2026-12-14 (قرار main): خط أساس مكتوب — مش إسكات.
      مخالفة جديدة  ⇒ FAIL  (ده اللي بيمنع `| tail -60` جديد)
      موقع اتصلح ولسه في الخط ⇒ FAIL  (عشان الخط مايبقاش أبدي)
      الملف غايب ⇒ السلوك القديم: كل مطابقة فشل."""
    base = load_baseline(root)
    # 2026-12-21 (أمر main): خط الأساس ده دَين، مش إذن دائم.
    #  · ميجوزش يكبر: أي سطر جديد = FAIL (ده موجود في الرَاتشِت من قبل).
    #  · كل سطر لازم يبقى ليه تاريخ ميلاد (العمود الخامس)، وبعد ٣٠ يوم لازم يتصلّح
    #    أو يتحوّل لاستثناء دائم بسبب أقوى — وإلا FAIL بالاسم.
    aged = _baseline_aged(root)
    cur = set()
    for x in problems:
        m = re.match(r'(?:PIPE_\w+|GREP_\w+) ([^:]+):(\d+) — (.*)', x)
        if m:
            cur.add(_key(m.group(1), m.group(3).split('  (مسموح')[0].rstrip()))
    if base is None:
        return (not problems), 'baseline=MISSING · new=%d' % len(cur), cur
    new = sorted(cur - base)
    fixed = sorted(base - cur)
    aged = _baseline_aged(root)
    for path_line, born, age in aged:
        print('::error::G238_BASELINE_AGED %s — تاريخ %s · عمر %s يوم · الحد %d — صلّحه أو حوّله '
              'لاستثناء دائم بسبب أقوى' % (path_line, born, age, BASELINE_MAX_AGE_DAYS))
    ok = not new and not fixed and not aged
    return ok, 'baseline=%d · new=%d · fixed=%d' % (len(base), len(new), len(fixed)), (new, fixed)


def main(argv):
    if '--selftest' in argv:
        return selftest()
    root = argv[argv.index('--tree') + 1] if '--tree' in argv else '.'
    ok, problems, m = check(root)
    print('SCANNED=%d HITS=%d scope=%s' % (m['scanned'], len(problems), ','.join(SCAN_DIRS)))
    for x in problems:
        print('::error::' + x)
    rok, rline, extra = ratchet(root, problems)
    print('G238 ' + ('PASS' if rok else 'FAIL') + ' · ' + rline)
    if isinstance(extra, tuple):
        new, fixed = extra
        for k in new[:20]:
            print('::error::G238_NEW ' + k[0] + ' sha16=' + k[1])
        for k in fixed[:20]:
            print('::error::G238_FIXED_BUT_STILL_LISTED ' + k[0] + ' sha16=' + k[1])
    # لو فيه خط أساس، هو الحكم: المواقع القديمة متوقعة، والجديد/اللي اتصلح هما اللي بيحكموا.
    ok = rok if load_baseline(root) is not None else (ok and rok)
    print('PASS' if ok else 'FAIL')
    return 0 if ok else 1


if __name__ == '__main__':
    sys.exit(main(sys.argv[1:]))
