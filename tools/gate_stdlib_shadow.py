#!/usr/bin/env python3
# -*- coding: utf-8 -*-
"""gate_stdlib_shadow.py — بوّابة: ممنوع أي ملف في `tools/` اسمه اسم وحدة من المكتبة القياسية.

ليه (عيب مقيس 2026-12-14): `tools/numbers.py` كان بيحجب وحدة `numbers` بتاعة stdlib، و`sys.path[0]`
بيبقى `tools/` لما تشغّل `python3 tools/<x>.py`، فـ`import numpy` و`import decimal` (جوّه Pillow)
بيرموا:
    AttributeError: module 'numbers' has no attribute 'Integral'
النتيجة: **٣ أدوات صور في `tools/` عمرها ما اشتغلت** — `png_to_webp.py` و`gen_app_icons.py` و
`make_section_icons.py`. الأداة كانت في الشجرة ومحدش لاحظ إنها بتفشل قبل أول سطر.

الفحص: أي `<name>.py` في `tools/` (أو في جذر الريبو، لأنه بيتحط على `sys.path` في بعض المسارات)
بحيث `<name>` ∈ `sys.stdlib_module_names` ⇒ FAIL بالاسم والمسار.

  python3 tools/gate_stdlib_shadow.py --tree .            # الفحص
  python3 tools/gate_stdlib_shadow.py --tree . --canary   # يزرع حجبًا ويتأكد إن البوابة بتحمر
"""
import argparse
import os
import sys


def scan(root):
    std = set(sys.stdlib_module_names)
    hits = []
    for d in (os.path.join(root, 'tools'), root):
        if not os.path.isdir(d):
            continue
        for dirpath, _dirs, files in os.walk(d):
            # أدوات متداخلة (tools/gate/…) بتتحط على المسار كمان
            for f in files:
                if not f.endswith('.py'):
                    continue
                base = f[:-3]
                if base in std:
                    hits.append(os.path.relpath(os.path.join(dirpath, f), root))
    return sorted(set(hits))


def main():
    ap = argparse.ArgumentParser()
    ap.add_argument('--tree', default='.')
    ap.add_argument('--canary', action='store_true')
    a = ap.parse_args()

    if a.canary:
        probe = os.path.join(a.tree, 'tools', 'types.py')
        with open(probe, 'w', encoding='utf-8') as f:
            f.write('# canary\n')
        try:
            hits = scan(a.tree)
            ok = 'tools/types.py' in hits
            print('CANARY: %s — %s' % ('OK (البوابة بتحمر على حجب مزروع)' if ok else 'FAIL (البوابة ما شافتش الحجب)', hits))
            return 0 if ok else 1
        finally:
            os.remove(probe)

    hits = scan(a.tree)
    if hits:
        print('GATE STDLIB-SHADOW: FAIL — %d ملفًا اسمه اسم وحدة stdlib:' % len(hits))
        for h in hits:
            print('  ' + h)
        print('الحل: غيّر الاسم (مثال: numbers.py → numbers_registry.py) وحدّث النداءات.')
        return 1
    print('GATE STDLIB-SHADOW: OK — مفيش ملف في tools/ بيحجب وحدة stdlib (%d اسمًا مفحوصًا)' % len(sys.stdlib_module_names))
    return 0


if __name__ == '__main__':
    sys.exit(main())
