#!/usr/bin/env python3
# -*- coding: utf-8 -*-
"""Canary: the JS wrapper's `||{}` must not skip a book.

The measured defect: the Quran brace check ran on the RAW file, and every v7 book starts with
`DB.oi=window.DB.oi||{};`. 310/310 books were skipped and the pass reported zero corrections on
a corpus nobody had audited. The first version of this gate tested the helper function only, so
it passed while the call site was still wrong — a gate that never fails on the planted defect is
not a gate. This one builds a real tree and runs the real tool.

Plant: put the brace check back on `raw` and this canary goes red (audited 0).
"""
# Gate ID: G381 (block G380-G399)
import lzma, os, shutil, subprocess, sys, tempfile

HERE = os.path.dirname(os.path.abspath(__file__))
TREE = os.path.abspath(os.path.join(HERE, '..', '..'))
FILTERS = [{'id': lzma.FILTER_LZMA1, 'dict_size': 2 << 20, 'lc': 2, 'lp': 0, 'pb': 0}]
BODY = 'كتب إبن حجر في ابن الصلاح ثم قال ابن كثير إن ابن الجوزي نقل'


def build(tmp):
    for d in ('tools/spelling', 'app/src/main/assets/vol/data/oi_lz'):
        os.makedirs(os.path.join(tmp, d), exist_ok=True)
    for f in ('rule_corrector.py', 'quran_guard.py', 'quran_literal.py', 'gate_quran_guard.py'):
        shutil.copy(os.path.join(HERE, f), os.path.join(tmp, 'tools/spelling', f))
    for f in ('tools/spell_pairs.json', 'spelling_log.csv'):
        shutil.copy(os.path.join(TREE, f), os.path.join(tmp, f))
    shutil.copy(os.path.join(TREE, 'app/src/main/assets/quran.js'),
                os.path.join(tmp, 'app/src/main/assets/quran.js'))
    js = 'DB.oi=window.DB.oi||{};DB.oi["zz"]=[["1","%s"]];' % BODY
    raw = lzma.compress(js.encode(), format=lzma.FORMAT_ALONE, filters=FILTERS)
    open(os.path.join(tmp, 'app/src/main/assets/vol/data/oi_lz/zz_test.lzma'), 'wb').write(raw)


def run(tmp):
    env = dict(os.environ, ZAD_TREE=tmp, BUDGET='20', ZAD_STATE=os.path.join(tmp, 'state.json'))
    r = subprocess.run([sys.executable, os.path.join(tmp, 'tools/spelling/rule_corrector.py')],
                       capture_output=True, text=True, env=env, timeout=90)
    audited = applied = 0
    for line in r.stdout.splitlines():
        if line.startswith('audited='):
            audited = int(line.split()[0].split('=')[1])
        if line.startswith('mode='):
            applied = int([t for t in line.split() if t.startswith('applied=')][0].split('=')[1])
    return audited, applied, r.stdout


fail = 0
tmp = tempfile.mkdtemp()
build(tmp)
audited, applied, out = run(tmp)
ok = audited == 1 and applied == 1
print(('PASS' if ok else 'FAIL'), '| a book whose wrapper has ||{} is audited: audited=%d applied=%d' % (audited, applied))
fail += 0 if ok else 1

# plant the defect: check the raw file instead of the decoded rows
tmp2 = tempfile.mkdtemp()
build(tmp2)
p = os.path.join(tmp2, 'tools/spelling/rule_corrector.py')
s = open(p, encoding='utf-8').read()
s = s.replace('        if rows_have_brace(rows):', "        if any(ch in raw for ch in '{}'):")
open(p, 'w', encoding='utf-8').write(s)
a2, ap2, _ = run(tmp2)
caught = a2 == 0
print(('PASS' if caught else 'FAIL'), '| planted raw-file check is caught: audited=%d (expected 0)' % a2)
fail += 0 if caught else 1

print('CANARY', 'PASS' if fail == 0 else 'FAIL (%d)' % fail)
sys.exit(1 if fail else 0)
