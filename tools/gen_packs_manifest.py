#!/usr/bin/env python3
# -*- coding: utf-8 -*-
"""يولّد مانيفست الباكات من فهارس الباكات المبنية نفسها.

ليه الملف ده موجود
-------------------
`gate_loadability.py` بياخد `--packs-manifest`، وdocstring بتاعه بيقول إن المرجع هو مانيفست
مستخرَج من فهارس الباكات المبنية (BUILD_MANIFEST_ALL.tsv) — وكان **مفيش حد بيكتب الملف ده**.
فالبوابة اتشغّلت على `tools/gate/canonical_packs.tsv` (٨ باكات بس)، وطلّعت ٢١ كتاب «مش بيتحمّل»
وهما موجودين في باك الكوربس. البوابة كانت صح، والمدخل الغلط هو المانيفست.

الشكل: سطر لكل مدخل، `pack<TAB>path<TAB>bytes` — bytes = طول المدخل قبل الضغط كما هو في الفهرس.
سطر تعليق في الأول بيوصف الباكات اللي اتقرت. المقارنة في --check على سطور البيانات بس.

Usage:
  gen_packs_manifest.py PACK [PACK ...] [--out BUILD_MANIFEST_ALL.tsv] [--check]
  gen_packs_manifest.py --root DIR      [--out ...] [--check]
Exit: 0 = اتكتب/مطابق · 1 = --check لقى فرق · 2 = مفيش باك اتقرا (غير مقيس)
"""
import argparse
import glob
import os
import sys

sys.path.insert(0, os.path.dirname(os.path.abspath(__file__)))
from pack_content_probe import read_index


def rows_for(path):
    name = os.path.basename(path)
    with open(path, 'rb') as f:
        ver, _cs, _cc, _total, _chunks, files = read_index(f)
    return name, ver, [(name, p, ln) for p, (_st, ln) in files.items()]


def main():
    ap = argparse.ArgumentParser()
    ap.add_argument('packs', nargs='*')
    ap.add_argument('--root', default=None, help='بدل ما تسمّي الباكات: اقرا كل *.pack تحت المجلد ده')
    ap.add_argument('--out', default='BUILD_MANIFEST_ALL.tsv')
    ap.add_argument('--check', action='store_true', help='متكتبش: قارن الموجود واخرج 1 لو مختلف')
    a = ap.parse_args()

    packs = list(a.packs)
    if a.root:
        packs += sorted(glob.glob(os.path.join(a.root, '**', '*.pack'), recursive=True))
    packs = [p for p in packs if os.path.isfile(p)]
    if not packs:
        print('NOT MEASURED: مفيش باك يتقرا — مرّر باك أو --root DIR')
        return 2

    rows, header = [], []
    for p in sorted(packs):
        name, ver, rs = rows_for(p)
        header.append('%s v%d %d bytes %d entries' % (name, ver, os.path.getsize(p), len(rs)))
        rows.extend(rs)
    rows.sort()
    body = ['%s\t%s\t%d' % r for r in rows]
    text = ('# packs manifest من فهارس الباكات المبنية — مكتوب بـ tools/gen_packs_manifest.py، متعدّلوش بإيد\n'
            + ''.join('#   %s\n' % h for h in header)
            + '# pack\tpath\tbytes\n'
            + '\n'.join(body) + '\n')

    if a.check:
        if not os.path.isfile(a.out):
            print('CHECK FAIL: مفيش %s — شغّل من غير --check الأول' % a.out)
            return 1
        old = [l for l in open(a.out, encoding='utf-8').read().splitlines() if l and not l.startswith('#')]
        if old == body:
            print('CHECK OK: %s مطابق (%d مدخل من %d باك)' % (a.out, len(body), len(packs)))
            return 0
        only_old = sorted(set(old) - set(body))
        only_new = sorted(set(body) - set(old))
        print('CHECK FAIL: %s مختلف — في الملف مش في الباك=%d، في الباك مش في الملف=%d'
              % (a.out, len(only_old), len(only_new)))
        for l in only_old[:10]:
            print('  - ' + l)
        for l in only_new[:10]:
            print('  + ' + l)
        return 1

    with open(a.out, 'w', encoding='utf-8') as f:
        f.write(text)
    print('WROTE %s — %d مدخل من %d باك' % (a.out, len(body), len(packs)))
    for h in header:
        print('  ' + h)
    return 0


if __name__ == '__main__':
    sys.exit(main())
