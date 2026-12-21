#!/usr/bin/env python3
# -*- coding: utf-8 -*-
"""gate_census.py — عدّاد البوابات الحقيقي: **كام ملف بيفشل البناء فعلًا**، مش كام ملف اسمه gate*.

ليه (main، 2026-12-21): عدّاد `truth.py` بيسأل على **الاسم** (`gate*.py`) وعلى **نص** فيه
`--canary` أو `--selftest`. النتيجة رقم متضخم: `gate_common` و`gate/gate_core` مكتبات،
`gate_selftest` مُشغّل، `gate_basmala` أداة، `gate_pins_match` أداة CI. عدّاد بيسأل على الاسم
مش على الوظيفة = عدّاد بيكذب.

التعريف المستخدم هنا — بوابة = ملف بيقدر **يفشل** (exit غير صفري) على شرط في الشجرة:
  · مش مكتبة: ليه `__main__` أو `sys.exit(...)` على المستوى الأعلى
  · مش كاناري بوابة تانية: الاسم مش `*_selftest.py` ولا `gate_selftest.py`
  · مش مُشغّل: مش بيشغّل بوابات تانية (gate_all · gate_run)
  · مش أداة: مش في `tools/GATE_NOT_GATES.tsv` بسبب مكتوب
و«موصول» = بيتنادى من `tools/gates.py` (سجل GATES) أو من `gate_all.py` (SUBPROC) أو من
`.github/workflows/*.yml`. البوابة اللي محدش بيناديها ما بتفشّلش أي بناء.

الاستخدام:
    python3 tools/gate_census.py [tree]
    python3 tools/gate_census.py [tree] --canary     # يزرع مكتبة/مُشغّل/بوابة ويشترط العدّ الصح
    python3 tools/gate_census.py [tree] --tsv tools/GATE_CENSUS.tsv
"""
import os
import re
import sys

NOT_GATES_TSV = os.path.join('tools', 'GATE_NOT_GATES.tsv')
EXCLUDE_NAMES = {'gate_all_wire.py', 'gates.py'}


def _read(path):
    try:
        return open(path, encoding='utf-8', errors='replace').read()
    except OSError:
        return ''


def not_gate_table(tree):
    """{rel: reason} من الملف المكتوب — البند اللي بيتشال لازم يكون بالاسم وبسبب."""
    out = {}
    p = os.path.join(tree, NOT_GATES_TSV)
    for line in _read(p).splitlines():
        if not line.strip() or line.startswith('#'):
            continue
        c = line.split('\t')
        if len(c) >= 2:
            out[c[0].strip()] = c[1].strip()
    return out


def wired(tree):
    """أسماء الموديولات اللي بيتنادى عليها من سجل gates.py أو من gate_all.py أو من workflows."""
    names = set()
    g = _read(os.path.join(tree, 'tools', 'gates.py'))
    names |= set(re.findall(r'import\s+(gate_[a-z0-9_]+)', g))
    names |= set(re.findall(r'from\s+(gate_[a-z0-9_]+)\s+import', g))
    a = _read(os.path.join(tree, 'tools', 'gate_all.py'))
    names |= set(re.findall(r'\(\s*[\'"](gate_[a-z0-9_]+)[\'"]', a))
    wf = os.path.join(tree, '.github', 'workflows')
    if os.path.isdir(wf):
        for f in sorted(os.listdir(wf)):
            t = _read(os.path.join(wf, f))
            names |= set(re.findall(r'(gate[a-z0-9_]*\.py)', t))
            names |= set(re.findall(r'tools/(gate[a-z0-9_]+)', t))
    return names


