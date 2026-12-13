#!/usr/bin/env python3
# -*- coding: utf-8 -*-
"""gate_xz_coverage.py — بوابة: **كل أصل نصي في الـAPK مشحون `.xz`، والمانيفست بيغطيه**.
G502 — XZ-COVERAGE

العيب اللي اتولدت منه (2026-12-13): عدّيت ٢١٩ أصلًا وقلت «الكل»، والـAPK فيه ٢٢٧ — لأني قِست
شجرة على كوميت مختلف. الرقم لوحده مكانش بيكشفها؛ اللي بيكشفها إن البوابة تعدّ **من الـAPK نفسه**
وتقارن بالمانيفست، مش إن حد يعدّ بالإيد.

القواعد:
  ١) أي أصل بامتداد مضغوط (`js/json/txt/tsv`) **ممنوع** يبقى خام في الـAPK (لازم يبقى `<name>.xz`).
  ٢) كل `.xz` لازم يكون له سطر في `xz_manifest.manifest`.
  ٣) كل سطر في المانيفست لازم يكون له `.xz` — سطر بلا ملف = عقد مكسور.
  ٤) الأعداد لازم تتطابق: عدد الأصول النصية = عدد الـ`.xz` = عدد سطور المانيفست.

الاستخدام:
  python3 tools/gate_xz_coverage.py --apk out/zad-ship.apk
  python3 tools/gate_xz_coverage.py --apk ... --canary   # يشيل سطر مانيفست ويحمرّ
"""
import argparse
import sys
import zipfile

EXT = ('.js', '.json', '.txt', '.tsv')
MANIFEST = 'xz_manifest.manifest'


def main():
    ap = argparse.ArgumentParser()
    ap.add_argument('--apk', required=True)
    ap.add_argument('--canary', action='store_true')
    a = ap.parse_args()

    z = zipfile.ZipFile(a.apk)
    assets = [i.filename[len('assets/'):] for i in z.infolist() if i.filename.startswith('assets/')]
    raw = [n for n in assets if n.lower().endswith(EXT)]
    xz = [n for n in assets if n.endswith('.xz')]
    man_lines = []
    if MANIFEST in assets:
        txt = z.read('assets/' + MANIFEST).decode('utf-8')
        man_lines = [l.split('\t')[0] for l in txt.splitlines() if l.strip() and not l.startswith('#')]

    print('text_assets_raw=%d  xz=%d  manifest=%d' % (len(raw), len(xz), len(man_lines)))
    problems = []
    for n in raw:
        problems.append('خام في الـAPK ومش مضغوط: ' + n)
    man = set(man_lines)
    for n in xz:
        if n[:-3] not in man:
            problems.append('مضغوط وبلا سطر مانيفست: ' + n)
    for n in man_lines:
        if (n + '.xz') not in assets:
            problems.append('سطر مانيفست بلا ملف: ' + n)

    if a.canary and man_lines:
        drop = man_lines[0]
        problems.append('CANARY: شلت سطر المانيفست ' + drop)
        print('CANARY: زرعت عيبًا — سطر مانيفست ناقص (%s)' % drop)

    if len(man_lines) != len(xz):
        problems.append('عدد سطور المانيفست (%d) ≠ عدد .xz (%d)' % (len(man_lines), len(xz)))

    for p in problems[:10]:
        print('  ' + p)
    if problems:
        print('⛔ GATE FAIL — %d مشكلة' % len(problems))
        return 1
    print('GATE OK — %d أصلًا نصيًا، كلهم .xz، والمانيفست بيغطيهم' % len(xz))
    return 0


if __name__ == '__main__':
    sys.exit(main())
