#!/usr/bin/env python3
# -*- coding: utf-8 -*-
"""كاناري G107: عنوان مخترع لازم يخلي البوابة تحمرّ.

الغلطة اللي البوابة موجودة عشانها: قسم عنوانه مش من المصدر (اتولّد أو اتخترع) وبيتعرض
كأنه عنوان المؤلف. الكاناري بيزرعها فعلًا: بياخد ملف أقسامه كلها موثّقة، بيغيّر عنوان
قسم لعنوان مخترع، بيشغّل G107، لازم عدّاد «ناقص» أو «مخالف» يزيد والملف يتسمّى في الخرج،
وبعدها بيرجّع الملف من git.

الاستعمال: python3 tools/canary_g107.py [ROOT]
"""
import importlib.util
import lzma
import json
import os
import re
import subprocess
import sys

ROOT = sys.argv[1] if len(sys.argv) > 1 else '.'
VOL = 'usul01.lzma'
PATH = os.path.join(ROOT, 'app/src/main/assets/vol/data/oi_lz', VOL)
FAKE = 'عنوان مخترع كاناري لا أصل له في المصدر'


def load_g107():
    spec = importlib.util.spec_from_file_location('gates_mod', os.path.join(ROOT, 'tools/gates.py'))
    m = importlib.util.module_from_spec(spec)
    sys.modules['gates_mod'] = m
    spec.loader.exec_module(m)
    return m.G107


def counters(msg):
    out = {}
    for k in ('ناقص', 'مخالف', 'زايد'):
        mm = re.search(k + r'=(\d+)', msg or '')
        out[k] = int(mm.group(1)) if mm else -1
    return out


def rewrite_title(path, new_title):
    raw = open(path, 'rb').read()
    xz = raw[:6] == b'\xfd7zXZ\x00'
    text = lzma.decompress(raw, format=lzma.FORMAT_AUTO).decode('utf-8')
    m = re.search(r'(DB\.oi\["[^"]+"\]=)(\[.*\])(;?\s*)$', text, re.S)
    arr = json.loads(m.group(2))
    # G107 only demands provenance for NON-inherited sections (it[2] & 1). Planting on an
    # inherited row leaves the gate green and the canary meaningless.
    idx = next(i for i, x in enumerate(arr)
               if isinstance(x, list) and (x[0] or '').strip()
               and not (len(x) > 2 and isinstance(x[2], int) and (x[2] & 1)))
    old = arr[idx][0]
    arr[idx][0] = new_title
    # keep the JS wrapper: dropping `DB.oi["x"]=` made the gate skip the file entirely and the
    # canary reported a false pass. The planted defect must be the ONLY change.
    body = m.group(1) + json.dumps(arr, ensure_ascii=False) + (m.group(3) or '')
    if xz:
        data = lzma.compress(body.encode('utf-8'), format=lzma.FORMAT_XZ)
    else:
        data = lzma.compress(body.encode('utf-8'), format=lzma.FORMAT_ALONE,
                             filters=[{'id': lzma.FILTER_LZMA1, 'dict_size': 2 << 20, 'lc': 2, 'lp': 0, 'pb': 0}])
    open(path, 'wb').write(data)
    return old, idx


def main():
    if not os.path.isfile(PATH):
        print('MISSING — %s not in the tree; the canary cannot run' % PATH)
        return 2
    G107 = load_g107()
    ok0, msg0 = G107(ROOT)
    c0 = counters(msg0)
    print('before: ok=%s ناقص=%d مخالف=%d' % (ok0, c0['ناقص'], c0['مخالف']))

    old, idx = rewrite_title(PATH, FAKE)
    print('planted: %s#%d «%s» -> «%s»' % (VOL, idx, old[:30], FAKE))
    try:
        ok1, msg1 = G107(ROOT)
        c1 = counters(msg1)
        named = VOL in (msg1 or '')
        print('after : ok=%s ناقص=%d مخالف=%d named_in_output=%s' % (ok1, c1['ناقص'], c1['مخالف'], named))
        moved = (c1['ناقص'] > c0['ناقص']) or (c1['مخالف'] > c0['مخالف'])
        caught = (not ok1) and moved
        print(('PASS' if caught else 'FAIL'), '| planted invented title turns G107 red')
    finally:
        subprocess.run(['git', '-C', ROOT, 'checkout', '--', os.path.relpath(PATH, ROOT)], check=False)
        print('restored', VOL)

    ok2, msg2 = G107(ROOT)
    c2 = counters(msg2)
    same = (c2['ناقص'], c2['مخالف']) == (c0['ناقص'], c0['مخالف'])
    print(('PASS' if same else 'FAIL'), '| after restore the counters are back to the before state')
    return 0 if (caught and same) else 1


if __name__ == '__main__':
    sys.exit(main())