def wiring_table(tree):
    """{rel: status} من `tools/GATE_WIRING.tsv` — البوابة اللي ليها سطر مش «معلّقة».

    2026-12-21 (main): «بوابة مش موصولة = مش بوابة». فكل بوابة مش موصولة لازم يكون لها سطر:
    `wire` (دخلت gate_all) أو `artifact-required` / `external` (مستحيل تتقاس على الشجرة،
    وبتظهر في التقرير «مش مقاسة»).
    """
    out = {}
    for line in _read(os.path.join(tree, 'tools', 'GATE_WIRING.tsv')).splitlines():
        if not line.strip() or line.startswith('#'):
            continue
        c = line.split('\t')
        if len(c) >= 2 and c[0] != 'path':
            out[c[0].strip()] = c[1].strip()
    return out


def census(tree='.'):
    """(بوابات, منها بكاناري, منها موصولة, [غير-بوابات]) — الحكم على الوظيفة مش على الاسم."""
    table = not_gate_table(tree)
    gate_rows, not_gate = [], []
    w = wired(tree)
    for dp, _dn, fn in os.walk(os.path.join(tree, 'tools')):
        for f in sorted(fn):
            if not (f.startswith('gate') and f.endswith('.py')) or f in EXCLUDE_NAMES:
                continue
            p = os.path.join(dp, f)
            rel = os.path.relpath(p, tree).replace(os.sep, '/')
            t = _read(p)
            if rel in table:
                not_gate.append((rel, table[rel]))
                continue
            if f.endswith('_selftest.py') or f == 'gate_selftest.py':
                not_gate.append((rel, 'كاناري/سيلفتست لبوابة تانية — مش بوابة مستقلة'))
                continue
            has_main = '__main__' in t
            top_exit = bool(re.search(r'^sys\.exit\(', t, re.M))
            # بوابة سجل: بتعرّف `def gate(root)` أو `GID = "Gxxx"` — بوابة حتى لو مالهاش __main__
            # (شكل عشرات البوابات في tools/ اللي بتتنادى بالاستيراد من gates.py).
            registry_gate = bool(re.search(r'^def gate\(', t, re.M)
                                 or re.search(r'^GID\s*=\s*["\']', t, re.M)
                                 or (f[:-3] in w))     # مستورد من gates.py أو من مشغّل = بوابة
            if not (has_main or top_exit or registry_gate):
                not_gate.append((rel, 'مكتبة: مفيش مسار تنفيذ ولا `def gate(`/`GID` — مش بتفشل بناء'))
                continue
            gate_rows.append({'path': rel, 'canary': ('--canary' in t) or ('--selftest' in t),
                              'wired': (f in w) or (f[:-3] in w)})
    return gate_rows, not_gate


def canary():
    import shutil
    import tempfile
    sys.path.insert(0, os.path.dirname(os.path.abspath(__file__)))
    from canary_harness import run

    base = tempfile.mkdtemp(prefix='census-canary-')
    try:
        t = os.path.join(base, 't')
        os.makedirs(os.path.join(t, 'tools', 'gate'))
        os.makedirs(os.path.join(t, '.github', 'workflows'))

        def put(rel, body):
            p = os.path.join(t, rel)
            os.makedirs(os.path.dirname(p), exist_ok=True)
            open(p, 'w', encoding='utf-8').write(body)

        put('tools/gate_real.py', 'import sys\nif __name__ == "__main__":\n    sys.exit(1)\n')
        put('tools/gate_lib.py', 'def scan(root):\n    return []\n')
        put('tools/gate_other_selftest.py', 'import sys\nif __name__ == "__main__":\n    sys.exit(0)\n')
        put('tools/gate_helper.py', 'import sys\nif __name__ == "__main__":\n    sys.exit(0)\n')
        put('tools/GATE_NOT_GATES.tsv', 'tools/gate_helper.py\tأداة مساعدة مش بوابة\n')
        put('tools/gate_all.py', 'SUBPROC = [("gate_real", "root", 60, "")]\n')
        put('.github/workflows/ci.yml', 'run: python3 tools/gate_real.py .\n')

        def counts():
            g, ng = census(t)
            paths = sorted(r['path'] for r in g)
            return paths, sorted(x[0] for x in ng)

        def case(want_gates, want_not):
            paths, ng = counts()
            return (paths == want_gates and ng == want_not), 'gates=%s not=%s' % (paths, ng)

        return run('GATE_CENSUS', [
            ("مكتبة/سيلفتست/أداة مش بوابات ⇒ العدّ ١", True,
             lambda: case(['tools/gate_real.py'],
                          sorted(['tools/gate_all.py', 'tools/gate_lib.py', 'tools/gate_helper.py',
                                  'tools/gate_other_selftest.py']))),
            ("مكتبة بلا __main__ بتتشال حتى لو اسمها gate", True,
             lambda: (counts()[0] == ['tools/gate_real.py'], str(counts()))),
            ("أداة مكتوبة بالاسم في GATE_NOT_GATES بتتشال", True,
             lambda: ('tools/gate_helper.py' in counts()[1], str(counts()[1]))),
        ])
    finally:
        shutil.rmtree(base, ignore_errors=True)


