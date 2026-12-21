#!/usr/bin/env python3
# -*- coding: utf-8 -*-
"""gate_single_corpus.py — الكوربس مرة واحدة جوّه الـAPK: ملفات oi_lz أو zad_corpus.pack، واحد بس.

ليه (مقاس · رن 50734761847 @ 34955c94): الـAPK طلع ٦٩٦٬٥٩٣٬٠٣٠ بايت وفشل على verifyApkSize.
الحساب: 142,761,852 (قبل) + 304,770,112 (oi_lz) + 248,910,141 (الباك) = 696,442,105 — فرق ٠٫٠٢٪.
يعني الكوربس كان مشحون **مرتين**: ملفات سايبة القارئ بيفتحها (preferVol=true)، وباك CorpusImport.

  python3 tools/gate_single_corpus.py <apk>
  python3 tools/gate_single_corpus.py --canary
"""
import os
import sys
import tempfile
import zipfile

LOOSE = 'assets/vol/data/oi_lz/'
PACK = 'assets/zad_corpus.pack'


def counts(apk):
    with zipfile.ZipFile(apk) as z:
        infos = z.infolist()
    loose = [i for i in infos if i.filename.startswith(LOOSE)]
    pack = [i for i in infos if i.filename == PACK]
    return len(loose), sum(i.file_size for i in loose), len(pack), sum(i.file_size for i in pack)


def main():
    if '--canary' in sys.argv:
        fd, p = tempfile.mkstemp(suffix='.apk')
        os.close(fd)
        with zipfile.ZipFile(p, 'w') as z:
            z.writestr(LOOSE + 'x.lzma', b'x' * 10)
            z.writestr(PACK, b'x' * 10)
        ln, lb, pn, pb = counts(p)
        os.unlink(p)
        if ln and pn:
            print('CANARY PASS — نسخة بالاتنين اتلقطت: oi_lz=%d · pack=%d' % (ln, pn))
            return 0
        print('CANARY FAIL — البوابة عدّت نسخة فيها نسختين من الكوربس')
        return 1
    args = [a for a in sys.argv[1:] if not a.startswith('--')]
    if not args:
        print('usage: gate_single_corpus.py <apk> | --canary')
        return 2
    apk = args[0]
    if not os.path.isfile(apk):
        print('::error::مفيش APK في المسار %s' % apk)
        return 1
    ln, lb, pn, pb = counts(apk)
    print('APK_CORPUS loose_files=%d loose_bytes=%d pack_files=%d pack_bytes=%d' % (ln, lb, pn, pb))
    if ln and pn:
        print('::error::الكوربس مشحون مرتين — %d ملف oi_lz (%d بايت) و%d باك (%d بايت)' % (ln, lb, pn, pb))
        return 1
    if not ln and not pn:
        print('::error::الكوربس مشحون صفر مرة — لا oi_lz ولا zad_corpus.pack')
        return 1
    print('SINGLE_CORPUS_OK mode=%s' % ('loose' if ln else 'pack'))
    return 0


if __name__ == '__main__':
    sys.exit(main())
