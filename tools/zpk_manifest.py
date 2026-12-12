#!/usr/bin/env python3
# © زاد المسلم · 2026
"""يبني مانيفست ZPKMANIFEST2 **من الباك نفسه** بدل ما يكون ملفًا جانبيًا يتنسى.

    python3 tools/zpk_manifest.py final_pack/zad_corpus.pack final_pack/zad_corpus.manifest

**ليه:** الـrelease `corpus-v1` فيه `zad_corpus.pack` بس. التستات اللي بتفتح الباك بـ`ZpkReader`
بتحتاج `zad_corpus.manifest` جانبه (`CorpusPath.manifest()`)، فكانت بتفشل على «input missing» في الـCI
مش على محتوى غلط. المعلومة (بصمة كل مدخل) موجودة **جوّه** الباك، فبنشتقها بدل ما نرفع ملف تاني على
الـrelease يتنسى في أول دفعة بعده.

بيمشي بترتيب فهرس الباك، وبيتحقق من طول كل مدخل وcrc32 بتاعه قبل ما يحسب البصمة — مدخل تالف بيوقف
السكربت بخطأ، مش بيكتب مانيفست نصّه كذب.
"""
import hashlib
import io
import os
import sys
import zlib

sys.path.insert(0, os.path.dirname(os.path.abspath(__file__)))
from zpk_unpack import Zpk  # noqa: E402


def write_manifest(path, rows):
    body = '\n'.join(['ZPKMANIFEST2 %d' % len(rows)] + ['%s %s' % (sha, p) for p, sha in rows]) + '\n'
    io.open(path, 'w', encoding='ascii').write(
        body + 'ZPKMANIFEST2-END %s\n' % hashlib.sha256(body.encode('ascii')).hexdigest())


def main() -> int:
    if len(sys.argv) < 3:
        print('usage: zpk_manifest.py PACK OUT', file=sys.stderr)
        return 2
    pack, out = sys.argv[1], sys.argv[2]
    if not os.path.isfile(pack):
        print('PACK_MISSING ' + pack, file=sys.stderr)
        return 1
    z = Zpk(pack)
    rows = []
    for name in z.files:
        data = z.read(name)
        st, ln, fcrc = z.files[name]
        if len(data) != ln or (zlib.crc32(data) & 0xFFFFFFFF) != fcrc:
            print('ENTRY_CRC_FAIL %s len=%d/%d' % (name, len(data), ln), file=sys.stderr)
            return 1
        rows.append((name, hashlib.sha256(data).hexdigest()))
    write_manifest(out, rows)
    with open(out, 'rb') as f:
        raw = f.read()
    print('MANIFEST entries=%d bytes=%d sha256=%s' % (len(rows), len(raw), hashlib.sha256(raw).hexdigest()))
    return 0


if __name__ == '__main__':
    sys.exit(main())