def main(argv):
    flags = [a for a in argv if a.startswith('--')]
    pos = [a for a in argv if not a.startswith('--')]
    tree = pos[0] if pos else '.'
    if '--canary' in flags or '--selftest' in flags:
        print('== كاناري gate_census')
        return canary()
    gates, not_gate = census(tree)
    with_canary = [r for r in gates if r['canary']]
    wire_tbl = wiring_table(tree)
    for r in gates:
        if not r['wired'] and r['path'] in wire_tbl:
            r['wired'] = True
            r['via'] = wire_tbl[r['path']]
    wired_ok = [r for r in gates if r['wired']]
    print('بوابات=%d · بكاناري=%d · بلا كاناري=%d · موصولة=%d · مش موصولة=%d · مش بوابات=%d'
          % (len(gates), len(with_canary), len(gates) - len(with_canary),
             len(wired_ok), len(gates) - len(wired_ok), len(not_gate)))
    # 2026-12-21 (main): الأسماء مش العدد. «٧٣ بلا كاناري» رقم بلا اسم = رقم بلا فعل.
    print('بلا-كاناري: ' + ' '.join(sorted(os.path.basename(r['path'])[:-3] for r in gates if not r['canary'])))
    # 2026-12-21 (main): بوابة بلا كاناري أو بلا مشغّل = NOT_MEASURED، مش شغالة.
    effective = [r for r in gates if r['canary'] and r['wired']]
    print('فعّالة (موصولة + كاناري بيمسك)=%d/%d · NOT_MEASURED=%d/%d'
          % (len(effective), len(gates), len(gates) - len(effective), len(gates)))
    no_canary = sorted(r['path'] for r in gates if not r['canary'])
    if '--list-no-canary' in flags:
        for p in no_canary:
            print('   بلا كاناري: %s%s' % (p, (' · ' + wire_tbl[p]) if p in wire_tbl else ''))
    for status in ('artifact-required', 'external'):
        n = len([r for r in gates if r.get('via') == status])
        if n:
            print('  %-18s %d بوابة — بتظهر «مش مقاسة» بسبب مكتوب، مش ناجحة' % (status, n))
    for rel, why in not_gate:
        print('  مش بوابة: %-52s %s' % (rel, why))
    unwired = sorted(r['path'] for r in gates if not r['wired'])
    if unwired:
        print('بوابات مش موصولة بأي مشغّل/CI (%d):' % len(unwired))
        for p in unwired[:40]:
            print('   -', p)
    out = None
    for a in argv:
        if a.startswith('--tsv='):
            out = a.split('=', 1)[1]
    if out:
        with open(os.path.join(tree, out), 'w', encoding='utf-8') as f:
            f.write('path\tcanary\twired\n')
            for r in sorted(gates, key=lambda x: x['path']):
                f.write('%s\t%s\t%s\n' % (r['path'], int(r['canary']), int(r['wired'])))
    return 0


if __name__ == '__main__':
    sys.exit(main(sys.argv[1:]))
