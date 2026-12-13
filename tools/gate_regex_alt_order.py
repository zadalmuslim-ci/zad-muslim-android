#!/usr/bin/env python3
# -*- coding: utf-8 -*-
"""G345 — بديل في regex قبل بديل تاني وهو بادئة له أو حاصل جواه = FAIL.
السبب الجذري: TOUCH|TOUCH_TARGET_DP — الأقصر بياخد الحالة واللي بعده ما بيتجربش.
الترتيب من الأطول للأول توصية مش شرط: fadeIn|slideOutHorizontally سليم مهما كان الترتيب.
  python3 tools/gate_regex_alt_order.py [--selftest]
صفر بدائل = MISSING مش PASS.
"""
import argparse, ast, os, re, sys, tempfile
ROOT = os.path.dirname(os.path.dirname(os.path.abspath(__file__)))
JOIN = re.compile(r'^([A-Za-z_]\w*)\s*=\s*"\|"\.join\((.+)\)\s*$')


def scan_file(path, counted=None):
    counted = counted if counted is not None else [0]
    src = open(path, encoding='utf-8', errors='replace').read()
    trees = {}
    try:
        for node in ast.walk(ast.parse(src)):
            if isinstance(node, ast.Assign) and len(node.targets) == 1 and isinstance(node.targets[0], ast.Name):
                v = node.value
                if isinstance(v, (ast.Tuple, ast.List)) and all(isinstance(e, ast.Constant) and isinstance(e.value, str) for e in v.elts):
                    trees[node.targets[0].id] = [e.value for e in v.elts]
    except SyntaxError:
        return []
    bad = []
    for i, line in enumerate(src.split('\n'), 1):
        m = JOIN.match(line.strip())
        if not m:
            continue
        arg = m.group(2).strip()
        if arg.startswith('sorted('):
            counted[0] += 1
            continue
        els = trees.get(arg)
        if not els:
            continue
        counted[0] += 1
        for x in range(len(els)):
            for y in range(x + 1, len(els)):
                if els[x] and (els[y].startswith(els[x]) or els[x] in els[y]):
                    bad.append((i, arg, els[x], els[y]))
    return bad


def run(root=ROOT):
    checked, bad = 0, []
    for f in sorted(os.listdir(os.path.join(root, 'tools'))):
        if not f.endswith('.py'):
            continue
        c = [0]
        r = scan_file(os.path.join(root, 'tools', f), c)
        checked += c[0]
        bad += [(f,) + x for x in r]
    return checked, bad


def main():
    ap = argparse.ArgumentParser()
    ap.add_argument('--selftest', action='store_true')
    a = ap.parse_args()
    if a.selftest:
        t = tempfile.mkdtemp()
        os.makedirs(os.path.join(t, 'tools'))
        open(os.path.join(t, 'tools', 'bad_mod.py'), 'w', encoding='utf-8').write(
            'import re\nLABELS = ("TOUCH", "TOUCH_TARGET_DP")\nALT = "|".join(LABELS)\nR = re.compile(ALT)\n')
        open(os.path.join(t, 'tools', 'ok_mod.py'), 'w', encoding='utf-8').write(
            'import re\nANIMS = ("fadeIn", "slideOutHorizontally")\nALT2 = "|".join(ANIMS)\nR2 = re.compile(ALT2)\n')
        n, bad = run(t)
        red = [b for b in bad if b[0] == 'bad_mod.py']
        green = [b for b in bad if b[0] == 'ok_mod.py']
        print('CANARY-A (TOUCH|TOUCH_TARGET_DP) red=%d %s' % (len(red), red))
        print('CANARY-B (fadeIn|slideOutHorizontally) red=%d %s' % (len(green), green))
        return 0 if (red and not green) else 1
    n, bad = run()
    print('G345 alternations=%d bad=%d' % (n, len(bad)))
    for b in bad[:10]:
        print('  FAIL', b)
    if n == 0:
        print('MISSING — مفيش أي بدائل regex في الشجرة')
        return 2
    print('PASS' if not bad else 'FAIL')
    return 0 if not bad else 1


if __name__ == '__main__':
    sys.exit(main())
