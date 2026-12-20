#!/usr/bin/env python3
# -*- coding: utf-8 -*-
"""Canary G329 — يزرع تلات أعطال، كل واحد لوحده، ولازم التلاتة يحمّرّوا.

(أ) U+00A0 واحد بقى U+0020 — نفس الغلطة اللي اترجعت 2026-12-14.
(ب) حرف واحد اتغيّر (باء ← تاء في أول آية بعد أول علامة حزب).
(ج) علامة تشكيل واحدة اتشالت (سكون U+0652).

الكاناري بيشتغل على شجرة مؤقتة: لينك للمصدر المثبّت + نسخة معدّلة من quran.js.
**صفر تعديل على الشجرة الحقيقية** — الملف الأصلي بيتقرأ بس.

  python3 tools/canary_g329_source.py --root .
"""
import argparse
import json
import os
import shutil
import sys
import tempfile

HERE = os.path.dirname(os.path.abspath(__file__))


def load_gate():
    import importlib.util
    spec = importlib.util.spec_from_file_location('g329s', os.path.join(HERE, 'gate_quran_source.py'))
    m = importlib.util.module_from_spec(spec)
    spec.loader.exec_module(m)
    return m


def run(g, tmp):
    ok, msg = g.gate(tmp)
    return ok, msg


def main():
    ap = argparse.ArgumentParser()
    ap.add_argument('--root', default='.')
    a = ap.parse_args()
    root = os.path.abspath(a.root)
    g = load_gate()
    fails = 0

    quran = os.path.join(root, 'app/src/main/assets/quran.js')
    zp = os.path.join(root, 'tools/quran_source/hafs-3.0.zip')
    raw = open(quran, encoding='utf-8').read()
    i = raw.index('DB.quran=')
    arr = json.loads(raw[i + len('DB.quran='):].strip().rstrip(';'))

    tmp = tempfile.mkdtemp()
    os.makedirs(os.path.join(tmp, 'app/src/main/assets'))
    os.makedirs(os.path.join(tmp, 'tools/quran_source'))
    os.symlink(os.path.abspath(zp), os.path.join(tmp, 'tools/quran_source/hafs-3.0.zip'))
    target = os.path.join(tmp, 'app/src/main/assets/quran.js')

    def write(mut):
        import copy
        d = copy.deepcopy(arr)
        mut(d)
        open(target, 'w', encoding='utf-8').write(raw[:i] + 'DB.quran=' + json.dumps(d, ensure_ascii=False) + ';')

    write(lambda d: None)
    ok, msg = run(g, tmp)
    print('%s | خط الأساس أخضر قبل الزرع' % ('PASS' if ok else 'FAIL'))
    if not ok:
        print('   ', msg)
        fails += 1

    # (أ) U+00A0 واحد ← U+0020
    def mut_a(d):
        for s in d:
            for k, v in enumerate(s['v']):
                if '\u00a0' in v:
                    s['v'][k] = v.replace('\u00a0', ' ', 1)
                    return
    write(mut_a)
    ok, msg = run(g, tmp)
    print('%s | (أ) U+00A0 واحد بقى U+0020 ⇒ %s' % ('PASS' if not ok else 'FAIL', 'FAIL' if not ok else 'ok=True'))
    print('   ', msg)
    fails += 0 if not ok else 1

    # (ب) حرف واحد
    def mut_b(d):
        for s in d:
            for k, v in enumerate(s['v']):
                for pos, ch in enumerate(v):
                    if ch in 'بتث':
                        s['v'][k] = v[:pos] + ('ت' if ch != 'ت' else 'ب') + v[pos + 1:]
                        return
    write(mut_b)
    ok, msg = run(g, tmp)
    print('%s | (ب) حرف واحد اتغيّر ⇒ %s' % ('PASS' if not ok else 'FAIL', 'FAIL' if not ok else 'ok=True'))
    print('   ', msg)
    fails += 0 if not ok else 1

    # (ج) علامة تشكيل واحدة
    def mut_c(d):
        for s in d:
            for k, v in enumerate(s['v']):
                if '\u0652' in v:
                    s['v'][k] = v.replace('\u0652', '', 1)
                    return
    write(mut_c)
    ok, msg = run(g, tmp)
    print('%s | (ج) سكون واحد اتشال ⇒ %s' % ('PASS' if not ok else 'FAIL', 'FAIL' if not ok else 'ok=True'))
    print('   ', msg)
    fails += 0 if not ok else 1

    # MISSING: صفر مصدر
    os.unlink(os.path.join(tmp, 'tools/quran_source/hafs-3.0.zip'))
    ok, msg = run(g, tmp)
    missing = (ok is None and 'MISSING' in msg)
    print('%s | صفر مصدر ⇒ MISSING' % ('PASS' if missing else 'FAIL'))
    fails += 0 if missing else 1

    shutil.rmtree(tmp, ignore_errors=True)
    print('%d/5 PASS' % (5 - fails))
    return 0 if fails == 0 else 1


if __name__ == '__main__':
    sys.exit(main())
