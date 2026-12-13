#!/usr/bin/env python3
# -*- coding: utf-8 -*-
"""xz_assets.py — يضغط أصول النصوص (js/json/txt/tsv) بصيغة .xz جوّه الشجرة.

ليه: الـAPK بيخزّن الأصول بـdeflate. على الأصول الحقيقية المشحونة (٢٢٧ ملفًا، ٢٥١٬٥٢٢٬٥٥٨ بايت خام):
  zip deflate-6 = 55,521,078 · gzip -9 = 53,171,361 · **xz -9e = 36,397,644** ⇒ توفير 19,123,434 بايت.
الفك بـ`org.tukaani:xz:1.9` المشحونة أصلًا (ZpkReader/LazyData بيستخدموها)، فالتكلفة صفر بايت.

الاستخدام:
  python3 tools/xz_assets.py --tree app/src/main/assets            # يكتب <file>.xz + المانيفست
  python3 tools/xz_assets.py --tree app/src/main/assets --dry-run  # يقيس ويطبع، وميكتبش
  python3 tools/xz_assets.py --tree app/src/main/assets --clean    # يشيل ملفات .xz

الملفات الأصلية **مش بتتشال من الشجرة**: الاختبارات بتقرأ من الشجرة، والكود بيرجع للملف الأصلي لو
الـ.xz مش موجود. الـAPK بيستثني الأصلي بـ`androidResources.ignoreAssetsPattern` وبيشحن الـ.xz بس.

مانيفست `assets/xz_manifest.manifest` (path · original_size · sha256(original)) هو عقد الفك:
`XzAllAssetsTest` بيمشي عليه ملفًا ملفًا ويفشل لو أصل واحد رجع بغير بايتاته.
"""
import argparse
import glob
import hashlib
import lzma
import os
import sys

EXT = ('.js', '.json', '.txt', '.tsv')
MANIFEST = 'xz_manifest.manifest'
FILTERS = [{"id": lzma.FILTER_LZMA2, "preset": 9 | lzma.PRESET_EXTREME}]


def targets(tree):
    out = []
    for r, d, fs in os.walk(tree):
        for x in fs:
            if x == MANIFEST:
                continue
            if os.path.splitext(x)[1].lower() in EXT:
                out.append(os.path.join(r, x))
    return sorted(out)


def main():
    ap = argparse.ArgumentParser()
    ap.add_argument('--tree', default='app/src/main/assets')
    ap.add_argument('--dry-run', action='store_true')
    ap.add_argument('--clean', action='store_true')
    ap.add_argument('--resume', action='store_true', help='يتخطى الملفات اللي .xz بتاعها موجود')
    a = ap.parse_args()

    if a.clean:
        n = 0
        for p in glob.glob(os.path.join(a.tree, '**', '*.xz'), recursive=True):
            os.remove(p); n += 1
        mp = os.path.join(a.tree, MANIFEST)
        if os.path.exists(mp):
            os.remove(mp)
        print('removed %d .xz files' % n)
        return 0

    fs = targets(a.tree)
    raw = packed = 0
    manifest = []
    for p in fs:
        data = open(p, 'rb').read()
        comp = None if (a.resume and os.path.exists(p + '.xz') and not a.dry_run) else lzma.compress(data, format=lzma.FORMAT_XZ, filters=FILTERS)
        raw += len(data)
        packed += os.path.getsize(p + '.xz') if comp is None else len(comp)
        manifest.append('%s\t%d\t%s' % (os.path.relpath(p, a.tree), len(data),
                                        hashlib.sha256(data).hexdigest()))
        if not a.dry_run and comp is not None:
            with open(p + '.xz', 'wb') as f:
                f.write(comp)
        if comp is not None and len(data) > 1_000_000:
            print('%-46s %10d -> %10d (%5.1f%%)' % (os.path.relpath(p, a.tree), len(data), len(comp),
                                                    len(comp) * 100.0 / len(data)))

    mp = os.path.join(a.tree, MANIFEST)
    if not a.dry_run:
        with open(mp, 'w', encoding='utf-8') as f:
            f.write('# path<TAB>original_size<TAB>sha256(original) — كل سطر لازم يفك لنفس البايتات\n')
            f.write('\n'.join(manifest) + '\n')
    print('manifest: %s (%d entries)' % (MANIFEST, len(manifest)))
    print('files=%d raw=%d xz=%d saved=%d (%.1f%%)' % (len(fs), raw, packed, raw - packed,
                                                       (raw - packed) * 100.0 / raw))
    print('DRY RUN — nothing written' if a.dry_run else 'written: <file>.xz beside each source file')
    return 0


if __name__ == '__main__':
    sys.exit(main())
