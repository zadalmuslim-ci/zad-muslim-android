#!/usr/bin/env python3
# -*- coding: utf-8 -*-
"""gate_shipped_content.py — APK بلا كتب = بناء فاشل، حتى لو الـAPK اتبنى.

يقرا من الـAPK نفسه ويطبع:
  APK_BYTES          حجم الـAPK
  ASSETS_VOL_FILES   عدد assets/vol/data/oi_lz/*.lzma جوّه الـAPK
  PACK_ENTRIES       عدد مداخل zad_corpus.pack المتضمّنة (0 = الحزمة مش جوّه)
  PACK_VOL_ENTRIES   منها اللي تحت vol/data/oi_lz/
  COVERAGE_MISSING   ملفات vol/data/oi_lz/ في الشجرة ومش موجودة بالاسم في الحزمة

الفشل:
  · ASSETS_VOL_FILES=0 و PACK_ENTRIES=0            ⇒ التطبيق بلا مكتبة.
  · COVERAGE_MISSING > 0                             ⇒ كتب في الشجرة مش داخلة الحزمة.
  · PACK_ENTRIES > 0 و PACK_VOL_ENTRIES = 0          ⇒ حزمة بلا كتب.

الاستخدام: gate_shipped_content.py <apk> [--tree app/src/main/assets/vol/data/oi_lz]
"""
import sys, os, zipfile, struct

PACK = 'assets/zad_corpus.pack'

def parse_pack(data):
    """(fileCount, [أسماء المداخل]) من رأس ZPK1 وفهرسه."""
    if len(data) < 40 or data[:4] != b'ZPK1':
        return 0, []
    _ver, _cs, chunk_count, file_count = struct.unpack('<IIII', data[4:20])
    idx_off, _total = struct.unpack('<QQ', data[20:36])
    p = idx_off + chunk_count * 16
    entries = []
    for _ in range(file_count):
        p_off, p_len, _s, _l, _crc, _z = struct.unpack('<IIQQII', data[p:p + 32])
        p += 32
        entries.append((p_off, p_len))
    pool = p
    names = []
    for p_off, p_len in entries:
        raw = data[pool + p_off:pool + p_off + p_len]
        try:
            names.append(raw.decode('utf-8'))
        except UnicodeDecodeError:
            names.append('')
    return file_count, names

def main(argv):
    if len(argv) < 2:
        print(__doc__)
        return 2
    apk = argv[1]
    tree = 'app/src/main/assets/vol/data/oi_lz'
    if '--tree' in argv:
        tree = argv[argv.index('--tree') + 1]
    z = zipfile.ZipFile(apk)
    names = z.namelist()
    vol = sum(1 for n in names if n.startswith('assets/vol/data/oi_lz/') and n.endswith('.lzma'))
    pack_data = z.read(PACK) if PACK in names else b''
    count, entries = parse_pack(pack_data) if pack_data else (0, [])
    pack_vol = sum(1 for n in entries if n.startswith('vol/data/oi_lz/'))
    missing = []
    if os.path.isdir(tree):
        tree_files = {f for f in os.listdir(tree) if f.endswith('.lzma')}
        have = {n.rsplit('/', 1)[-1] for n in entries if n.startswith('vol/data/oi_lz/')}
        missing = sorted(tree_files - have)
    print('APK_BYTES=%d' % os.path.getsize(apk))
    print('ASSETS_VOL_FILES=%d' % vol)
    print('PACK_ENTRIES=%d' % count)
    print('PACK_VOL_ENTRIES=%d' % pack_vol)
    print('COVERAGE_MISSING=%d' % len(missing))
    if missing:
        print('  أول الناقص: ' + ', '.join(missing[:8]))
    if vol == 0 and count == 0:
        print('FAIL: التطبيق بلا كتب — لا vol في الأصول ولا حزمة متضمّنة')
        return 1
    if count > 0 and pack_vol == 0:
        print('FAIL: الحزمة متضمّنة لكن فيها صفر كتاب تحت vol/data/oi_lz/')
        return 1
    if missing:
        print('FAIL: %d ملفًا في الشجرة مش في الحزمة' % len(missing))
        return 1
    print('PASS: المحتوى موجود (vol=%d · pack=%d · vol-entries=%d · ناقص=0)' % (vol, count, pack_vol))
    return 0

if __name__ == '__main__':
    sys.exit(main(sys.argv))
