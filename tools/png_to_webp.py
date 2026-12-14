#!/usr/bin/env python3
# -*- coding: utf-8 -*-
"""png_to_webp.py — يحوّل صور PNG في `res/` لـWebP بلا فقد (lossless) بنفس اسم المورد.

القياس (2026-12-13): مجمّع PNG في الـAPK = 1,392,614 بايت (بعد ضغط الـzip).
  • res/**/*.png → WebP lossless: متوسط التوفير المقيس على الأكبر = 40% (مثال: ic_v9_fg 49,677 → 29,188).
  • mushaf_frames/*.png (10 ملفات، 1,462,000 بايت) → AVIF q60 = 212,000 (−85%) بس دي مسارات نصية
    في الكود (`mushaf_frames/d01.png` + بصمات في Integrity.kt)، فتحويلها محتاج تعديل مسارات + repin.

الافتراضي هنا: `res/` بس — المورد بيتنادى بالـID المترجم (R.drawable.x)، فتغيير الامتداد مش بيكسر كود.
الصور في `assets/` بتتساب للأمر `--assets` لأنها مسارات نصية.

بعد التحويل: python3 tools/pin_sync.py .
"""
import argparse
import glob
import os
import sys

# 2026-12-14 (عيب مقيس): `python3 tools/png_to_webp.py` بيفشل قبل ما يبدأ —
#   AttributeError: module 'numbers' has no attribute 'Integral'
# السبب: `sys.path[0]` بيبقى `tools/`، وفيه `tools/numbers.py` (سجل الأرقام)، فـ`import numpy`
# بياخد `numbers` الغلط بدل الـstdlib. الإصلاح: نشيل مجلد السكربت من المسار **قبل** numpy.
_HERE = os.path.dirname(os.path.abspath(__file__))
sys.path[:] = [q for q in sys.path if os.path.abspath(q or '.') != _HERE]

import numpy as np
from PIL import Image

def convert(path, dry):
    """يرجّع (قبل، بعد). بيرفض التحويل لو أي بكسل اختلف — مفيش «مش باين فرق»."""
    n = os.path.getsize(path)
    im = Image.open(path)
    im.load()
    src = im.convert('RGBA') if im.mode in ('P', 'PA', 'LA') else im
    out = os.path.splitext(path)[0] + '.webp'
    # exact=True شرط: بلاها libwebp بيقرّب قيم RGB في البكسلات الشفافة وبعض حالات 4:4:4.
    # قياس 2026-12-13 على 237 صورة: exact=True ⇒ 237/237 مطابقة بالبكسل؛ بلاها 165 صورة اختلفت.
    src.save(out, 'WEBP', lossless=True, quality=100, method=6, exact=True)
    back = Image.open(out)
    back.load()
    back = back.convert(src.mode)
    a, b = np.asarray(src), np.asarray(back)
    if a.shape != b.shape or not np.array_equal(a, b):
        if not dry:
            os.remove(out)
        print('SKIP (بكسل مختلف): %s' % path)
        return 0, n
    m = os.path.getsize(out)
    if m >= n:                      # مكسبش — نسيب الـPNG
        if not dry:
            os.remove(out)
        return 0, n
    if not dry:
        os.remove(path)
    return n, m


def main():
    ap = argparse.ArgumentParser()
    ap.add_argument('--root', default='app/src/main/res')
    ap.add_argument('--assets', default=None, help='مسار أصول (اختياري) لتحويل PNG فيه كمان')
    ap.add_argument('--dry-run', action='store_true')
    a = ap.parse_args()

    before = after = 0
    files = sorted(glob.glob(os.path.join(a.root, '**', '*.png'), recursive=True))
    if a.assets:
        files += sorted(glob.glob(os.path.join(a.assets, '**', '*.png'), recursive=True))
    for p in files:
        n, m = convert(p, a.dry_run)
        before += n
        after += m
        if n > 20000:
            print('%-52s %8d -> %8d' % (os.path.relpath(p), n, m if m else n))
    print('png=%d  %d -> %d  saved=%d' % (len(files), before, after, before - after))
    print('DRY RUN' if a.dry_run else 'done — شغّل python3 tools/pin_sync.py .')
    return 0


if __name__ == '__main__':
    sys.exit(main())
