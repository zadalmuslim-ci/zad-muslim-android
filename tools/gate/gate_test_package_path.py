#!/usr/bin/env python3
# -*- coding: utf-8 -*-
"""tools/gate/gate_test_package_path.py — اسم الكلاس اللي الـCI بينده بيه بيتولّد من المسار.

العيب اللي البوابة اتولدت عشانه (مقاس 2026-12-22 على `6d54304`):
`app-tests.yml` بيبني اسم الفلتر من **مسار الملف**:

    fq = os.path.relpath(p, root)[:-3].replace(os.sep, ".")

والكلاس المترجم بيقعد في الـ`package` المكتوب جوّه الملف. فسبع ملفات كان الـ`package` بتاعها
مش مطابق لمجلدها، و`--tests com.zadmuslim.app2.DeedsTest` ما كانش بيطابق
`com.zadmuslim.app2.deeds.DeedsTest` ⇒ **٥٣ تست ما اتنفّذوا ولا مرة**، والشِردات بتاعتهم كانت
بتطلع `NO_XML` بلا سبب مفهوم.

القاعدة: مسار الملف تحت `<module>/src/test/java` (بعد تحويل الفواصل لنقاط) = الـ`package` جوّه الملف.
ملف بلا `package` في مجلد غير الجذر = FAIL (الكلاس بيقع في default package والفلتر ما بيطابقه).

Usage: gate_test_package_path.py [--tree DIR]
Exit 0 = كل ملف مطابق · 1 = فيه عدم تطابق أو صفر ملفات (صفر مدخل ≠ PASS).
"""
import argparse
import os
import re
import sys

PKG = re.compile(r'^\s*package\s+([\w.]+)\s*;?\s*$', re.M)
SUFFIXES = ('.kt', '.java')


def roots(tree):
    """كل `<module>/src/test/java` اللي في الشجرة — بيتكتشف، مش قايمة مكتوبة بإيد."""
    out = []
    for name in sorted(os.listdir(tree)):
        base = os.path.join(tree, name, 'src', 'test', 'java')
        if os.path.isdir(base):
            out.append((name, base))
    return out


def scan(tree):
    """[(rel_path, declared_package, path_package)] لكل ملف تست."""
    rows = []
    for module, base in roots(tree):
        for dp, _dn, fns in os.walk(base):
            for fn in sorted(fns):
                if not fn.endswith(SUFFIXES):
                    continue
                p = os.path.join(dp, fn)
                rel = os.path.relpath(p, base)
                want = os.path.dirname(rel).replace(os.sep, '.')
                txt = open(p, encoding='utf-8', errors='replace').read()
                m = PKG.search(txt)
                rows.append((module + '/src/test/java/' + rel.replace(os.sep, '/'),
                             m.group(1) if m else '', want))
    return rows


def check(tree):
    rows = scan(tree)
    if not rows:
        return 'FAIL', ['صفر ملف تست — البوابة مش بتقيس حاجة (صفر مدخل ≠ PASS)']
    bad = ['%s: package=%s والمفروض %s' % (rel, "'" + got + "'" if got else "مفيش سطر package", want)
           for rel, got, want in rows if got != want]
    if bad:
        return 'FAIL', ['%d من %d ملف الـpackage مش مطابق للمجلد' % (len(bad), len(rows))] + bad[:40]
    return 'PASS', ['ملفات=%d · صفر عدم تطابق (كل اسم كلاس بيطابق اسم الفلتر اللي الـCI بينده بيه)' % len(rows)]


def main(argv=None):
    ap = argparse.ArgumentParser()
    ap.add_argument('--tree', default='.')
    ap.add_argument('--json', action='store_true')
    args = ap.parse_args(argv)
    verdict, rep = check(args.tree)
    if args.json:
        import json
        print(json.dumps({'verdict': verdict, 'report': rep}, ensure_ascii=False))
    else:
        print(verdict)
        for line in rep:
            print('  ' + line)
    return 0 if verdict == 'PASS' else 1


if __name__ == '__main__':
    sys.exit(main())
