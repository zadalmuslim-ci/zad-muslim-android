#!/usr/bin/env python3
# -*- coding: utf-8 -*-
"""gate_xz_ext.py — بوابة: قايمة الامتدادات المضغوطة في الأداة == قايمة القارئ في الكود.
G501 — XZ-EXT-PARITY

العيب اللي اتولدت منه (2026-12-13): `tools/xz_assets.py` بيضغط امتدادات (EXT) و`AssetIo.isText()`
في Kotlin بيحاول `.xz` لامتدادات. لو القايمتين اختلفوا، الملف بيتضغط ومحدش بيقراه — أو الكود
بيدوّر على `.xz` مش موجود. الفرق بين القايمتين مش بيبان في أي كومبايل ولا تست.

الاستخدام:
  python3 tools/gate_xz_ext.py [--tree .]
  python3 tools/gate_xz_ext.py --tree . --canary    # يزرع اختلافًا ويحمرّ
"""
import argparse
import os
import re
import sys


def tool_ext(tree):
    s = open(os.path.join(tree, 'tools/xz_assets.py'), encoding='utf-8').read()
    m = re.search(r'^EXT\s*=\s*\((.*?)\)', s, re.M | re.S)
    if not m:
        raise SystemExit('EXT مش موجود في xz_assets.py')
    return set(re.findall(r"'([^']+)'", m.group(1)))


def reader_ext(tree):
    s = open(os.path.join(tree, 'app/src/main/java/com/zadmuslim/app2/AssetIo.kt'), encoding='utf-8').read()
    body = s[s.find('private fun isText'):]
    body = body[:body.find('}')]
    return set(re.findall(r'endsWith\("(\.[^"]+)"\)', body))


def main():
    ap = argparse.ArgumentParser()
    ap.add_argument('--tree', default='.')
    ap.add_argument('--canary', action='store_true')
    a = ap.parse_args()

    t = tool_ext(a.tree)
    r = reader_ext(a.tree)
    print('tool EXT   = %s' % sorted(t))
    print('reader EXT = %s' % sorted(r))

    if a.canary:
        t.add('.canary')
        print('CANARY: زودت .canary في ناحية الأداة بس')

    if t != r:
        print('⛔ GATE FAIL — القايمتان مختلفتان: tool-only=%s · reader-only=%s'
              % (sorted(t - r), sorted(r - t)))
        return 1
    print('GATE OK — نفس القايمة في الاتجاهين (%d امتدادًا)' % len(t))
    return 0


if __name__ == '__main__':
    sys.exit(main())
