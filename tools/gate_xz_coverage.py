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
  python3 tools/gate_xz_coverage.py --canary   # APK مصنوع: كل عطل لازم يتمسك

كود الخروج: ٠ = التغطية كاملة (والكاناري مسك) · ١ = مشكلة أو كاناري فوّت.

2026-12-21: الكاناري القديم كان بيضيف «شلت سطر المانيفست» في قايمة المشاكل بإيده — كان بيثبت
إن السكربت بيطبع FAIL، مش إنه بيكشف تغطية ناقصة. بقى بيبني APK فيه العطل فعلًا.
"""
import argparse
import shutil
import sys
import tempfile
import zipfile

EXT = ('.js', '.json', '.txt', '.tsv')
MANIFEST = 'xz_manifest.manifest'
GID = 'G502'


def problems(apk):
    """قايمة المشاكل من الـAPK نفسه. فاضية = PASS."""
    z = zipfile.ZipFile(apk)
    assets = [i.filename[len('assets/'):] for i in z.infolist() if i.filename.startswith('assets/')]
    raw = [n for n in assets if n.lower().endswith(EXT)]
    xz = [n for n in assets if n.endswith('.xz')]
    man_lines = []
    if MANIFEST in assets:
        txt = z.read('assets/' + MANIFEST).decode('utf-8')
        man_lines = [l.split('\t')[0] for l in txt.splitlines() if l.strip() and not l.startswith('#')]

    out = []
    for n in raw:
        out.append('خام في الـAPK ومش مضغوط: ' + n)
    man = set(man_lines)
    for n in xz:
        if n[:-3] not in man:
            out.append('مضغوط وبلا سطر مانيفست: ' + n)
    for n in man_lines:
        if (n + '.xz') not in assets:
            out.append('سطر مانيفست بلا ملف: ' + n)
    if len(man_lines) != len(xz):
        out.append('عدد سطور المانيفست (%d) ≠ عدد .xz (%d)' % (len(man_lines), len(xz)))
    return out, len(raw), len(xz), len(man_lines)


def canary():
    from canary_harness import run
    base = tempfile.mkdtemp(prefix='xz-cov-canary-')

    def mk(name, files):
        apk = '%s/%s.apk' % (base, name)
        with zipfile.ZipFile(apk, 'w') as z:
            for n, body in files.items():
                z.writestr('assets/' + n, body)
        return apk

    def verdict(apk):
        probs, r, x, m = problems(apk)
        return (not probs), 'raw=%d xz=%d manifest=%d · %s' % (r, x, m, probs[:2])

    man_ok = 'data/a.js\n# تعليق\ndata/b.json\n'
    clean = mk('clean', {'data/a.js.xz': b'x', 'data/b.json.xz': b'x', MANIFEST: man_ok})
    raw_left = mk('raw', {'data/a.js': b'x', 'data/a.js.xz': b'x', 'data/b.json.xz': b'x',
                          MANIFEST: man_ok})
    man_short = mk('manshort', {'data/a.js.xz': b'x', 'data/b.json.xz': b'x',
                                MANIFEST: 'data/a.js\n'})
    man_ghost = mk('ghost', {'data/a.js.xz': b'x', 'data/b.json.xz': b'x',
                             MANIFEST: man_ok + 'data/ghost.txt\n'})
    try:
        return run(GID, [
            ("كل نصي مضغوط والمانيفست مغطّي ⇒ PASS", True, lambda: verdict(clean)),
            ("أصل نصي خام في الـAPK ⇒ FAIL", False, lambda: verdict(raw_left)),
            ("ملف مضغوط بلا سطر مانيفست ⇒ FAIL", False, lambda: verdict(man_short)),
            ("سطر مانيفست بلا ملف ⇒ FAIL", False, lambda: verdict(man_ghost)),
        ])
    finally:
        shutil.rmtree(base, ignore_errors=True)


def main():
    ap = argparse.ArgumentParser()
    ap.add_argument('--apk')
    ap.add_argument('--canary', action='store_true')
    ap.add_argument('--selftest', action='store_true')
    a = ap.parse_args()
    if a.canary or a.selftest:
        print('== كاناري %s' % GID)
        return canary()
    if not a.apk:
        print('⛔ GATE FAIL — لازم --apk (أو --canary)')
        return 1
    probs, r, x, m = problems(a.apk)
    print('text_assets_raw=%d  xz=%d  manifest=%d' % (r, x, m))
    for p in probs[:10]:
        print('  ' + p)
    if probs:
        print('⛔ GATE FAIL — %d مشكلة' % len(probs))
        return 1
    print('GATE OK — %d أصلًا نصيًا، كلهم .xz، والمانيفست بيغطيهم' % x)
    return 0


if __name__ == '__main__':
    sys.exit(main())
