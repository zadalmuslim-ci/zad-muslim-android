#!/usr/bin/env python3
# -*- coding: utf-8 -*-
"""أسماء الـdrawables المشحونة → `app/src/main/assets/drawable_names.txt`.

ليه: `ShippedArchive.images()` كان بيعدّد `R.drawable` بالانعكاس (`Class.forName`). ده بيتكسر مع
R8/obfuscation، وممنوع ببوابة `AtomicIoTest.sourceHasNoBannedApis` (الانعكاس في المصدر الأساسي ممنوع).
والبديل «قايمة مكتوبة بالإيد» ممنوع كمان — بتتقادم في أول صورة جديدة.

الحل: القايمة بتتولّد من `res/drawable*` وقت البناء (نفس نمط `xz_assets.py` و`png_to_webp.py`)،
فمصدرها الشجرة نفسها، والتطبيق بيقراها كأصل عادي بلا انعكاس.

الاستخدام:
    python3 tools/gen_drawable_names.py --res app/src/main/res --out app/src/main/assets/drawable_names.txt
"""
import argparse
import os
import sys

SKIP_DIRS = ('drawable-anydpi-v26', 'drawable-anydpi', 'mipmap-anydpi-v26', 'mipmap-anydpi')


def names(res_dir):
    out = set()
    for d in sorted(os.listdir(res_dir)):
        if not (d.startswith('drawable') or d.startswith('mipmap')):
            continue
        if d in SKIP_DIRS:
            continue
        p = os.path.join(res_dir, d)
        if not os.path.isdir(p):
            continue
        for f in os.listdir(p):
            base = f.split('.')[0]
            if base:
                out.add(base)
    return sorted(out)


def main():
    ap = argparse.ArgumentParser()
    ap.add_argument('--res', default='app/src/main/res')
    ap.add_argument('--out', default='app/src/main/assets/drawable_names.txt')
    ap.add_argument('--selftest', action='store_true')
    a = ap.parse_args()
    if a.selftest:
        import tempfile
        with tempfile.TemporaryDirectory() as t:
            os.makedirs(os.path.join(t, 'drawable'))
            os.makedirs(os.path.join(t, 'drawable-night'))
            os.makedirs(os.path.join(t, 'drawable-anydpi-v26'))
            open(os.path.join(t, 'drawable', 'one.png'), 'w').close()
            open(os.path.join(t, 'drawable-night', 'two.webp'), 'w').close()
            open(os.path.join(t, 'drawable-anydpi-v26', 'ic_launcher.xml'), 'w').close()
            got = names(t)
            ok = got == ['one', 'two']
            print('SELFTEST=' + ('OK' if ok else 'FAIL got=%s' % got))
            return 0 if ok else 1
    got = names(a.res)
    if not got:
        print('::error::صفر drawable في %s — المولّد مش لاقي الشجرة' % a.res)
        return 1
    os.makedirs(os.path.dirname(a.out) or '.', exist_ok=True)
    with open(a.out, 'w', encoding='utf-8') as f:
        f.write('\n'.join(got) + '\n')
    print('DRAWABLE_NAMES=%d out=%s' % (len(got), a.out))
    return 0


if __name__ == '__main__':
    sys.exit(main())

