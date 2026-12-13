#!/usr/bin/env python3
# -*- coding: utf-8 -*-
"""G345 — بدائل الـregex مرتبة من الأطول للأقصر.
السبب الجذري: `_BIB_ALT` في build_oi_part.py كان بيتبني بترتيب الكتابة، فالبديل الأقصر بياخد مكان
الأطول (`الناشر` قبل `الناشرون`)، والحالة اللي بتتبلع هي اللي بتضيّع نص من المتن.
  python3 tools/gate_regex_alt_order.py [--selftest]
"""
import argparse, ast, os, re, sys, tempfile
ROOT = os.path.dirname(os.path.dirname(os.path.abspath(__file__)))
JOIN = re.compile(r'^([A-Za-z_]\w*)\s*=\s*"\|"\.join\((.+)\)\s*$')
def scan_file(path, checked_sorted=None):
    checked_sorted = checked_sorted if checked_sorted is not None else [0]
    """يرجّع قائمة (سطر, tuple_name, ok) لأي `"|".join(...)` على tuple حرفي بترتيب غلط."""
    src = open(path, encoding='utf-8', errors='replace').read()
    trees = {}
    try:
        for node in ast.walk(ast.parse(src)):
            if isinstance(node, ast.Assign) and len(node.targets) == 1 and isinstance(node.targets[0], ast.Name):
                if isinstance(node.value, (ast.Tuple, ast.List)) and all(isinstance(e, ast.Constant) and isinstance(e.value, str) for e in node.value.elts):
                    trees[node.targets[0].id] = [e.value for e in node.value.elts]
    except SyntaxError:
        return []
    bad = []
    for i, line in enumerate(src.split('\n'), 1):
        m = JOIN.match(line.strip())
        if not m: continue
        arg = m.group(2).strip()
        if arg.startswith('sorted('):
            checked_sorted[0] += 1
            continue
        els = trees.get(arg)
        if not els: continue
        if els != sorted(els, key=len, reverse=True):
            bad.append((i, arg, els[:4]))
    return bad
def run(root=ROOT):
    checked, bad = 0, []
    for f in sorted(os.listdir(os.path.join(root, 'tools'))):
        if not f.endswith('.py'): continue
        cs = [0]
        r = scan_file(os.path.join(root, 'tools', f), cs)
        checked += cs[0]
        if r:
            checked += 1
            bad += [(f,) + x for x in r]
    return checked, bad
def main():
    ap = argparse.ArgumentParser(); ap.add_argument('--selftest', action='store_true'); a = ap.parse_args()
    if a.selftest:
        t = tempfile.mkdtemp(); os.makedirs(os.path.join(t, 'tools'))
        open(os.path.join(t, 'tools', 'bad_mod.py'), 'w', encoding='utf-8').write(
            'import re\nLABELS = ("الناشر", "الناشرون")\nALT = "|".join(LABELS)\nR = re.compile(ALT)\n')
        n, bad = run(t)
        print('CANARY: بديل أقصر قبل الأطول ⇒ files=%d bad=%d %s' % (n, len(bad), bad))
        return 0 if bad else 1
    n, bad = run()
    print('G345 files_with_alternation=%d bad=%d' % (n, len(bad)))
    for b in bad[:10]: print('  FAIL', b)
    if n == 0: print('MISSING — مفيش أي بدائل regex في الشجرة'); return 2
    print('PASS' if not bad else 'FAIL')
    return 0 if not bad else 1
if __name__ == '__main__':
    sys.exit(main())
