#!/usr/bin/env python3
"""تسجيل G580-G582 في المكان اللي سجل الأرقام بيقراه (tools/gate/*.py · def G####).

البوابات نفسها سكربتات مستقلة في tools/ — الملف ده واجهة التسجيل بس: بيفوّضها وبيرجّع
(True/False, سطر القياس) زي أي بوابة، و None (مش مقاسة) لما البوابة محتاجة مدخلات
مش موجودة. البوابة اللي مش قادرة تقيس بترجع None مسمّى، مش PASS ومش FAIL كدب.

Usage: g580_g582.py [G580|G581|G582] [--root DIR]
                     [--tool NAME --denominator N]            (G581)
                     [--repo R --branch B --path P --local L] (G582)
"""
import os
import subprocess
import sys

ROOT = os.path.dirname(os.path.dirname(os.path.abspath(__file__)))
SCRIPTS = {
    'G580': 'gate_no_implicit_gz.py',
    'G581': 'gate_measure_stamp.py',
    'G582': 'gate_commit_bytes.py',
}


def _run(gid, argv):
    path = os.path.join(ROOT, SCRIPTS[gid])
    if not os.path.exists(path):
        return None, 'السكربت مش موجود: tools/%s' % SCRIPTS[gid]
    r = subprocess.run([sys.executable, path] + argv, capture_output=True, text=True)
    out = (r.stdout or '').strip().splitlines()
    line = out[-1] if out else (r.stderr or '').strip()[-200:]
    # 2026-12-22: rc=2 = الأداة ما قاستش (مفيش مدخلات) — N/A بسببها، مش FAIL بلا تفصيل.
    # قبل كده كان `returncode == 0` بس، فـMISSING كان بيتقري FAIL والسبب بيتوه.
    if r.returncode == 2:
        return None, line[:300]
    return r.returncode == 0, line[:300]


def G580(root='.'):
    """أصل *.gz في الشجرة اسمه لازم يطابق اللي الكود بيقراه (AGP بيفكّ *.gz بصمت)."""
    return _run('G580', ['--root', root])


def G581(root='.', tool='', denominator=None):
    """لا رقم قياس بلا ختم: sha الشجرة + dirty + المقام. محتاجة --tool و--denominator."""
    if not tool or denominator is None:
        return None, 'مش مقاسة: محتاجة --tool و--denominator (رقم بلا مقام مش قياس)'
    return _run('G581', ['--stamp', '--tree', root, '--tool', tool, '--denominator', str(denominator)])


def G582(repo='', branch='', path='', local=''):
    """الملف اللي اتكومّت يطابق بايتات اللي كتبته. محتاجة الأربعة (repo/branch/path/local)."""
    if not (repo and branch and path and local):
        return None, 'مش مقاسة: محتاجة --repo --branch --path --local'
    return _run('G582', ['--repo', repo, '--branch', branch, '--path', path, '--local', local])


if __name__ == '__main__':
    argv = sys.argv[1:]
    def take(flag, default=''):
        if flag in argv:
            i = argv.index(flag)
            v = argv[i + 1]
            del argv[i:i + 2]
            return v
        return default
    root = take('--root', '.')
    tool = take('--tool')
    den = take('--denominator')
    repo, branch = take('--repo'), take('--branch')
    path, local = take('--path'), take('--local')
    ids = [a for a in argv if not a.startswith('--')] or sorted(SCRIPTS)
    rc = 0
    for gid in ids:
        if gid == 'G581':
            res = G581(root, tool, int(den) if den else None)
        elif gid == 'G582':
            res = G582(repo, branch, path, local)
        else:
            res = G580(root)
        ok, msg = res
        state = 'INCONCLUSIVE' if ok is None else ('PASS' if ok else 'FAIL')
        print('%s: %s — %s' % (gid, state, msg))
        rc = rc or (0 if ok is not False else 1)
    sys.exit(rc)
