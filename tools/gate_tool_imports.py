#!/usr/bin/env python3
# -*- coding: utf-8 -*-
"""gate_tool_imports.py — بوّابة: كل استيراد في `tools/` لازم يتحلّ لمكان حقيقي.

ليه (عيب مقيس 2026-12-14): ١١ أداة في `tools/` بتستورد `gate_content` و`oiconv` — وحدتين **مش
موجودتين في الريبو خالص** (`tools/gate_content.py` و`tools/oiconv.py` مش موجودين، ومفيش بديل
بالاسمين). يعني ١١ أداة عمرها ما اشتغلت ومحدش لاحظ، لأن مفيش حاجة بتشغّلهم.

البوابة بتفحص كل `import X` و`from X import …` في `tools/**/*.py`:
  ١) `X` في `sys.stdlib_module_names` ⇒ تمام.
  ٢) `X` بيتحلّ لموديول مثبّت (`importlib.util.find_spec`) ⇒ تمام.
  ٣) `X` ليه ملف في الريبو (`tools/X.py` · `tools/gate/X.py` · `X.py` في الجذر · حزمة `X/`) ⇒ تمام.
  ٤) غير كده ⇒ **FAIL** بالملف والوحدة.

  python3 tools/gate_tool_imports.py --tree .
  python3 tools/gate_tool_imports.py --tree . --canary   # يزرع أداة بتستورد وحدة وهمية ويتأكد إنها بتحمر
"""
import argparse
import ast
import importlib.util
import os
import sys


def module_roots(tree):
    return [os.path.join(tree, 'tools'), os.path.join(tree, 'tools', 'gate'), tree]


def resolves(name, tree, here=None):
    for root in module_roots(tree) + ([here] if here else []):
        if os.path.isfile(os.path.join(root, name + '.py')):
            return True
        if os.path.isdir(os.path.join(root, name)):
            return True
    try:
        return importlib.util.find_spec(name) is not None
    except (ImportError, ValueError, ModuleNotFoundError):
        return False


def imports_of(path):
    try:
        tree = ast.parse(open(path, encoding='utf-8').read())
    except SyntaxError as e:
        return [('<syntax error>', str(e))]
    out = []
    for node in ast.walk(tree):
        if isinstance(node, ast.Import):
            for a in node.names:
                out.append((a.name.split('.')[0], node.lineno))
        elif isinstance(node, ast.ImportFrom):
            if node.level:      # استيراد نسبي — جوّه الريبو
                continue
            if node.module:
                out.append((node.module.split('.')[0], node.lineno))
    return out


def scan(tree):
    std = set(sys.stdlib_module_names)
    bad = []
    for dirpath, _d, files in os.walk(os.path.join(tree, 'tools')):
        for f in sorted(files):
            if not f.endswith('.py'):
                continue
            p = os.path.join(dirpath, f)
            for name, line in imports_of(p):
                if name in std or name == '<syntax error>':
                    continue
                if not resolves(name, tree, os.path.dirname(p)):
                    bad.append((os.path.relpath(p, tree), line, name))
    return sorted(set(bad))


def main():
    ap = argparse.ArgumentParser()
    ap.add_argument('--tree', default='.')
    ap.add_argument('--canary', action='store_true')
    ap.add_argument('--allow', default=None, help='ملف استثناءات معروفة (file/line/module/verdict/reason)')
    a = ap.parse_args()

    if a.canary:
        probe = os.path.join(a.tree, 'tools', 'zz_canary_import.py')
        with open(probe, 'w', encoding='utf-8') as f:
            f.write('import zad_module_that_does_not_exist_12345\n')
        try:
            bad = scan(a.tree)
            ok = any(n == 'zad_module_that_does_not_exist_12345' for _f, _l, n in bad)
            print('CANARY: %s' % ('OK (البوابة بتحمر على استيراد وهمي)' if ok else 'FAIL (ما شافتش الاستيراد الوهمي)'))
            return 0 if ok else 1
        finally:
            os.remove(probe)

    bad = scan(a.tree)

    allowed = {}
    if a.allow and os.path.isfile(a.allow):
        with open(a.allow, encoding='utf-8') as f:
            for ln in f:
                if ln.startswith('#') or not ln.strip() or ln.startswith('file\t'):
                    continue
                parts = ln.rstrip('\n').split('\t')
                if len(parts) >= 3:
                    allowed[(parts[0], parts[2])] = parts[3] if len(parts) > 3 else '?'
        # allowlist متعفّن: صف بيشاور على استيراد مش موجود خلاص ⇒ يفشل
        stale = [k for k in allowed if not any(k[0] == f and k[1] == n for f, _l, n in bad)]
        if stale:
            print('GATE TOOL-IMPORTS: FAIL — allowlist متعفّن (%d صف):' % len(stale))
            for f, n in sorted(stale):
                print(f'  {f} → {n}  (الأداة اتشالت أو الاستيراد بقى بيتحلّ — شيل الصف)')
            return 1
        kept = [b for b in bad if (b[0], b[2]) not in allowed]
        if kept != bad:
            print('GATE TOOL-IMPORTS: %d known-allowed import(s) - see tools/TOOL_IMPORTS_ALLOW.tsv:' % (len(bad) - len(kept)))
            for f, line, name in bad:
                if (f, name) in allowed:
                    print(f'  {f}:{line} → {name}  [{allowed[(f, name)]}]')
        bad = kept

    if bad:
        print('GATE TOOL-IMPORTS: FAIL — %d استيرادًا مش بيتحلّ:' % len(bad))
        for f, line, name in bad:
            print(f'  {f}:{line}  →  {name}')
        print('الحل: إما الوحدة ترجع، أو الأداة تتشال/تتصلّح — أداة في الشجرة مش قادرة تشتغل = صفر قيمة.')
        return 1
    print('GATE TOOL-IMPORTS: OK — كل استيراد في tools/ بيتحلّ لموديول حقيقي')
    return 0


if __name__ == '__main__':
    sys.exit(main())
