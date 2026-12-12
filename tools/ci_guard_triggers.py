#!/usr/bin/env python3
# -*- coding: utf-8 -*-
"""© زاد المسلم · 2026 — حارس التريجرات: كل اسم في `workflow_run.workflows` لازم يكون workflow موجود.

ليه الملف ده
------------
لما الـworkflows تتسلسل (`workflow_run` بعد نجاح CI)، أي غلطة في الاسم بتخلي البوابة **ما تشتغلش
خالص** — ومحدش يعرف، لأن اللي مش بيشتغل ما بيسيبش أثر. الطابور كان مشكلة ظاهرة؛ التريجر الغلط
مشكلة صامتة، وهي أخطر.

اللي بيتحقق منه:
  ١. كل اسم في `workflow_run.workflows` له ملف `.github/workflows/*.yml` بـ`name:` مطابق بالحرف.
  ٢. كل job في workflow عنده `workflow_run` بيتحقق من `conclusion` (وإلا بيشتغل بعد فشل اللي قبله).
  ٣. `workflow_run` من غير `branches` بيشتغل على كل الفروع — بيتحذّر.

الاستخدام:  python3 tools/ci_guard_triggers.py [--root DIR] [--selftest]
أكواد الخروج: 0 تمام · 1 فيه مخالفة · 2 الاستخدام غلط
"""
import os
import re
import sys


def workflows(root):
    d = os.path.join(root, '.github', 'workflows')
    if not os.path.isdir(d):
        return {}
    out = {}
    for name in sorted(os.listdir(d)):
        if not name.endswith(('.yml', '.yaml')):
            continue
        p = os.path.join(d, name)
        text = open(p, encoding='utf-8').read()
        m = re.search(r'^name:\s*(.+?)\s*$', text, re.M)
        title = m.group(1).strip().strip('"\'') if m else None
        out[name] = {'path': p, 'name': title, 'text': text}
    return out


def triggers(text):
    """أسماء الـworkflows المذكورة في workflow_run.workflows (بلا YAML parser: قائمة بسيطة)."""
    m = re.search(r'^  workflow_run:\n((?:    .*\n|\n)+)', text, re.M)
    if not m:
        return [], False
    block = m.group(1)
    names = []
    wm = re.search(r'^    workflows:\n((?:      - .*\n)+)', block, re.M)
    if wm:
        for line in wm.group(1).splitlines():
            v = line.strip()[2:].strip().strip('"\'')
            if v:
                names.append(v)
    else:
        wm = re.search(r'^    workflows:\s*\[(.*)\]\s*$', block, re.M)
        if wm:
            names = [v.strip().strip('"\'') for v in wm.group(1).split(',') if v.strip()]
    has_branches = bool(re.search(r'^    branches:', block, re.M))
    return names, has_branches


def check(root, quiet=False):
    wfs = workflows(root)
    by_name = {w['name']: f for f, w in wfs.items() if w['name']}
    bad = []
    checked = 0
    for f, w in wfs.items():
        names, has_branches = triggers(w['text'])
        if not names:
            continue
        for n in names:
            checked += 1
            if n not in by_name:
                bad.append('%s: workflow_run يشاور على «%s» ومفيش workflow بالاسم ده (المتاح: %s)'
                           % (f, n, ', '.join(sorted(by_name))))
        if not has_branches:
            bad.append('%s: workflow_run بلا branches — هيشتغل على كل فرع' % f)
        # كل job لازم يتحقق من نتيجة اللي قبله
        if 'workflow_run.conclusion' not in w['text']:
            bad.append('%s: عنده workflow_run ومفيش أي تحقق من conclusion — هيشتغل بعد فشل CI كمان' % f)
    if not quiet:
        if bad:
            for b in bad:
                print('FAIL ' + b)
            print('FAIL: %d مخالفة · فحص %d تريجر في %d workflow' % (len(bad), checked, len(wfs)))
            return 1
        print('OK: %d workflow file · %d تريجر workflow_run · كلهم بيشاوروا على workflow موجود'
              % (len(wfs), checked))
    return 0 if not bad else 1


def selftest():
    """حقن عطل حقيقي: اسم workflow غلط لازم يخمّر الحارس، والصح لازم يعدّي."""
    import shutil
    import tempfile
    d = tempfile.mkdtemp()
    try:
        wf = os.path.join(d, '.github', 'workflows')
        os.makedirs(wf)
        open(os.path.join(wf, 'ci.yml'), 'w', encoding='utf-8').write(
            'name: CI\non:\n  push:\n    branches: [main]\n\njobs:\n  a:\n    runs-on: ubuntu-latest\n')
        good = ('name: After\non:\n  workflow_run:\n    workflows: ["CI"]\n    types: [completed]\n'
                '    branches: [main]\n\njobs:\n  b:\n    if: github.event.workflow_run.conclusion'
                " == 'success'\n    runs-on: ubuntu-latest\n")
        open(os.path.join(wf, 'after.yml'), 'w', encoding='utf-8').write(good)
        rc_good = check(d, quiet=True)
        open(os.path.join(wf, 'after.yml'), 'w', encoding='utf-8').write(good.replace('"CI"', '"CII"'))
        rc_bad = check(d, quiet=True)
        open(os.path.join(wf, 'after.yml'), 'w', encoding='utf-8').write(
            good.replace("    if: github.event.workflow_run.conclusion == 'success'\n", ''))
        rc_noconc = check(d, quiet=True)
        print('selftest: صحيح=%d (لازم 0) · اسم غلط=%d (لازم 1) · بلا conclusion=%d (لازم 1)'
              % (rc_good, rc_bad, rc_noconc))
        ok = (rc_good == 0 and rc_bad == 1 and rc_noconc == 1)
        print('SELFTEST=%s' % ('OK' if ok else 'FAIL'))
        return 0 if ok else 1
    finally:
        shutil.rmtree(d, ignore_errors=True)


def main() -> int:
    args = sys.argv[1:]
    root = '.'
    if '--root' in args:
        i = args.index('--root')
        if i + 1 >= len(args):
            print('--root محتاج مسار', file=sys.stderr)
            return 2
        root = args[i + 1]
    if '--selftest' in args:
        return selftest()
    return check(root)


if __name__ == '__main__':
    sys.exit(main())
