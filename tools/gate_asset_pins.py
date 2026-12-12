#!/usr/bin/env python3
# -*- coding: utf-8 -*-
"""gate_asset_pins.py — بوابة ASSET-UNPINNED: كل أصل في الـAPK لازم يكون له بصمة في Integrity.

بتشتغل على **الـAPK المبني** مش على الشجرة، لأن الأصول المولّدة (وملفات البناء) بتظهر
في الـAPK بس. الهجوم ٢٣ في `attack50_any.py` بيقيس نفس الحكاية، بس جوه بوابة الهجمات
اللي بتقف على ٣ أعطال معروفة؛ البوابة دي بتفصل السؤال لوحده عشان يبقى أخضر/أحمر بلا ضجيج.

الاستخدام:
    python3 tools/gate_asset_pins.py --apk app/build/outputs/apk/ciTest/x.apk --tree .
    python3 tools/gate_asset_pins.py --selftest          # كاناري: تتأكد إن البوابة بتحمر

الخروج ٠ = كل أصل مختوم · ١ = فيه أصل بلا بصمة أو أصل اتغيّر اسمه في الـAPK.
"""
import argparse
import re
import sys
import zipfile

# استثناءات صريحة بالاسم الكامل — مش نمط. النمط بيفتح باب لكل حاجة تتحط تحت `dexopt/` بعدين.
ALLOW = {
    # ملفات بيولّدها AGP وقت البناء، مش محتوى ومش في الشجرة أصلًا.
    'assets/dexopt/baseline.prof': 'AGP baseline profile — مخرج بناء',
    'assets/dexopt/baseline.profm': 'AGP baseline profile metadata — مخرج بناء',
}


def pins(tree):
    """مسارات الأصول المختومة: مفاتيح Integrity.FILES + Integrity.VOL_FILES."""
    src = open(tree + '/app/src/main/java/com/zadmuslim/app2/Integrity.kt', encoding='utf-8').read()
    root = set(re.findall(r'^\s*"([^"]+)" to Pair\("[0-9a-f]{64}", \d+L\)', src, re.M))
    vol_block = re.search(r'VOL_FILES[^=]*=\s*mapOf\((.*?)\n\s*\)', src, re.S)
    vol = set()
    if vol_block:
        vol = set(re.findall(r'"([^"]+)" to Pair\("[0-9a-f]{64}"', vol_block.group(1)))
    return {'assets/' + p for p in root} | {'assets/vol/' + p for p in vol} | vol


def apk_assets(apk):
    with zipfile.ZipFile(apk) as z:
        return {n for n in z.namelist() if n.startswith('assets/') and not n.endswith('/')}


def check(assets, pinned, allow=ALLOW):
    """يرجّع (unpinned, renamed). `renamed` = أصل بصمته `x.gz` والـAPK فيه `x` — aapt بيفكّ الضغط وبيشيل اللاحقة."""
    unpinned, renamed = [], []
    for a in sorted(assets):
        if a in allow or a in pinned:
            continue
        if a + '.gz' in pinned:
            renamed.append((a, a + '.gz'))
        else:
            unpinned.append(a)
    return unpinned, renamed


def selftest():
    """كاناري: بوابة ما اتمتحنتش = نايمة."""
    pinned = {'assets/a.js', 'assets/b.gz'}
    ok, _ = check({'assets/a.js'}, pinned)
    assert ok == [], ok
    unp, _ = check({'assets/a.js', 'assets/c.js'}, pinned)
    assert unp == ['assets/c.js'], unp
    _, ren = check({'assets/a.js', 'assets/b'}, pinned)
    assert ren == [('assets/b', 'assets/b.gz')], ren
    allowed, _ = check({'assets/dexopt/baseline.prof'}, pinned)
    assert allowed == [], allowed
    print('SELFTEST_OK — البوابة بتحمر على أصل بلا بصمة، وبتشوف الاسم اللي اتغيّر، وبتعدّي الاستثناء الصريح')
    return 0


def main():
    ap = argparse.ArgumentParser()
    ap.add_argument('--apk')
    ap.add_argument('--tree', default='.')
    ap.add_argument('--selftest', action='store_true')
    a = ap.parse_args()
    if a.selftest:
        return selftest()
    if not a.apk:
        print('ASSET_PINS=FAIL لا APK', file=sys.stderr)
        return 1
    assets = apk_assets(a.apk)
    pinned = pins(a.tree)
    unpinned, renamed = check(assets, pinned)
    print('APK_ASSETS=%d PINNED=%d ALLOWED=%d' % (len(assets), len(pinned), len(ALLOW)))
    for a_ in unpinned:
        print('ASSET-UNPINNED: %s' % a_)
    for a_, want in renamed:
        print('ASSET-RENAMED: %s في الـAPK، والبصمة على %s — aapt فكّ ضغط .gz وشال اللاحقة، '
              'والكود بيفتح الاسم اللي فيه .gz فمش هيلاقيه' % (a_, want))
    if unpinned or renamed:
        print('ASSET_PINS=FAIL unpinned=%d renamed=%d' % (len(unpinned), len(renamed)))
        return 1
    print('ASSET_PINS=OK — كل أصل في الـAPK له بصمة')
    return 0


if __name__ == '__main__':
    sys.exit(main())
