#!/usr/bin/env python3
# -*- coding: utf-8 -*-
"""gate_member_assert_imports.py — دوال Compose العضوية ما تتستوردش كأنها دوال حرة.

ليه (٢٠٢٦-١٢-١٤، أربع مرات في ليلة واحدة): `assertExists` و`assertDoesNotExist` دول **دوال عضوية**
على `SemanticsNodeInteraction`، مش دوال حرة. سطر زي
`import androidx.compose.ui.test.assertExists` بيكسر `compileDebugUnitTestKotlin` بعد ~٢٠ دقيقة رن.

القاعدة كانت سطر `grep` جوّه `.github/workflows/gate-selftest.yml` — يعني **بلا كاناري**:
مفيش حاجة تثبت إنها بتمسك العيب اللي اتولدت عشانه. الملف ده بيحوّلها لبوابة بكاناري في الاتجاهين.

    python3 tools/gate_member_assert_imports.py [ROOT]
    python3 tools/gate_member_assert_imports.py --canary
"""
import os
import re
import sys

RX = re.compile(r'^\s*import\s+androidx\.compose\.ui\.test\.(assertExists|assertDoesNotExist)\b', re.M)
GID = 'MEMBER_ASSERT_IMPORTS'


def scan(root):
    hits = []
    base = os.path.join(root, 'app', 'src')
    for dp, _dn, fn in os.walk(base):
        for f in fn:
            if not f.endswith(('.kt', '.java')):
                continue
            p = os.path.join(dp, f)
            try:
                t = open(p, encoding='utf-8', errors='replace').read()
            except OSError:
                continue
            for m in RX.finditer(t):
                hits.append((os.path.relpath(p, root), t[:m.start()].count('\n') + 1, m.group(0).strip()))
    return hits


def canary():
    import tempfile
    ok = True
    with tempfile.TemporaryDirectory() as d:
        p = os.path.join(d, 'app/src/test/java/x/Canary.kt')
        os.makedirs(os.path.dirname(p))

        def run(label, body, want):
            nonlocal ok
            open(p, 'w', encoding='utf-8').write(body)
            hits = scan(d)
            got = 1 if hits else 0
            good = (got == want)
            ok = ok and good
            print('CANARY %s %-14s hits=%d متوقع=%d %s'
                  % (GID, label, got, want, 'OK' if good else 'FAIL — اتجاه غلط'))

        run('نضيف', 'package x\nimport androidx.compose.ui.test.assertIsDisplayed\n', 0)
        run('import عضوي', 'package x\nimport androidx.compose.ui.test.assertExists\n', 1)
        run('import مع مسافة', 'package x\n  import androidx.compose.ui.test.assertDoesNotExist\n', 1)
        # سالب مهم: نداء عادي بلا import مايتحسبش — العيب هو الـimport مش النداء.
        run('نداء بلا import', 'package x\nfun t(n: Any) { n.assertExists() }\n', 0)
    print('CANARY %s %s' % (GID, 'OK' if ok else 'FAIL'))
    return 0 if ok else 1


def main(argv):
    args = [a for a in argv if not a.startswith('--')]
    if '--canary' in argv:
        return canary()
    root = args[0] if args else '.'
    hits = scan(root)
    print('%s=%d' % (GID, len(hits)))
    if hits:
        for path, line, text in hits:
            print('  %s:%d %s' % (path, line, text))
        print('::error::%d سطر بيستورد دالة عضوية كأنها دالة حرة — الكومبايل هيفشل' % len(hits))
        return 1
    return 0


if __name__ == '__main__':
    sys.exit(main(sys.argv[1:]))
