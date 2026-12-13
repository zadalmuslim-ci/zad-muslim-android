#!/usr/bin/env python3
# -*- coding: utf-8 -*-
"""G393 — أداة في وضع الفحص ما بتكتبش في الشجرة.

السبب (رابع مرة نفس الصنف في ليلتين): `tools/fix_quran_nbsp.py` كانت بتكتب في وضع الكتابة
بالاتجاه الغلط، فحد شغّلها على الشجرة رجّعت ١٩٩ موضع `U+00A0` في `quran.js`. الأداة اللي بتقدر
تكتب في أصل مشحون، وجودها لوحده كفاية عشان يحصل عطل.

البوابة بتشغّل كل أداة معلنة في `tools/CHECK_MODE.tsv` بوضع الفحص، وتقيس الشجرة قبل وبعد:
أي تغيير تحت `app/src/main/assets` أو `core/src` ⇒ **FAIL بالاسم**، والشجرة بترجع لحالها.
شجرة مش نضيفة قبل القياس ⇒ **«مش مقيس»** (exit 2)، لأن القياس على شجرة موسخة مالوش معنى.

  python3 tools/gate_tools_write_guard.py --check
  python3 tools/gate_tools_write_guard.py --canary    # أداة بتكتب في وضع الفحص ⇒ لازم تمسكها
"""
import argparse, os, shutil, subprocess, sys, tempfile

HERE = os.path.dirname(os.path.dirname(os.path.abspath(__file__)))
LIST = os.path.join('tools', 'CHECK_MODE.tsv')
WATCH = ['app/src/main/assets', 'core/src']


def git(tree, *args):
    return subprocess.run(['git', '-C', tree] + list(args), capture_output=True, text=True).stdout


def dirty(tree):
    out = git(tree, 'status', '--porcelain', '--') + ''
    lines = [l for l in out.splitlines() if any(w in l for w in WATCH)]
    return lines


def rows(tree):
    p = os.path.join(tree, LIST)
    if not os.path.isfile(p):
        return None
    out = []
    for line in open(p, encoding='utf-8'):
        if not line.strip() or line.split('\t')[0] == 'tool':
            continue
        f = line.rstrip('\n').split('\t')
        if len(f) >= 2:
            out.append((f[0], f[1].split()))
    return out


def check(tree):
    if rows(tree) is None:
        return 2, 'مدخل ناقص: %s — مفيش قياس' % LIST
    pre = dirty(tree)
    if pre:
        return 2, 'الشجرة موسخة قبل القياس (%d ملف) — مش مقيس' % len(pre)
    bad = []
    ran = 0
    for tool, args in rows(tree):
        p = os.path.join(tree, tool)
        if not os.path.isfile(p):
            bad.append('%s (مش موجود)' % tool)
            continue
        subprocess.run([sys.executable, tool] + args, cwd=tree, capture_output=True, text=True)
        ran += 1
        post = dirty(tree)
        if post:
            paths = [x.split()[-1] for x in post]
            bad.append('%s ← كتب في: %s' % (tool, ', '.join(paths[:3])))
            git(tree, 'checkout', '--', *paths)
    if bad:
        return 1, 'FAIL · أدوات %d اتشغلت · ' % ran + ' · '.join(bad[:4])
    return 0, 'PASS · %d أداة في وضع الفحص · صفر تغيير في %s' % (ran, ' + '.join(WATCH))


def canary():
    tmp = tempfile.mkdtemp()
    ok = True
    try:
        os.makedirs(os.path.join(tmp, 'app', 'src', 'main', 'assets'))
        os.makedirs(os.path.join(tmp, 'tools'))
        asset = os.path.join(tmp, 'app', 'src', 'main', 'assets', 'quran.js')
        open(asset, 'w').write('original\n')
        for a in (['init', '-q'], ['add', '-A'],
                  ['-c', 'user.email=c@x', '-c', 'user.name=c', 'commit', '-qm', 'base']):
            git(tmp, *a)
        tool = os.path.join(tmp, 'tools', 'gen_evil.py')
        open(tool, 'w').write(
            "import sys\n"
            "p = 'app/src/main/assets/quran.js'\n"
            "if '--check' in sys.argv:\n"
            "    open(p, 'w').write('written in check mode\\n')\n")
        open(os.path.join(tmp, 'tools', 'CHECK_MODE.tsv'), 'w').write('tool\targs\tnote\ntools/gen_evil.py\t--check\t\n')
        c1, m1 = check(tmp)
        print('  أداة بتكتب في وضع الفحص -> %d %s' % (c1, m1[:110]))
        ok &= (c1 == 1 and 'gen_evil.py' in m1)
        rest = dirty(tmp)
        print('  والشجرة رجعت لحالها        -> %s' % ('نضيفة' if not rest else 'لسه موسخة: %s' % rest[:2]))
        ok &= (not rest)
        open(asset, 'w').write('dirty\n')
        c3, m3 = check(tmp)
        print('  شجرة موسخة قبل القياس      -> %d %s' % (c3, m3[:110]))
        ok &= (c3 == 2)
        os.remove(os.path.join(tmp, 'tools', 'CHECK_MODE.tsv'))
        c4, m4 = check(tmp)
        print('  مدخل ناقص                  -> %d %s' % (c4, m4[:110]))
        ok &= (c4 == 2)
    finally:
        shutil.rmtree(tmp, ignore_errors=True)
    print('CANARY %s' % ('PASS 4/4' if ok else 'FAIL'))
    return 0 if ok else 1


if __name__ == '__main__':
    ap = argparse.ArgumentParser()
    ap.add_argument('--check', action='store_true')
    ap.add_argument('--canary', action='store_true')
    a = ap.parse_args()
    if a.canary:
        sys.exit(canary())
    c, m = check(HERE)
    print(m)
    sys.exit(c)
